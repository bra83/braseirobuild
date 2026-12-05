#!/usr/bin/env python3
"""Planeja a atualização RC14 sobre RC13. Não gera APK por padrão."""
import argparse, hashlib, json, os, re, struct, subprocess, sys, tempfile, zipfile
from pathlib import Path

BASE = 'de15debb9481a2fc48f66dbbfb4986976d5eafdc4273d485377500937a5541fb'
CERT = '6aa87a24a2eb4762c3f493c9d5fddbf10b60cc8659a90423aed7cde8ae582bd3'
PACKAGE = 'br.com.braseiro.cypher'

def sha(data): return hashlib.sha256(data).hexdigest()
def need(ok, message):
    if not ok: raise ValueError(message)

def manifest_next(data):
    old = '0.10.0-rc13'.encode('utf-16le')
    new = '0.10.0-rc14'.encode('utf-16le')
    need(data.count(old) == 1 and data.count(PACKAGE.encode('utf-16le')) == 1, 'Manifesto inesperado')
    need(struct.unpack_from('<IIIHBBI', data, 1980) == (36,8,0xffffffff,8,0,16,16), 'versionCode inesperado')
    result = bytearray(data.replace(old, new))
    struct.pack_into('<I', result, 1996, 17)
    return bytes(result)

def signature(name):
    name = name.upper()
    return name.startswith('META-INF/') and (name.endswith(('.RSA','.DSA','.EC','.SF')) or name == 'META-INF/MANIFEST.MF' or name.startswith('META-INF/SIG-'))

def plan(apk, overlay):
    m = json.loads((overlay/'manifest.json').read_text())
    need(sha(apk.read_bytes()) == m['baseApkSha256'] == BASE, 'APK base divergente')
    changes = {}
    with zipfile.ZipFile(apk) as z:
        names = z.namelist()
        need(len(names) == len(set(names)) and z.testzip() is None, 'ZIP inválido')
        need(set(m['baseAssets']) == {n for n in m['files'] if n.startswith('assets/')}, 'Overlay incompleto')
        for name, expected in m['baseAssets'].items():
            need(name in ('assets/engine.js','assets/ui.js','assets/parity-ui.js','assets/xp-roll.js'), 'Asset inesperado')
            need(sha(z.read(name)) == expected, 'Base divergente: '+name)
            changes[name] = (overlay/name).read_bytes()
            need(sha(changes[name]) == m['files'][name], 'Overlay divergente: '+name)
        changes['AndroidManifest.xml'] = manifest_next(z.read('AndroidManifest.xml'))
        protected = {n:sha(z.read(n)) for n in names if not signature(n) and n not in changes}
        need({'classes.dex','classes2.dex','assets/atlas-preloaded.js'} <= set(protected), 'Componentes ausentes')
        need(sum(n.startswith('assets/audio/private/track-') for n in protected) == 20, 'Áudio incompleto')
    return changes, protected

def signer_check(apksigner, apk):
    proof = subprocess.check_output([apksigner,'verify','--verbose','--print-certs',str(apk)],text=True)
    certs = re.findall(r'^Signer #\d+ certificate SHA-256 digest: ([0-9a-f]+)$',proof,re.M)
    need(certs == [CERT] and 'Verified using v2 scheme (APK Signature Scheme v2): true' in proof, 'Assinatura incompatível')

def assemble(apk, overlay, handoff, output, changes, protected):
    key = os.environ['BRASEIRO_STABLE_KEYSTORE']
    signer = os.environ['NUMENERA_APKSIGNER']
    align = os.environ['NUMENERA_ZIPALIGN']
    alias = os.environ.get('NUMENERA_KEY_ALIAS','androiddebugkey')
    need('NUMENERA_STORE_PASS' in os.environ, 'Senha do keystore ausente')
    need(not output.exists(), 'Saída já existe')
    signer_check(signer,apk)
    cert = subprocess.check_output(['keytool','-exportcert','-keystore',key,'-storepass:env','NUMENERA_STORE_PASS','-alias',alias])
    need(sha(cert)==CERT, 'Chave incompatível com instalação anterior')
    with tempfile.TemporaryDirectory(dir=output.parent) as tmp:
        tmp=Path(tmp)
        subprocess.run([sys.executable,str(overlay/'verify_rc13.py'),str(apk),str(handoff),str(overlay),str(tmp/'qa'),'--browser'],check=True)
        raw,aligned,signed = (tmp/n for n in ('raw.apk','aligned.apk','signed.apk'))
        with zipfile.ZipFile(apk) as src, zipfile.ZipFile(raw,'w',allowZip64=False) as dst:
            for info in src.infolist():
                if not signature(info.filename):
                    dst.writestr(info,changes.get(info.filename,src.read(info)))
        subprocess.run([align,'-f','4',str(raw),str(aligned)],check=True)
        subprocess.run([signer,'sign','--ks',key,'--ks-pass','env:NUMENERA_STORE_PASS','--ks-key-alias',alias,'--out',str(signed),str(aligned)],check=True)
        signer_check(signer,signed)
        subprocess.run([align,'-c','4',str(signed)],check=True)
        with zipfile.ZipFile(signed) as z:
            need(z.testzip() is None and len(z.namelist())==len(set(z.namelist())), 'Pacote final inválido')
            need({n for n in z.namelist() if not signature(n)}==set(protected)|set(changes), 'Conteúdo final divergente')
            for name,digest in protected.items(): need(sha(z.read(name))==digest,'Componente alterado: '+name)
            for name,data in changes.items(): need(z.read(name)==data,'Patch divergente: '+name)
        os.link(signed,output)
    print('APK assinado:',output,sha(output.read_bytes()))

def main():
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument('apk',type=Path); p.add_argument('overlay',type=Path)
    p.add_argument('--assemble',action='store_true'); p.add_argument('--handoff',type=Path); p.add_argument('--output',type=Path)
    a=p.parse_args(); apk=a.apk.resolve(); overlay=a.overlay.resolve()
    changes,protected=plan(apk,overlay)
    print(json.dumps({'package':PACKAGE,'versionCode':17,'versionName':'0.10.0-rc14','changed':list(changes),'preserved':len(protected),'certificateRequired':CERT},indent=2))
    if not a.assemble: print('Preflight OK. Nenhum APK gerado.'); return
    need(a.handoff is not None and a.output is not None,'Informe handoff e saída')
    assemble(apk,overlay,a.handoff.resolve(),a.output.resolve(),changes,protected)

if __name__=='__main__': main()
