"""Conversion candidate only: never changes APK trust manifest or replaces an approved model."""
import hashlib,json,os,pathlib,subprocess,sys,urllib.request,zipfile,time
from huggingface_hub import snapshot_download
ROOT=pathlib.Path(__file__).resolve().parent.parent
REV="28f18acf7a1d26d088955d4de5fdb6c7ebff2e52"
REPO="ottema/nemotron-3.5-asr-ptbr"
UPSTREAM="https://raw.githubusercontent.com/k2-fsa/sherpa-onnx/v1.13.3/scripts/nemo/nemotron-3.5-asr-streaming-0.6b/export_onnx.py"
out=ROOT/"build/nemotron-ptbr-candidate";out.mkdir(parents=True,exist_ok=True)
work=ROOT/"build/nemotron-ptbr-export";work.mkdir(parents=True,exist_ok=True)
snapshot=pathlib.Path(snapshot_download(REPO,revision=REV,allow_patterns=["*.nemo"]))
ckpts=list(snapshot.glob("*.nemo"))
assert len(ckpts)==1,ckpts
with urllib.request.urlopen(UPSTREAM,timeout=60) as r:source=r.read().decode()
old='asr_model = nemo_asr.models.ASRModel.from_pretrained(model_name=model_name)'
assert source.count(old)==1
source=source.replace('model_name = "nvidia/nemotron-3.5-asr-streaming-0.6b"',f'model_name = "{REPO}"')
source=source.replace(old,'asr_model = nemo_asr.models.EncDecRNNTBPEModelWithPrompt.restore_from(restore_path='+repr(str(ckpts[0]))+',map_location="cpu")')
old='chunk_size_ms_list = [80, 160, 560, 1120]'
assert source.count(old)==1
source=source.replace(old,'chunk_size_ms_list = [1120]')
script=work/"export.py";script.write_text(source)
subprocess.run([sys.executable,str(script)],cwd=work,check=True)
import sherpa_onnx as so
import numpy as np
import wave
files={n:work/"1120"/n for n in ["encoder.int8.onnx","decoder.int8.onnx","joiner.int8.onnx"]}
files["tokens.txt"]=work/"tokens.txt"
assert all(p.is_file() for p in files.values()),files
# Validate metadata and ensure the export has no missing external weight references.
import onnx
for name,p in files.items():
    if name.endswith(".onnx"):
        model=onnx.load(str(p),load_external_data=False)
        assert not any(t.data_location==onnx.TensorProto.EXTERNAL for t in model.graph.initializer),"external data requires explicit packaging"
        if name.startswith("encoder"):
            meta={x.key:x.value for x in model.metadata_props}
            assert int(meta["feat_dim"])==128
            prompts=json.loads(meta["prompt_dictionary"])
            assert isinstance(prompts.get("pt-BR"),int) and prompts["pt-BR"]>=0
r=so.OnlineRecognizer.from_transducer(encoder=str(files["encoder.int8.onnx"]),decoder=str(files["decoder.int8.onnx"]),joiner=str(files["joiner.int8.onnx"]),tokens=str(files["tokens.txt"]),num_threads=4,feature_dim=128,sample_rate=16000,enable_endpoint_detection=False)
tests=["Bom dia. Hoje vamos conversar sobre a família e o trabalho. Não senti medo.","Eu não quero deixar de falar sobre a minha ansiedade.","Às vezes eu sinto culpa quando penso na minha mãe."]
results=[]
import re,unicodedata
def normalize(t):
    return re.findall(r"\w+",unicodedata.normalize("NFC",t.lower()))
def wer(a,b):
    a,b=normalize(a),normalize(b)
    d=list(range(len(b)+1))
    for i,x in enumerate(a,1):
        row=[i]
        for j,y in enumerate(b,1):row.append(min(row[-1]+1,d[j]+1,d[j-1]+(x!=y)))
        d=row
    return d[-1]/max(1,len(a))
for i,phrase in enumerate(tests):
    wav=work/f"fixture-{i}.wav"
    subprocess.run(["espeak-ng","-v","pt-br","-s","135","-w",str(wav),phrase],check=True)
    with wave.open(str(wav),"rb") as f:
        rate=f.getframerate();x=np.frombuffer(f.readframes(f.getnframes()),dtype="<i2").astype(np.float32)/32768
    x=np.interp(np.arange(round(len(x)*16000/rate))*rate/16000,np.arange(len(x)),x).astype(np.float32)
    s=r.create_stream();s.set_option("language","pt-BR")
    start=time.monotonic()
    for offset in range(0,len(x),16000):
        s.accept_waveform(16000,x[offset:offset+16000])
        while r.is_ready(s):r.decode_stream(s)
    s.accept_waveform(16000,np.zeros(16000,dtype=np.float32));s.input_finished()
    while r.is_ready(s):r.decode_stream(s)
    t=r.get_result(s);t=t if isinstance(t,str) else t.text
    results.append(dict(reference=phrase,transcript=t,wer=wer(phrase,t),rtf=(time.monotonic()-start)/(len(x)/16000)))
    print(results[-1],flush=True)
def sha(p):
    with p.open("rb") as f:return hashlib.file_digest(f,"sha256").hexdigest()
manifest={n:dict(size=p.stat().st_size,sha256=sha(p)) for n,p in files.items()}
report=dict(source=REPO,revision=REV,checkpoint_sha256=sha(ckpts[0]),exporter=UPSTREAM,feature_dim=128,language="pt-BR",results=results,synthetic=True,android=False,candidate_only=True,manifest=manifest)
(out/"evidence.json").write_text(json.dumps(report,ensure_ascii=False,indent=2))
assert all(r["transcript"].strip() for r in results),"No speech decoded"
with zipfile.ZipFile(out/"ECO-ASR-nemotron-ptbr-CANDIDATE.zip","w",compression=zipfile.ZIP_STORED) as z:
    z.writestr("model-id.txt","nemotron-ptbr")
    for n,p in files.items():z.write(p,n)
print("CANDIDATE ONLY: review transcript and manifest before enabling in Android.")
