#!/usr/bin/env python3
"""Assemble a private, unsigned APK from validated assets; never signs or installs."""
import argparse, os, pathlib, subprocess, tempfile, zipfile, struct
from collections import Counter
def write_entry(z,name,data,kind):
    info=zipfile.ZipInfo(name)
    info.compress_type=kind
    # Android AssetFileDescriptor needs uncompressed material WAVs; align stored data.
    if kind==zipfile.ZIP_STORED:
        off=z.fp.tell()+30+len(name.encode('utf-8'))
        padding=(-off-4)%4
        info.extra=struct.pack('<HH',0xd935,padding)+b'\0'*padding
    z.writestr(info,data)
def main():
    p=argparse.ArgumentParser()
    p.add_argument('base'); p.add_argument('atlas'); p.add_argument('audio'); p.add_argument('output')
    a=p.parse_args()
    if pathlib.Path(a.base).resolve()==pathlib.Path(a.output).resolve(): raise ValueError('Output must differ from base')
    here=pathlib.Path(__file__).resolve().parent
    env=dict(os.environ,NUMENERA_QA_LITE='0')
    with tempfile.TemporaryDirectory() as d:
        root=pathlib.Path(d)
        subprocess.run(['node',str(here/'prepare-atlas.cjs'),a.atlas,str(root/'atlas-preloaded.js')],check=True,env=env)
        subprocess.run(['node',str(here/'prepare-audio.cjs'),a.audio,str(root)],check=True,env=env)
        replacements={'assets/'+str(f.relative_to(root)).replace(os.sep,'/'):f for f in root.rglob('*') if f.is_file()}
        output=pathlib.Path(a.output)
        tmp=output.with_name(output.name+'.tmp')
        try:
            with zipfile.ZipFile(a.base) as old, zipfile.ZipFile(tmp,'w',allowZip64=False) as new:
                names=old.namelist()
                if len(names)!=len(set(names)) or not {'AndroidManifest.xml','classes.dex','assets/atlas-preloaded.js','assets/audio-preloaded.js'}.issubset(names): raise ValueError('Base APK inválido')
                if any(n.upper().startswith('META-INF/') and n.upper().endswith(('.RSA','.DSA','.EC','.SF')) for n in names): raise ValueError('Base já assinada')
                for item in old.infolist():
                    if item.filename in replacements or item.filename.startswith('assets/audio/private/'): continue
                    write_entry(new,item.filename,old.read(item),item.compress_type)
                for name,file in sorted(replacements.items()):
                    write_entry(new,name,file.read_bytes(),zipfile.ZIP_STORED if name.endswith(('.wav','.mp3')) else zipfile.ZIP_DEFLATED)
            with zipfile.ZipFile(tmp) as apk:
                if apk.testzip() is not None: raise ValueError('APK corrompido')
                if not replacements.keys()<=set(apk.namelist()): raise ValueError('Assets ausentes')
                with open(tmp,'rb') as f:
                    for item in apk.infolist():
                        if item.compress_type!=zipfile.ZIP_STORED: continue
                        f.seek(item.header_offset+26)
                        n,x=struct.unpack('<HH',f.read(4))
                        if (item.header_offset+30+n+x)%4: raise ValueError('Alinhamento inválido: '+item.filename)
            os.replace(tmp,output)
            print('APK privado montado, SEM ASSINATURA:',output,output.stat().st_size,'bytes')
        finally:
            if tmp.exists():tmp.unlink()
if __name__=='__main__':main()
