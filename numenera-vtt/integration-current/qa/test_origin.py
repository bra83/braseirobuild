"""Load the exact asset scripts into a real Chromium DOM without navigating.
The container blocks file:// and local HTTP(S) navigation. This deliberately
mocks storage and provider bridges; it does not assert Android or IndexedDB I/O.
"""
from pathlib import Path
import re
ROOT=(Path(__file__).resolve().parents[1]/'app/src/main/assets').resolve()
HTML=(ROOT/'index.html').read_text()
SCRIPTS=re.findall(r'<script src="([^"]+)"></script>',HTML)
HTML=re.sub(r'<script src="[^"]+"></script>','',HTML).replace('<link rel="stylesheet" href="mesa.css">','<style>'+ (ROOT/'mesa.css').read_text()+'</style>')
def boot(page,init='',items=None):
    page.set_content(HTML)
    page.evaluate('''items=>{window.qaSavedItems=items;Object.defineProperty(window,'localStorage',{configurable:true,value:{getItem:k=>items[k]??null,setItem:(k,v)=>items[k]=String(v),removeItem:k=>delete items[k]}});Object.defineProperty(window,'sessionStorage',{configurable:true,value:{getItem:k=>items['session:'+k]??null,setItem:(k,v)=>items['session:'+k]=String(v),removeItem:k=>delete items['session:'+k]}});}''',items or {})
    if init:page.evaluate('()=>{'+init+'}')
    for f in SCRIPTS:page.add_script_tag(content=(ROOT/f).read_text())
