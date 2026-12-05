#!/usr/bin/env python3
"""Preserve unacknowledged native images and cancel interrupted voice playback."""
from pathlib import Path
import sys
r=Path(sys.argv[1]);a=r/'classes/br/com/braseiro/cypher/MainActivity.smali';p=r/'classes2/br/com/braseiro/cypher/ParityBridge.smali'
def rep(s,a,b):
 assert s.count(a)==1,(a[:80],s.count(a));return s.replace(a,b)
s=p.read_text()
s=rep(s,'    :try_end_14\n    .catchall {:try_start_3 .. :try_end_14} :catchall_34', '''    # Do not overwrite a previous image until the WebView durably acknowledges it.
    invoke-virtual {p0}, Landroid/util/AtomicFile;->getBaseFile()Ljava/io/File;
    move-result-object v1
    invoke-virtual {v1}, Ljava/io/File;->exists()Z
    move-result v1
    if-eqz v1, :image_slot_available
    new-instance v1, Ljava/lang/IllegalStateException;
    const-string v2, "Ja existe uma imagem pendente. Confirme ou descarte no Numenera e compartilhe novamente."
    invoke-direct {v1, v2}, Ljava/lang/IllegalStateException;-><init>(Ljava/lang/String;)V
    throw v1
    :image_slot_available
    :try_end_14
    .catchall {:try_start_3 .. :try_end_14} :catchall_34''')
p.write_text(s)
s=a.read_text()
# Call the web layer before native voice is stopped. No state mutation or save on pause.
s=rep(s,'.method protected onPause()V\n    .registers 2\n', '''.method protected onPause()V
    .registers 4

    iget-object v0, p0, Lbr/com/braseiro/cypher/MainActivity;->web:Landroid/webkit/WebView;
    if-eqz v0, :skip_web_pause
    const-string v1, "window.onBraseiroPause&&window.onBraseiroPause()"
    const/4 v2, 0x0
    invoke-virtual {v0, v1, v2}, Landroid/webkit/WebView;->evaluateJavascript(Ljava/lang/String;Landroid/webkit/ValueCallback;)V
    :skip_web_pause
''')
a.write_text(s)
