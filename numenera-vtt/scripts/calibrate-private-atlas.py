#!/usr/bin/env python3
"""Private derivative of the supplied Maps of the Ninth World vol. 1, printed pp. 5 and 35.
No copyrighted map pixels are embedded in this script. Manual visual readings are approximate;
hex grid is scaled from printed miles; land masks and travel durations are provisional table conventions.
Run: python scripts/calibrate-private-atlas.py --input ATLAS_PRIVADO.zip --out private_atlas
"""
import argparse, hashlib, io, json, math, zipfile
from pathlib import Path
from PIL import Image
# Pixel readings in a reference preview resized to the stated height. Values refer to visible map symbols.
REGIONS = [
 dict(slug='baluarte', image='steadfast.png', height=900, page=5, label='O Baluarte', bounds=(129,62,565,846), ruler=(143,275,300), origin=(358,335),
  land=[(129,62),(565,62),(565,846),(369,846),(368,814),(338,795),(331,769),(300,754),(274,732),(239,733),(225,707),(199,701),(170,670),(182,648),(196,616),(205,591),(221,565),(215,535),(202,508),(180,491),(202,463),(229,449),(231,419),(212,397),(175,414),(160,385),(179,363),(148,349),(161,326),(191,318),(217,292),(242,277),(241,252),(255,237),(217,225),(200,209),(195,185),(167,178),(166,144),(148,114),(129,92)],
  pois=[('charmonde','Charmonde',507,283),('fasten','Fasten',471,312),('monolito','Monólito Âmbar',392,270),('cidade-pontes','Cidade das Pontes',160,343),('redon','Redon',177,403),('omar','Omar',205,415),('redod','Redod',255,377),('jaston','Jaston',299,391),('sarrat','Castelo Sarrat',329,419),('auspar','Auspar',413,389),('bodrov','Bodrov',358,336),('shallamas','Shallamas',407,351),('kordech','Kordech',369,394),('beoth','Beoth',354,452),('boreg','Boreg',396,443),('ivrek','Ivrek',508,420),('thieva','Thieva',499,452),('yendh','Yendh',370,507),('mulen','Mulen',215,518),('dyna fell','Dynafell',324,543),('wyrfall','Wyrfall',286,483),('gharren','Gharren',290,573),('karein','Karein',194,610),('istlav','Istlav',303,623),('gavla','Gavla',242,656),('rarmon','Rarmon',423,630),('orilla','Orilla',341,664),('aian','Aian',354,701),('per-beston','Per Beston',442,681),('leguol amis','Leguolamis',526,604)], start='bodrov'),
 dict(slug='alem', image='beyond.png', height=1000, page=35, label='O Além', bounds=(144,68,629,941), ruler=(488,596,200), origin=(375,512),
  land=[(144,68),(629,68),(629,668),(609,652),(590,646),(565,666),(535,686),(505,705),(479,724),(449,738),(413,756),(386,778),(390,804),(414,833),(441,866),(454,897),(481,926),(475,941),(144,941)],
  pois=[('druissi','Druissi',375,512),('yosh-ul','Yosh-ul',393,192),('nulan','Nulan',560,186),('maquina-vazia','Máquina Vazia',241,251),('xabal','Xabal',443,309),('orgore','The Orgore',391,318),('white-lake','Lago Branco',486,342),('embered-peaks','Picos em Brasa',237,330),('legrash','Legrash',187,361),('be anstalk','O Pé de Feijão',346,419),('dichah','Dichah',496,425),('hidden-naresh','Naresh Oculta',180,509),('padun','Padun',319,557),('tevramere','Tevramere',406,514),('curtaris','Curtaris',245,575),('ephremon','Ephremon',309,610),('ingwald','Ingwald',237,663),('legiao','Legião Desatada',444,659),('quinlas','Quinlas',295,722),('redstone','Pedra Vermelha',361,744),('nebalich','Nebalich',414,748),('yenth','Torre de Yenth',355,758),('gulan','Gulan',259,763),('nihliesh','Nihliesh',184,821),('citadela','Cidadela do Santo de Ferro',300,861)],start='druissi')
]
def inside(x,y,poly):
    hit=False
    for (ax,ay),(bx,by) in zip(poly,poly[1:]+poly[:1]):
        if (ay>y)!=(by>y) and x<(bx-ax)*(y-ay)/(by-ay)+ax: hit=not hit
    return hit

def create(z, spec, out):
    im=Image.open(io.BytesIO(z.read(spec['image']))).convert('RGB');w,h=im.size
    ratio=h/spec['height']; x0,y0=spec['origin']; left,top,right,bottom=spec['bounds']; lo,hi,miles=spec['ruler']; d=(hi-lo)/miles*25
    def center(q,r):return x0+d*(q+r/2),y0+d*math.sqrt(3)/2*r
    # Smaller JPEG for reliable WebView storage, same dimensions/coordinates as original.
    dest=out/(spec['slug']+'.jpg');im.save(dest,quality=78,optimize=True)
    sha=hashlib.sha256(dest.read_bytes()).hexdigest()
    cells={}
    for r in range(math.floor((top-y0)/(d*math.sqrt(3)/2)),math.ceil((bottom-y0)/(d*math.sqrt(3)/2))+1):
        for q in range(math.floor((left-x0)/d-r/2),math.ceil((right-x0)/d-r/2)+1):
            x,y=center(q,r)
            if not(left<=x<=right and top<=y<=bottom):continue
            land=inside(x,y,spec['land'])
            cells[q,r]={'q':q,'r':r,'name':f'Hex {q},{r}','terrain':'terreno não revisado' if land else 'água ou área bloqueada (aprox.)','passable':land,'hours':8,'pois':[]}
    start=None
    for pid,name,x,y in spec['pois']:
        q,r=min(cells,key=lambda k:math.dist(center(*k),(x,y)))
        cell=cells[q,r]; cell['passable']=True;cell['terrain']='local cartografado'; cell['name']=name if not cell['pois'] else cell['name']+' / '+name
        cell['pois'].append({'id':pid.replace(' ','-'),'name':name,'kind':'Local cartografado','source':f'Maps of the Ninth World 1, p. {spec["page"]}, leitura visual aproximada','public':True,'pixel':{'x':round(x*ratio,2),'y':round(y*ratio,2)}})
        if pid==spec['start']:start=f'{q},{r}'
    assert start is not None
    a={'q':0,'r':0,'x':x0*ratio,'y':y0*ratio};b={'q':1,'r':0,'x':(x0+d)*ratio,'y':y0*ratio}
    raw={'format':'braseiro-atlas-v1','id':spec['slug']+'-leitura-visual-v2','name':spec['label']+' · grade de referência (provisória)','hexMiles':25,'start':start,'provenance':'Grade de 25 milhas derivada da escala impressa. POIs lidos visualmente; costa e transitabilidade aproximadas; terreno e duração de viagem exigem revisão. Não constitui cartografia canônica integral.','imageCalibration':{'width':w,'height':h,'sha256':sha,'a':a,'b':b,'source':f'Maps of the Ninth World 1, p. {spec["page"]}, escala impressa de {miles} milhas','ruler':{'previewHeight':spec['height'],'startX':lo,'endX':hi,'miles':miles},'pixelsPer25Miles':d*ratio},'hexes':list(cells.values())}
    (out/(spec['slug']+'-atlas.json')).write_text(json.dumps(raw,ensure_ascii=False,separators=(',',':')),encoding='utf8')
    print(spec['slug'],len(cells),'hexes',sum(x['passable'] for x in cells.values()),'passáveis',len(spec['pois']),'POIs',round(d*ratio,3),'px/25mi',dest.stat().st_size,'bytes JPEG')

def main():
    p=argparse.ArgumentParser();p.add_argument('--input',required=True);p.add_argument('--out',required=True);a=p.parse_args();out=Path(a.out);out.mkdir(parents=True,exist_ok=True)
    with zipfile.ZipFile(a.input) as z:
        for spec in REGIONS:create(z,spec,out)
if __name__=='__main__':main()
