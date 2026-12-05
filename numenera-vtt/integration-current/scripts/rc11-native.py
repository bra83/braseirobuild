#!/usr/bin/env python3
"""Apply to the disassembled classes.dex of verified RC9. No APK generation."""
from pathlib import Path
import sys
p=Path(sys.argv[1])/'br/com/braseiro/cypher'
N='Lbr/com/braseiro/cypher/NativeDice3DOverlay;'
D='Lbr/com/braseiro/cypher/MainActivity$AndroidDice;'
A='Lbr/com/braseiro/cypher/MainActivity;'
def replace(s,a,b):
 assert s.count(a)==1,(a[:80],s.count(a));return s.replace(a,b)
f=p/'NativeDice3DOverlay.smali';s=f.read_text();s=replace(s,'.field private static sharedSound:', '.field private static activeDialog:Landroid/app/Dialog;\n\n.field private static sharedSound:')
s=replace(s,'    .line 257\n    invoke-virtual {v1}, Landroid/app/Dialog;->show()V',f'    .line 257\n    sput-object v1, {N}->activeDialog:Landroid/app/Dialog;\n    invoke-virtual {{v1}}, Landroid/app/Dialog;->show()V')
# Callback on main thread. Clear only the dialog being dismissed.
s=replace(s,'    .line 241\n    invoke-virtual {p0, p1}',f'''    sget-object p5, {N}->activeDialog:Landroid/app/Dialog;
    # The dismiss callback receives a DialogInterface, so preserve the parameter before reuse.
    .line 241
    invoke-virtual {{p0, p1}}''')
# Fix the above replacement to use the original callback argument, not the loaded field.
s=replace(s,f'''    sget-object p5, {N}->activeDialog:Landroid/app/Dialog;
    # The dismiss callback receives a DialogInterface, so preserve the parameter before reuse.
    .line 241''',f'''    # p5 is the actual dismissed dialog. Compare by identity before clearing the reference.
    invoke-static {{p5}}, {N}->clearDialog(Landroid/content/DialogInterface;)V
    .line 241''')
s+='''
.method private static clearDialog(Landroid/content/DialogInterface;)V
    .registers 3
    sget-object v0, Lbr/com/braseiro/cypher/NativeDice3DOverlay;->activeDialog:Landroid/app/Dialog;
    if-ne v0, p0, :done
    const/4 v1, 0x0
    sput-object v1, Lbr/com/braseiro/cypher/NativeDice3DOverlay;->activeDialog:Landroid/app/Dialog;
    :done
    return-void
.end method
.method static cancelCurrent()V
    .registers 1
    sget-object v0, Lbr/com/braseiro/cypher/NativeDice3DOverlay;->activeDialog:Landroid/app/Dialog;
    if-eqz v0, :done
    invoke-static {v0}, Lbr/com/braseiro/cypher/NativeDice3DOverlay;->dismiss(Landroid/app/Dialog;)V
    :done
    return-void
.end method
'''
f.write_text(s)
f=p/'MainActivity$AndroidDice.smali';s=f.read_text();s=replace(s,'.field final synthetic this$0:', '.field private requestId:Ljava/lang/String;\n\n.field final synthetic this$0:')
s=replace(s,'    .line 639\n    nop\n',f'''    .line 639
    invoke-static {{}}, Lbr/com/braseiro/cypher/Dice3DOverlay;->isActive()Z
    move-result v0
    if-nez v0, :request_already_active
    iput-object p1, p0, {D}->requestId:Ljava/lang/String;
    :request_already_active
    nop
''')
# v0 originally contains empty string (also default actor name) -- restore after check.
s=replace(s,'    :request_already_active\n    nop','    :request_already_active\n    const-string v0, ""\n    nop')
s+=f'''
.method public cancel(Ljava/lang/String;)V
    .registers 4
    .annotation runtime Landroid/webkit/JavascriptInterface;
    .end annotation
    iget-object v0, p0, {D}->this$0:{A}
    new-instance v1, Lbr/com/braseiro/cypher/DiceCancelTask;
    invoke-direct {{v1, p0, p1}}, Lbr/com/braseiro/cypher/DiceCancelTask;-><init>({D}Ljava/lang/String;)V
    invoke-virtual {{v0, v1}}, {A}->runOnUiThread(Ljava/lang/Runnable;)V
    return-void
.end method
.method cancelIfCurrent(Ljava/lang/String;)V
    .registers 3
    iget-object v0, p0, {D}->requestId:Ljava/lang/String;
    if-eqz v0, :done
    invoke-virtual {{v0, p1}}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z
    move-result v0
    if-eqz v0, :done
    invoke-static {{}}, {N}->cancelCurrent()V
    :done
    return-void
.end method
''';f.write_text(s)
(p/'DiceCancelTask.smali').write_text(f'''.class final Lbr/com/braseiro/cypher/DiceCancelTask;
.super Ljava/lang/Object;
.implements Ljava/lang/Runnable;
.field private final owner:{D}
.field private final request:Ljava/lang/String;
.method constructor <init>({D}Ljava/lang/String;)V
    .registers 3
    invoke-direct {{p0}}, Ljava/lang/Object;-><init>()V
    iput-object p1, p0, Lbr/com/braseiro/cypher/DiceCancelTask;->owner:{D}
    iput-object p2, p0, Lbr/com/braseiro/cypher/DiceCancelTask;->request:Ljava/lang/String;
    return-void
.end method
.method public run()V
    .registers 3
    iget-object v0, p0, Lbr/com/braseiro/cypher/DiceCancelTask;->owner:{D}
    iget-object v1, p0, Lbr/com/braseiro/cypher/DiceCancelTask;->request:Ljava/lang/String;
    invoke-virtual {{v0, v1}}, {D}->cancelIfCurrent(Ljava/lang/String;)V
    return-void
.end method
''')
f=p/'MainActivity.smali';s=f.read_text();s=replace(s,'.method protected onDestroy()V\n    .registers 5\n',f'.method protected onDestroy()V\n    .registers 5\n\n    invoke-static {{}}, {N}->cancelCurrent()V\n');f.write_text(s)
