"""Pinned upstream model files; trusted manifest shipped in APK, optional weights in separate ZIPs."""
import argparse, hashlib, json, pathlib, urllib.request, zipfile, tempfile, wave, subprocess, time, re
ROOT=pathlib.Path(__file__).resolve().parent.parent
MODELS=json.loads((ROOT/"qa/asr_optional_models.json").read_text())
NAMES=["encoder.int8.onnx","decoder.int8.onnx","joiner.int8.onnx","tokens.txt"]
def request(url,method="GET"):
    return urllib.request.urlopen(urllib.request.Request(url,method=method,headers={"User-Agent":"ECO-ASR/1"}),timeout=180)
def sha(p):
    with p.open("rb") as f:return hashlib.file_digest(f,"sha256").hexdigest()
def metadata(spec):
    url="https://huggingface.co/api/models/"+spec["repo"]+"/revision/"+spec["revision"]+"?blobs=true"
    with request(url) as r: data=json.load(r)
    assert data["sha"]==spec["revision"]
    entries={x["rfilename"]:x for x in data["siblings"]}
    result={}
    for name in spec.get("files",NAMES):
        entry=entries[name]
        if name.endswith(".txt"):
            with request("https://huggingface.co/"+spec["repo"]+"/resolve/"+spec["revision"]+"/"+name) as r: raw=r.read(1000001)
            assert 0<len(raw)<=1000000
            assert hashlib.sha1(("blob "+str(len(raw))+"\0").encode()+raw).hexdigest()==entry["blobId"]
            result[name]={"sha256":hashlib.sha256(raw).hexdigest(),"size":len(raw)}
        else:
            lfs=entry["lfs"]; digest=lfs["sha256"];size=lfs["size"]
            assert re.fullmatch("[a-f0-9]{64}",digest) and 0<size<900000000
            result[name]={"sha256":digest,"size":size}
    return result
def fixture(folder):
    import numpy as np
    wav=folder/"fixture.wav"
    phrase="Bom dia. Hoje vamos conversar sobre a família e o trabalho. Não senti medo."
    subprocess.run(["espeak-ng","-v","pt-br","-s","135","-w",str(wav),phrase],check=True)
    with wave.open(str(wav),"rb") as f:
        rate=f.getframerate(); x=np.frombuffer(f.readframes(f.getnframes()),dtype="<i2").astype(np.float32)/32768
    return np.interp(np.arange(round(len(x)*16000/rate))*rate/16000,np.arange(len(x)),x).astype(np.float32)
def run_model(key,spec,expected,out):
    import numpy as np
    import sherpa_onnx as so
    with tempfile.TemporaryDirectory() as tmp:
        p=pathlib.Path(tmp)
        for name,v in expected.items():
            url="https://huggingface.co/"+spec["repo"]+"/resolve/"+spec["revision"]+"/"+name
            urllib.request.urlretrieve(url,p/name)
            assert (p/name).stat().st_size==v["size"] and sha(p/name)==v["sha256"], name
        x=fixture(p)
        names=spec.get("files",NAMES)
        if spec.get("kind")=="whisper":
            r=so.OfflineRecognizer.from_whisper(encoder=str(p/names[0]),decoder=str(p/names[1]),tokens=str(p/names[2]),num_threads=4,language="pt",task="transcribe")
            stream=r.create_stream();start=time.monotonic()
            stream.accept_waveform(16000,x);r.decode_stream(stream);text=stream.result.text
        elif spec["streaming"]:
            args=dict(encoder=str(p/NAMES[0]),decoder=str(p/NAMES[1]),joiner=str(p/NAMES[2]),tokens=str(p/NAMES[3]),num_threads=4,sample_rate=16000,feature_dim=spec["feat"])
            r=so.OnlineRecognizer.from_transducer(**args,enable_endpoint_detection=False)
            stream=r.create_stream()
            stream.set_option("language","pt-BR")
            start=time.monotonic()
            for offset in range(0,len(x),16000):
                stream.accept_waveform(16000,x[offset:offset+16000])
                while r.is_ready(stream):r.decode_stream(stream)
            stream.accept_waveform(16000,np.zeros(16000,dtype=np.float32));stream.input_finished()
            while r.is_ready(stream):r.decode_stream(stream)
            result=r.get_result(stream)
            text=result if isinstance(result,str) else result.text
        else:
            args=dict(encoder=str(p/NAMES[0]),decoder=str(p/NAMES[1]),joiner=str(p/NAMES[2]),tokens=str(p/NAMES[3]),num_threads=4,sample_rate=16000,feature_dim=spec["feat"])
            r=so.OfflineRecognizer.from_transducer(**args,model_type="nemo_transducer")
            stream=r.create_stream();start=time.monotonic()
            stream.accept_waveform(16000,x);r.decode_stream(stream);text=stream.result.text
        elapsed=time.monotonic()-start
        hits=sum(w in text.lower() for w in ("bom","dia","família","trabalho","conversar"))
        print(key,repr(text),"seconds",elapsed,"RTF",elapsed/(len(x)/16000),flush=True)
        quality_pass=hits>=2 and len(text.strip())>8
        if spec.get("experimental"):
            assert text.strip(),"Experimental inference produced no text"
            print("EXPERIMENTAL ONLY; Portuguese smoke:",quality_pass,flush=True)
        else:
            assert quality_pass,"Portuguese smoke failed"
        out.mkdir(parents=True,exist_ok=True)
        with zipfile.ZipFile(out/("ECO-ASR-"+key+".zip"),"w",compression=zipfile.ZIP_STORED,allowZip64=False) as z:
            z.writestr("model-id.txt",key)
            for name in names:z.write(p/name,name)
        (out/(key+"-benchmark.json")).write_text(json.dumps(dict(model=key,revision=spec["revision"],transcript=text,seconds=elapsed,audio_seconds=len(x)/16000,rtf=elapsed/(len(x)/16000),synthetic=True,android=False,quality_pass=quality_pass,experimental=spec.get("experimental",False)),ensure_ascii=False,indent=2))
parser=argparse.ArgumentParser()
parser.add_argument("--manifest",action="store_true")
parser.add_argument("--model",choices=list(MODELS))
args=parser.parse_args()
if args.manifest:
    result={key:metadata(spec) for key,spec in MODELS.items()}
    dest=ROOT/"app/src/main/assets/asr-optional-manifest.json";dest.write_text(json.dumps(result,indent=2)+"\n")
elif args.model:
    spec=MODELS[args.model];run_model(args.model,spec,metadata(spec),ROOT/"build/asr-optional")
else:parser.error("select mode")
