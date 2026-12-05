#!/usr/bin/env python3
"""Build original, concise PT-BR reference cards from private Bestiary 1 text; no PDF text included in output."""
from pathlib import Path
import re,json,sys
src=Path(sys.argv[1]);dest=Path(sys.argv[2]);pages=src.read_text().split('\f')
translations={'ACCELERATOR':'Acelerador','ASTRAPHIN MONOLITH':'Monólito Astraphin','BELLOWHEART':'Coração Uivante','BLITZER':'Fulminador','TICK SCION':'Prole do Carrapato','CAVE QUI':'Qui das Cavernas','CURSED QUI':'Qui Amaldiçoado','CHANCE MOTH':'Mariposa da Sorte','CHRONAL FEEDER':'Devorador Cronal','DECANTED':'Decantado','DIMENSIONAL HUSK':'Casca Dimensional','EARTHSHAKER':'Abalador da Terra','EDACIOUS DESTROYER':'Destruidor Voraz','EMBER SCION':'Prole das Brasas','ENCEPHALON':'Encéfalo','ERGOVORE HOUND':'Cão Ergívoro','ERULIAN MASTER':'Mestre Eruliano','FALLING MAW':'Fauce Cadente','FERNO WALKER':'Andarilho Ferno','FLESH PUP':'Filhote de Carne','FLYING ELCHIN':'Elchin Voador','FRILLED BAUL':'Baul de Colar','GAZER':'Observador','GLACIER SLIME':'Lodo Glacial','GREY SAMPLER':'Coletor Cinzento','HERDER':'Pastor','HEX STINGER':'Ferrão do Hex','KALYPTEIN CRAB':'Caranguejo Kalyptein','THE KIPRUS':'O Kiprus','LLARIC SCORPION':'Escorpião Llaric','MARTELING WHALE':'Baleia Marteling','MERKADIAN SOLDIER':'Soldado Merkadiano','NAGAINA DEFENDER':'Defensor Nagaina','AWAKENED NAGAINA SLEEPER':'Nagaina Dormente Desperto','NAGAINA MATRON':'Matriarca Nagaina','NIBOVIAN CHILD':'Criança Niboviana','NIBOVIAN COMPANION':'Companheiro Niboviano','PEERLESS':'Inigualável','PROGENITOR':'Progenitor','PYGMY HAPAX':'Hapax Pigmeu','RAHENUM COURSER':'Corredor Rahenum','RELENTLESS REAPER':'Ceifador Incansável','SCRIVENER':'Escriba','SILVER ORPHAN':'Órfão Prateado','SKYSMASHER':'Esmagador do Céu','SLICER BEETLE':'Besouro Cortador','STELLAR WEAVER':'Tecelão Estelar','SYZYGY GHOUL':'Carniçal de Sizígia','TERROR BIRD':'Ave do Terror','WARDER':'Guardião','WEAPONIZED MEME':'Meme Armamentizado'}
pat=re.compile(r'^\s*(?:SIZE COMPARISON\s+)?([A-Z][A-Z0-9É’\' -]{2,90}?)\s+(\d{1,2})\s*\((\d+)\)(?:\s+SIZE COMPARISON)?\s*$',re.M)
rows=[]
for i in range(21,140):
 p=pages[i].replace('\x08',' ');ms=list(pat.finditer(p))
 for j,m in enumerate(ms):
  name,level,target=m.group(1).strip(),int(m.group(2)),int(m.group(3));seg=p[m.end():ms[j+1].start() if j+1<len(ms) else len(p)]
  def field(k):
   f=re.search(r'\b'+re.escape(k)+r':\s*([^\n]+)',seg)
   return re.split(r'\s{3,}',f.group(1).strip())[0] if f else ''
  title=translations.get(name,name.title());nameId=re.sub('[^a-z0-9]+','-',name.lower()).strip('-')
  parts=[f'Nível {level}',f'Alvo impresso {target}']
  for k,label in [('Health','Vitalidade'),('Damage Inflicted','Dano'),('Armor','Armadura')]:
   val=field(k);num=re.match(r'\d+',val)
   if num:parts.append(label+' '+num.group()+(' (valor de referência; confira variações e condições)' if re.search(r'\b(or|see|versus|various|young|bite|adults|points? \(|\+)|[–-]\d',val,re.I) else ''))
   elif k=='Armor':parts.append('Armadura não indicada neste trecho')
  movement=field('Movement');ranges=[pt for en,pt in [('immediate','imediato'),('short','curto'),('long','longo'),('none','imóvel')] if re.search(r'\b'+en+r'\b',movement,re.I)]
  if ranges:parts.append('Movimento: '+', '.join(ranges)+(' (conforme modo de deslocamento)' if len(ranges)>1 else ''))
  # These stat references are not automated attacks. Never infer missing armor or special defenses.
  rows.append({'id':'best1:'+nameId,'category':'Bestiário suplementar','title':title,'summary':'. '.join(parts)+'. Ficha de referência: ataques especiais, modificações, defesas e intrusões exigem consulta à página indicada.','source':f'The Ninth World Bestiary (2014), p. {i-1}','aliases':[name.title()],'referenceOnly':True})
assert len(rows)>90 and len({r['id'] for r in rows})==len(rows)
# Offline module usable both in Node tests and browser WebView.
dest.write_text('/* Resumos mecânicos de referência. Conteúdo original em PT-BR; não inclui texto do PDF. */\n(function(root){const rows='+json.dumps(rows,ensure_ascii=False,separators=(',',':'))+';if(typeof module===\'object\')module.exports=rows;else root.SupplementalBestiary=rows;})(globalThis);\n')
print(len(rows))
