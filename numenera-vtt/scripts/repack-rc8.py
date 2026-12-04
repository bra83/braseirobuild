#!/usr/bin/env python3
"""RC8 overlay, preserving verified RC7 private assets and native logic; only named hooks change."""
from pathlib import Path
import sys,zipfile,hashlib,struct,subprocess,tempfile,os
BASE='3f4bdb9e1e062628e591279338ca32aa666b445e464941f4ab768c043ad5f622'
def sha(data):return hashlib.sha256(data).hexdigest()
def replace_once(s,a,b):
 if s.count(a)!=1:raise ValueError('Âncora ausente ou duplicada: '+a[:100])
 return s.replace(a,b)
def patch_native(s):
 s=replace_once(s,'.field private web:Landroid/webkit/WebView;','.field private web:Landroid/webkit/WebView;\n\n.field private parityBridge:Lbr/com/braseiro/cypher/ParityBridge;')
 a='    const-string v0, "file:///android_asset/index.html"'
 s=replace_once(s,a,'    new-instance v0, Lbr/com/braseiro/cypher/ParityBridge;\n    invoke-direct {v0, p0, p1}, Lbr/com/braseiro/cypher/ParityBridge;-><init>(Landroid/app/Activity;Landroid/webkit/WebView;)V\n    iput-object v0, p0, Lbr/com/braseiro/cypher/MainActivity;->parityBridge:Lbr/com/braseiro/cypher/ParityBridge;\n\n'+a)
 a='.method private handleIncomingIntent(Landroid/content/Intent;)V\n    .registers 4'
 s=replace_once(s,a,a+'\n\n    invoke-static {p1}, Lbr/com/braseiro/cypher/ParityBridge;->normalizeSharedIntent(Landroid/content/Intent;)Landroid/content/Intent;\n    move-result-object p1')
 a='    invoke-direct {p0, p1}, Lbr/com/braseiro/cypher/MainActivity;->ingestImageUri(Landroid/net/Uri;)Lorg/json/JSONObject;\n\n    move-result-object p1'
 # Confine the replacement to handleIncomingIntent.
 begin=s.index('.method private handleIncomingIntent(');end=s.index('.end method',begin);original=s;s=s[begin:end]
 s=replace_once(s,a,a+'\n    invoke-static {p0, p1}, Lbr/com/braseiro/cypher/ParityBridge;->persistShared(Landroid/content/Context;Lorg/json/JSONObject;)Lorg/json/JSONObject;\n    move-result-object p1')
 a='    iput-object v0, p0, Lbr/com/braseiro/cypher/MainActivity;->pendingSharedMediaJson:Ljava/lang/String;'
 s=replace_once(s,a,a+'\n    invoke-virtual {p0}, Lbr/com/braseiro/cypher/MainActivity;->getIntent()Landroid/content/Intent;\n    move-result-object v0\n    if-eqz v0, :rc8_intent_cleared\n    const/4 v1, 0x0\n    invoke-virtual {v0, v1}, Landroid/content/Intent;->setAction(Ljava/lang/String;)Landroid/content/Intent;\n    :rc8_intent_cleared')
 s=original[:begin]+s+original[end:]
 a='.method protected onDestroy()V\n    .registers 5'
 s=replace_once(s,a,a+'\n    iget-object v0, p0, Lbr/com/braseiro/cypher/MainActivity;->parityBridge:Lbr/com/braseiro/cypher/ParityBridge;\n    if-eqz v0, :rc8_destroy_done\n    invoke-virtual {v0}, Lbr/com/braseiro/cypher/ParityBridge;->dispose()V\n    :rc8_destroy_done')
 a='.method protected onPause()V\n    .registers 2'
 s=replace_once(s,a,a+'\n    iget-object v0, p0, Lbr/com/braseiro/cypher/MainActivity;->parityBridge:Lbr/com/braseiro/cypher/ParityBridge;\n    if-eqz v0, :rc8_pause_done\n    invoke-virtual {v0}, Lbr/com/braseiro/cypher/ParityBridge;->stopTts()V\n    :rc8_pause_done')
 return s

def manifest(data):
 before='0.10.0-rc7'.encode('utf-16le');after='0.10.0-rc8'.encode('utf-16le')
 assert data.count(before)==1 and struct.unpack_from('<IIIHBBI',data,1968)==(36,8,0xffffffff,8,0,16,13)
 b=bytearray(data.replace(before,after));struct.pack_into('<I',b,1984,14);return bytes(b)
def sig(n):
 n=n.upper();return n.startswith('META-INF/') and (n.endswith(('.RSA','.DSA','.EC','.SF')) or n=='META-INF/MANIFEST.MF' or n.startswith('META-INF/SIG-'))
def write(z,n,data,ctype):
 i=zipfile.ZipInfo(n);i.compress_type=ctype
 if ctype==zipfile.ZIP_STORED:
  pad=(-(z.fp.tell()+30+len(n.encode('utf-8'))+4))%4;i.extra=struct.pack('<HH',0xd935,pad)+b'\0'*pad
 z.writestr(i,data)
def build(base,overlay,tools,out):
 base=Path(base);overlay=Path(overlay);tools=Path(tools);out=Path(out)
 if sha(base.read_bytes())!=BASE:raise ValueError('APK RC7 base divergente')
 with tempfile.TemporaryDirectory() as t,zipfile.ZipFile(base) as z:
  t=Path(t);src=t/'classes.dex';src.write_bytes(z.read('classes.dex'))
  cp=str(tools/'lib/*');smali=t/'smali';new=t/'new.dex'
  subprocess.run(['java','-cp',cp,'org.jf.baksmali.Main','disassemble',str(src),'-o',str(smali)],check=True)
  main=smali/'br/com/braseiro/cypher/MainActivity.smali';main.write_text(patch_native(main.read_text()))
  subprocess.run(['java','-cp',cp,'org.jf.smali.Main','assemble',str(smali),'-o',str(new)],check=True)
  verify=t/'check';subprocess.run(['java','-cp',cp,'org.jf.baksmali.Main','disassemble',str(new),'-o',str(verify)],check=True)
  verify_main=(verify/'br/com/braseiro/cypher/MainActivity.smali').read_text()
  for symbol in ['normalizeSharedIntent','persistShared','ParityBridge;-><init>','ParityBridge;->dispose','ParityBridge;->stopTts']:
   if symbol not in verify_main:raise ValueError('Integração nativa ausente: '+symbol)
  bridge=(tools/'bridge.dex').read_bytes();assert bridge.startswith(b'dex\n')
  changes={'classes.dex':new.read_bytes(),'AndroidManifest.xml':manifest(z.read('AndroidManifest.xml'))}
  for name in ['index.html','ui.js','mesa.css']:
   data=z.read('assets/'+name).decode();
   if name=='index.html':data=replace_once(data,'<script src="tabletop.js"></script>','<script src="tabletop.js"></script><script src="parity-core.js"></script><script src="offline-content.js"></script><script src="parity-ui.js"></script>')
   elif name=='ui.js':
    data=replace_once(data,"if(window.AndroidMedia?.consumePendingSharedImage){const shared=AndroidMedia.consumePendingSharedImage();if(shared)window.onAndroidMediaImported('shared',shared)}\n",'')
    data=replace_once(data,"f.name+(f.enName?' ('+f.enName+')':'')",'f.name')
   elif name=='mesa.css':data+=(overlay/'parity.css').read_text()
   changes['assets/'+name]=data.encode()
  added={'classes2.dex':bridge,**{'assets/'+name:(overlay/name).read_bytes() for name in ['parity-core.js','offline-content.js','parity-ui.js']}}
  assert not set(added).intersection(z.namelist())
  for name,data in {**changes,**added}.items():
   if name.endswith('.js'):
    f=t/Path(name).name;f.write_bytes(data);subprocess.run(['node','--check',str(f)],check=True)
  with zipfile.ZipFile(out,'w',allowZip64=False) as w:
   for i in z.infolist():
    if not sig(i.filename):write(w,i.filename,changes.get(i.filename,z.read(i)),i.compress_type)
   for name,data in added.items():write(w,name,data,zipfile.ZIP_DEFLATED)
  with zipfile.ZipFile(out) as w:
   assert w.testzip() is None
   for i in z.infolist():
    if not sig(i.filename) and i.filename not in changes:assert w.read(i.filename)==z.read(i.filename),i.filename
   assert len([n for n in w.namelist() if n.startswith('assets/audio/private/track-')])==20
   assert w.read('assets/atlas-preloaded.js')==z.read('assets/atlas-preloaded.js')
 print('APK RC8 sem assinatura, SHA-256:',sha(out.read_bytes()))
if __name__=='__main__':
 if len(sys.argv)!=5:raise SystemExit('Uso: repack-rc8.py RC7.apk overlay/ bridge-tools/ saida.apk')
 build(*sys.argv[1:])
