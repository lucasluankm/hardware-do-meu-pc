#!/usr/bin/env python3
"""Gera as miniaturas transparentes das placas candidatas (aba Upgrades).

As fotos originais (fundo branco) ficam em tools/img-originais/. O fundo
branco conectado às bordas é removido por flood fill, gerando PNG com
transparência que se funde ao card nos temas claro e escuro — sem
retângulo branco destoante. Saída: assets/img/<nome>-thumb.png
(~112 px de exibição, gerada com 336 px para telas densas, quantizada).

Uso: python3 tools/make-thumbs.py   (precisa de Pillow)
"""
from collections import deque
from pathlib import Path

from PIL import Image, ImageFilter

ROOT = Path(__file__).resolve().parent.parent
NAMES = ["rtx3070", "rx7600", "rx9050"]


def remove_white_background(im):
    w, h = im.size
    px = im.load()

    def near_white(x, y):
        r, g, b = px[x, y]
        return r > 238 and g > 238 and b > 238

    bg = bytearray(w * h)
    queue = deque()
    for x in range(w):
        for y in (0, h - 1):
            if near_white(x, y) and not bg[y * w + x]:
                bg[y * w + x] = 1
                queue.append((x, y))
    for y in range(h):
        for x in (0, w - 1):
            if near_white(x, y) and not bg[y * w + x]:
                bg[y * w + x] = 1
                queue.append((x, y))
    while queue:
        x, y = queue.popleft()
        for nx, ny in ((x + 1, y), (x - 1, y), (x, y + 1), (x, y - 1)):
            if 0 <= nx < w and 0 <= ny < h and not bg[ny * w + nx] and near_white(nx, ny):
                bg[ny * w + nx] = 1
                queue.append((nx, ny))

    alpha = Image.new("L", (w, h), 0)
    ap = alpha.load()
    for y in range(h):
        for x in range(w):
            if not bg[y * w + x]:
                ap[x, y] = 255
    # Erode 1px (tira a franja branca da borda) e suaviza.
    alpha = alpha.filter(ImageFilter.MinFilter(3)).filter(ImageFilter.GaussianBlur(1))
    out = im.convert("RGBA")
    out.putalpha(alpha)
    return out.crop(alpha.getbbox())


for name in NAMES:
    src = ROOT / "tools" / "img-originais" / f"{name}.jpg"
    thumb = remove_white_background(Image.open(src).convert("RGB"))
    thumb.thumbnail((336, 336), Image.LANCZOS)
    thumb = thumb.quantize(colors=256, method=Image.FASTOCTREE)
    dest = ROOT / "assets" / "img" / f"{name}-thumb.png"
    thumb.save(dest, optimize=True)
    print(f"{dest.relative_to(ROOT)}: {thumb.size}, {dest.stat().st_size} bytes")
