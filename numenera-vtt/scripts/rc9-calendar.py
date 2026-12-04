#!/usr/bin/env python3
"""RC9: corrigir calendário sobre assets da RC8, sem alterar horas decorridas."""
from pathlib import Path
import sys
root=Path(sys.argv[1])
changes={
'engine.js':[("Math.floor(hours/24)","Math.floor(hours/28)",3),("h.flexSkill={name:k,day}","h.flexSkill={name:k,day,dayLength:28}",1)],
'atlas-core.js':[("w.hours%24,period=hour<5?'madrugada':hour<12?'manhã':hour<18?'tarde':hour<20?'crepúsculo':'noite'","w.hours%28,period=hour<6?'madrugada':hour<14?'manhã':hour<21?'tarde':hour<23?'crepúsculo':'noite'",1)],
'living-world.js':[("Math.floor(totalHours/24)+1,h=totalHours%24","Math.floor(totalHours/28)+1,h=totalHours%28",1),("Math.floor((day-1)/90)%4","Math.floor(((day-1)%312)/78)",1),("h<5?'Madrugada':h<12?'Manhã':h<18?'Tarde':h<20?'Crepúsculo':'Noite'","h<6?'Madrugada':h<14?'Manhã':h<21?'Tarde':h<23?'Crepúsculo':'Noite'",1)],
'ui.js':[("day=Math.floor(m/1440)+1,h=Math.floor(m%1440/60)","day=Math.floor(m/1680)+1,h=Math.floor(m%1680/60)",1),(" if(migrateBundledAtlas(state))changed=true;"," // Perícias diárias antigas usam dias de 24 h. Não reativar benefícios expirados.\n for(const h of state.heroes){const f=h.flexSkill;if(f&&f.dayLength!==28){if(f.day===Math.floor(state.world.hours/24))h.flexSkill={...f,day:Math.floor(state.world.hours/28),dayLength:28};else delete h.flexSkill;changed=true;}}\n if(migrateBundledAtlas(state))changed=true;",1)],
}
# Não modificar nada se qualquer âncora divergir.
result={}
for name,replacements in changes.items():
 p=root/name;s=p.read_text()
 for old,new,count in replacements:
  if s.count(old)!=count:raise SystemExit(f'{name}: âncora divergente: {old[:80]} ({s.count(old)} != {count})')
  s=s.replace(old,new)
 result[p]=s
for p,s in result.items():p.write_text(s)
