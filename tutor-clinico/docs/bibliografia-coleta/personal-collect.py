import pathlib, json, urllib.request, hashlib, zipfile, concurrent.futures, tempfile, subprocess, os
src=pathlib.Path("tutor-clinico/docs/bibliografia-coleta/")
with tempfile.TemporaryDirectory() as temp:
 root=pathlib.Path(temp)
 rows=json.loads((src/"personal-sources.json").read_text())
 def fetch(row):
    name,url=row
    record={"name":name,"url":url}
    try:
        req=urllib.request.Request(url,headers={"User-Agent":"Mozilla/5.0"})
        with urllib.request.urlopen(req,timeout=65) as response: data=response.read(300000001)
        if len(data)>300000000: raise ValueError("size limit")
        file=root/name
        file.write_bytes(data)
        if name.endswith(".pdf"):
            if not data.startswith(b"%PDF-") or b"%%EOF" not in data[-4096:]: raise ValueError("not PDF")
        elif not zipfile.is_zipfile(file): raise ValueError("not ZIP")
        record.update(status="downloaded",bytes=len(data),sha256=hashlib.sha256(data).hexdigest())
    except Exception as e:
        (root/name).unlink(missing_ok=True)
        record.update(status="failed",error=str(e))
    print(name,record["status"],flush=True)
    return record
 with concurrent.futures.ThreadPoolExecutor(max_workers=5) as pool: report=list(pool.map(fetch,rows))
 (root/"MANIFESTO.json").write_text(json.dumps(report,ensure_ascii=False,indent=2))
 package=root/"package.zip"
 with zipfile.ZipFile(package,"w",zipfile.ZIP_DEFLATED) as z:
    for file in root.iterdir():
        if file!=package: z.write(file,file.name)
 subprocess.run(["openssl","cms","-encrypt","-binary","-aes256","-in",str(package),"-outform","DER","-out","eco-transfer.cms",str(src/"transfer-cert.pem")],check=True)
