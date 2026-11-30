import pathlib,json,sys,urllib.request,hashlib,zipfile,concurrent.futures,tempfile,subprocess
src=pathlib.Path("tutor-clinico/docs/bibliografia-coleta/")
group=sys.argv[1]
rows=json.loads((src/"institutional-sources.json").read_text())[group]
with tempfile.TemporaryDirectory() as temp:
 root=pathlib.Path(temp)
 def fetch(row):
    name,url=row
    record={"name":name,"url":url}
    try:
        req=urllib.request.Request(url,headers={"User-Agent":"Mozilla/5.0"})
        with urllib.request.urlopen(req,timeout=90) as response: data=response.read(120000001)
        if len(data)>120000000: raise ValueError("size limit")
        if not data.startswith(b"%PDF-") or b"%%EOF" not in data[-4096:]: raise ValueError("not PDF")
        (root/name).write_bytes(data)
        record.update(status="downloaded",bytes=len(data),sha256=hashlib.sha256(data).hexdigest())
    except Exception as e:
        record.update(status="failed",error=str(e))
    print(name,record["status"],flush=True)
    return record
 with concurrent.futures.ThreadPoolExecutor(max_workers=2) as pool: report=list(pool.map(fetch,rows))
 (root/"MANIFESTO.json").write_text(json.dumps(report,ensure_ascii=False,indent=2))
 package=root/"package.zip"
 with zipfile.ZipFile(package,"w",zipfile.ZIP_DEFLATED) as z:
    for file in root.iterdir():
        if file!=package: z.write(file,file.name)
 subprocess.run(["openssl","cms","-encrypt","-binary","-aes256","-in",str(package),"-outform","DER","-out","eco-transfer.cms",str(src/"transfer-cert.pem")],check=True)
