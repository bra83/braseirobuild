#!/usr/bin/env python3
"""Gera pacotes privados braseiro-atlas-v1 a partir de Maps of the Ninth World 1 & 2 (não comitar imagens licenciadas)."""
import argparse, json, os, sys
try:
    import pymupdf
except ImportError:
    print("Instale pymupdf (pip install pymupdf) para renderizar os PDFs.", file=sys.stderr)
    sys.exit(1)

STEADFAST_HEXES = [
    {"q":0,"r":0,"name":"Qi (Capital)","terrain":"cidade","passable":True,"hours":4,"pois":[{"id":"poi-qi","name":"Qi","kind":"Capital","source":"Numenera Cap. 11, p. 166","public":True}]},
    {"q":1,"r":0,"name":"Navarene Oriental","terrain":"planície","passable":True,"hours":8,"pois":[{"id":"poi-charmonde","name":"Charmonde","kind":"Cidade","source":"Numenera Cap. 11, p. 138","public":True}]},
    {"q":2,"r":-1,"name":"Fasten e Monólito Âmbar","terrain":"ermas","passable":True,"hours":8,"pois":[{"id":"poi-fasten","name":"Fasten","kind":"Vila","source":"Numenera Cap. 11, p. 140","public":True},{"id":"poi-monolito","name":"O Monólito Âmbar","kind":"Maravilha","source":"Numenera Cap. 11, p. 144","public":False}]},
    {"q":0,"r":1,"name":"Reino Marítimo de Ghan","terrain":"rio","passable":True,"hours":8,"pois":[{"id":"poi-cidade-pontes","name":"A Cidade das Pontes","kind":"Cidade","source":"Numenera Cap. 11, p. 145","public":True}]},
    {"q":-1,"r":1,"name":"Draolis","terrain":"colinas","passable":True,"hours":10,"pois":[{"id":"poi-sarrat","name":"Castelo Sarrat","kind":"Fortaleza","source":"Numenera Cap. 11, p. 150","public":True}]},
    {"q":-1,"r":0,"name":"Thaemor","terrain":"montanhas","passable":True,"hours":12,"pois":[{"id":"poi-auspar","name":"Auspar","kind":"Cidade","source":"Numenera Cap. 11, p. 153","public":True}]},
    {"q":0,"r":-1,"name":"Malevich","terrain":"planície","passable":True,"hours":8,"pois":[{"id":"poi-invicto","name":"Invicto","kind":"Cidade","source":"Numenera Cap. 11, p. 156","public":True}]},
    {"q":1,"r":-1,"name":"Iscobal","terrain":"floresta","passable":True,"hours":10,"pois":[{"id":"poi-mulen","name":"Mulen","kind":"Cidade","source":"Numenera Cap. 11, p. 159","public":True}]},
    {"q":1,"r":1,"name":"Império Pítaro","terrain":"planície","passable":True,"hours":8,"pois":[{"id":"poi-rarmon","name":"Rarmon","kind":"Cidade","source":"Numenera Cap. 11, p. 162","public":True}]},
    {"q":2,"r":0,"name":"Milave","terrain":"colinas","passable":True,"hours":10,"pois":[{"id":"poi-aian","name":"Aian","kind":"Cidade","source":"Numenera Cap. 11, p. 164","public":True}]}
]

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--maps1", required=True, help="Caminho para maps-of-the-ninth-world-1.pdf")
    ap.add_argument("--out", required=True, help="Diretório privado de saída")
    args = ap.parse_args()
    os.makedirs(args.out, exist_ok=True)
    doc = pymupdf.open(args.maps1)
    # Página 5: The Steadfast (índice 4), Página 35: The Beyond (índice 34)
    for idx, slug in [(4, "steadfast"), (34, "beyond")]:
        page = doc[idx]
        pix = page.get_pixmap(dpi=150)
        img_path = os.path.join(args.out, f"{slug}.png")
        pix.save(img_path)
        print(f"Renderizado {img_path}: {pix.width}x{pix.height} px")
    atlas_json = {
        "format": "braseiro-atlas-v1",
        "id": "baluarte-demonstracao-nao-calibrada",
        "name": "Demonstração de dez hexágonos NÃO calibrados",
        "hexMiles": 25,
        "provenance": "Amostra de teste; coordenadas e adjacências não foram medidas no mapa oficial.",
        "start": "0,0",
        "hexes": STEADFAST_HEXES
    }
    json_path = os.path.join(args.out, "baluarte-atlas.json")
    with open(json_path, "w", encoding="utf-8") as f:
        json.dump(atlas_json, f, ensure_ascii=False, indent=2)
    print(f"Atlas JSON salvo em {json_path}")

if __name__ == "__main__":
    main()
