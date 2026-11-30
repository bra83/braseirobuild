import pathlib,json,urllib.request,hashlib,shutil,concurrent.futures
root=pathlib.Path("pacote-bibliografia")
root.mkdir(exist_ok=True)
src=pathlib.Path("tutor-clinico/docs/bibliografia-coleta/")
shutil.copy(src/"INDICE.md",root/"INDICE.md")
rows=json.loads((src/"fontes-abertas.json").read_text())
def fetch(row):
    result=dict(row)
    try:
        req=urllib.request.Request(row["url"],headers={"User-Agent":"Mozilla/5.0 (ECO bibliography; personal study)"})
        with urllib.request.urlopen(req,timeout=40) as response: data=response.read(25000001)
        if len(data)>25000000 or not data.startswith(b"%PDF-") or b"%%EOF" not in data[-4096:]: raise ValueError("not a complete PDF")
        (root/row["name"]).write_bytes(data)
        result.update(status="downloaded",bytes=len(data),sha256=hashlib.sha256(data).hexdigest())
    except Exception as e: result.update(status="failed",error=str(e))
    print(result["name"],result["status"],flush=True)
    return result
with concurrent.futures.ThreadPoolExecutor(max_workers=3) as pool: results=list(pool.map(fetch,rows))
(root/"MANIFESTO.json").write_text(json.dumps(results,ensure_ascii=False,indent=2))
