"""Trust only the previously verified conversion artifact; never trust a user-supplied manifest."""
import hashlib,json,pathlib,zipfile,os,sys
ROOT=pathlib.Path(__file__).resolve().parent.parent
artifact=pathlib.Path(sys.argv[1])
with artifact.open("rb") as f:
    assert hashlib.file_digest(f,"sha256").hexdigest()=="1ad6a7f30e4f5a9777405665bdfb1290258635f0ac422e4a9f098282978ec287"
with zipfile.ZipFile(artifact) as outer:
    candidates=[n for n in outer.namelist() if n.endswith("evidence.json")]
    assert len(candidates)==1
    report=json.loads(outer.read(candidates[0]))
    assert report["source"]=="ottema/nemotron-3.5-asr-ptbr" and report["revision"]=="28f18acf7a1d26d088955d4de5fdb6c7ebff2e52"
    assert report["candidate_only"] is True
    manifest=report["manifest"]
    assert set(manifest)=={"encoder.int8.onnx","decoder.int8.onnx","joiner.int8.onnx","tokens.txt"}
    for name,entry in manifest.items():
        assert len(entry["sha256"])==64 and all(x in "0123456789abcdef" for x in entry["sha256"])
        assert isinstance(entry["size"],int) and 0<entry["size"]<900000000
    # Outer ZIP is authenticated by fixed digest, which covers the exact inner package.
    pin=ROOT/"qa/nemotron_ptbr_pinned_manifest.json"
    pin.write_text(json.dumps(manifest,indent=2)+"\n")
    print("NEMOTRON_PTBR_PINNED_MANIFEST="+json.dumps(manifest,separators=(",",":")),flush=True)
    target=ROOT/"app/src/main/assets/asr-optional-manifest.json"
    if target.exists():
        all_models=json.loads(target.read_text());all_models["nemotron-ptbr"]=manifest
        target.write_text(json.dumps(all_models,indent=2)+"\n")
