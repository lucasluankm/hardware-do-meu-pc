#!/usr/bin/env python3
"""Ícone v2.0 (escolhido pelo Lucas): gabinete de frente em fundo
preto/escuro, contorno do gabinete em linha branca/creme fina e 3 fans
desenhadas só com uma linha fina vermelha em círculo e uma bolinha azul
no meio de cada uma — nada de borda grossa."""
from pathlib import Path
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[1]
SIZES = {"mipmap-mdpi":48,"mipmap-hdpi":72,"mipmap-xhdpi":96,"mipmap-xxhdpi":144,"mipmap-xxxhdpi":192}
SCALE = 8
BG=(23,19,16,255); CREAM=(232,220,195,255); RED=(239,68,68,255); BLUE=(59,130,246,255)

def draw(size):
    s=size*SCALE
    img=Image.new("RGBA",(s,s),(0,0,0,0)); d=ImageDraw.Draw(img)
    # fundo escuro arredondado (preenche o ícone; o Android recorta)
    d.rounded_rectangle([0,0,s,s],radius=int(0.20*s),fill=BG)
    # gabinete de frente: contorno creme fino
    x0,y0,x1,y1=0.315*s,0.10*s,0.685*s,0.90*s
    d.rounded_rectangle([x0,y0,x1,y1],radius=int(0.045*s),outline=CREAM,width=max(2,int(0.016*s)))
    cx=(x0+x1)/2; r=0.105*s
    for cy in (0.265*s,0.50*s,0.735*s):
        # fan: uma linha fina vermelha em círculo
        d.ellipse([cx-r,cy-r,cx+r,cy+r],outline=RED,width=max(2,int(0.014*s)))
        # bolinha azul no meio
        br=0.032*s
        d.ellipse([cx-br,cy-br,cx+br,cy+br],fill=BLUE)
    return img.resize((size,size),Image.LANCZOS)

for folder,size in SIZES.items():
    out=ROOT/"res"/folder/"ic_launcher.png"; out.parent.mkdir(parents=True,exist_ok=True)
    draw(size).save(out); print(out.relative_to(ROOT),size)
