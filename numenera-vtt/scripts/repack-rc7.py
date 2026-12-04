#!/usr/bin/env python3
"""Reproduce the tested RC6 JS corrections on an exact, privately supplied APK.
No maps, audio, APKs or signing material are committed by this script.
"""
from pathlib import Path
import argparse, hashlib, struct, zipfile, subprocess, tempfile, os
BASE="c69b77daa1929b30db096bb3496de44e48443a54f41bf813806b6065e3ebaf78"
PATCH="0025efdbad963180527914925e6c707642ffef462c672b37a93ae107a10015a6"
FILES={
"ui.js":("2d8bb8df155bf8b7d626236cc667e9ea18ad0dfca9bc4fa9ce2dc77c7fbaea3b","d1f6315c027597d3173a693aee911bd0e074560eb619f190456cffb5698da44c"),
"living-world.js":("a02a1c94050921e0f4efd1885e823d8baaf876e27bd9b7e9933ec4d18f81ae97","c328dd4c1c2b1ece9234c3d0dcc05971bbbf7a42e25e4b8360d07f00edc4f936"),
"physical-dice.js":("3451b2dfd29a20eb0c93829ca4844f3c4aeab7a932609a45c66b369bcd19a88b","cbd307bb0f14ff3784556cbfcb91579a95b83486860ffe01fc18cc0fa2ce86e0")}
def digest(b): return hashlib.sha256(b).hexdigest()
def require(ok,msg):
    if not ok: raise ValueError(msg)
def manifest(b):
    # Exact RC6 manifest already authenticated by the APK hash.
    old="0.10.0-rc6".encode("utf-16le")
    require(b.count(old)==1,"Nome da versão não encontrado")
    require(struct.unpack_from("<IIIHBBI",b,1968)==(36,8,0xffffffff,8,0,16,12),"versionCode inesperado")
    require(struct.unpack_from("<I",b,1840+8*4)[0]==0x0101021b,"ID versionCode inesperado")
    b=bytearray(b.replace(old,"0.10.0-rc7".encode("utf-16le")))
    struct.pack_into("<I",b,1984,13)
    return bytes(b)
def write(z,n,d,c):
    i=zipfile.ZipInfo(n); i.compress_type=c
    if c==zipfile.ZIP_STORED:
        pad=(-(z.fp.tell()+30+len(n.encode("utf-8"))+4))%4
        i.extra=struct.pack("<HH",0xd935,pad)+b"\0"*pad
    z.writestr(i,d)
def signature_entry(n):
    n=n.upper()
    return n.startswith("META-INF/") and (n.endswith((".RSA",".DSA",".EC",".SF")) or n=="META-INF/MANIFEST.MF" or n.startswith("META-INF/SIG-"))
def build(base,patch,out):
    require(len({Path(x).resolve() for x in (base,patch,out)})==3,"Entrada e saída devem ser distintas")
    require(digest(Path(base).read_bytes())==BASE,"APK base incorreto")
    require(digest(Path(patch).read_bytes())==PATCH,"Pacote de correções incorreto")
    output=Path(out)
    tmp=output.with_name(output.name+".tmp")
    try:
        with zipfile.ZipFile(base) as a,zipfile.ZipFile(patch) as p:
            require(a.testzip() is None and p.testzip() is None,"CRC inválido")
            require(len(a.namelist())==len(set(a.namelist())),"Entradas duplicadas")
            changes={}
            for f,(before,after) in FILES.items():
                n="assets/"+f
                require(digest(a.read(n))==before,"Base divergente: "+f)
                b=p.read("overlay/app/src/main/assets/"+f)
                require(digest(b)==after,"Correção divergente: "+f)
                changes[n]=b
            changes["AndroidManifest.xml"]=manifest(a.read("AndroidManifest.xml"))
            with tempfile.TemporaryDirectory() as t:
                for n,b in changes.items():
                    if n.endswith(".js"):
                        q=Path(t)/Path(n).name;q.write_bytes(b)
                        subprocess.run(["node","--check",str(q)],check=True)
            with zipfile.ZipFile(tmp,"w",allowZip64=False) as z:
                for i in a.infolist():
                    if not signature_entry(i.filename):
                        write(z,i.filename,changes.get(i.filename,a.read(i)),i.compress_type)
            with zipfile.ZipFile(tmp) as z,open(tmp,"rb") as raw:
                require(z.testzip() is None,"Saída corrompida")
                require(set(z.namelist())=={n for n in a.namelist() if not signature_entry(n)},"Conteúdo perdido")
                for i in z.infolist():
                    n=i.filename
                    require(z.read(n)==changes.get(n,a.read(n)),"Conteúdo divergente: "+n)
                    if i.compress_type==zipfile.ZIP_STORED:
                        raw.seek(i.header_offset+26);name,extra=struct.unpack("<HH",raw.read(4))
                        require((i.header_offset+30+name+extra)%4==0,"Alinhamento inválido: "+n)
                require(sum(n.startswith("assets/audio/private/track-") for n in z.namelist())==20,"Áudio incompleto")
                require(z.read("classes.dex")==a.read("classes.dex"),"DEX alterado")
        os.replace(tmp,output)
        print("Candidato RC7 SEM ASSINATURA:",output,digest(output.read_bytes()))
    finally:
        if tmp.exists(): tmp.unlink()
if __name__=="__main__":
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument("base");p.add_argument("patch");p.add_argument("output")
    a=p.parse_args();build(a.base,a.patch,a.output)
