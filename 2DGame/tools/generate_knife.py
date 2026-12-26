#!/usr/bin/env python3
"""Sprite Vex si pelempar pisau, dibangun dari frame player. Jalankan dari folder 2DGame.
Lembar 64x64: baris 0 depan, 1 belakang, 2 kiri, 3 kanan; kolom 0-1 diam, 2-7 jalan, 8-11 lempar (ayunan state 2)."""
import os
from PIL import Image

A = 'src/Aset/'
OUT = A + 'KnifeThrower/knife.png'
VIEWS = ['Front', 'Back', 'Left', 'Right']
# urutan Swing: tarik tangan (3, 4), ancang (1), lepas pisau (2)
THROW = [3, 4, 1, 2]

OUTLINE = (24, 18, 24)
def ramp(*c): return [tuple(x) for x in c]
RED    = ramp((96, 22, 32), (146, 34, 40), (190, 52, 48), (222, 92, 66))
VEST   = ramp((28, 40, 44), (40, 60, 62), (56, 82, 78), (78, 108, 98))
PANTS  = ramp((34, 28, 36), (52, 42, 48), (70, 58, 60), (90, 76, 74))
BOOT   = ramp((40, 24, 20), (62, 38, 26), (88, 54, 34), (112, 74, 46))
LEATH  = (132, 84, 42)
STEEL  = (214, 224, 232)

def is_skin(p):
    r, g, b, a = p
    return a > 200 and r > 70 and r > g >= b and r - b > 25

def tone(p):
    l = (p[0] * 3 + p[1] * 5 + p[2] * 2) / 10
    return 3 if l > 190 else 2 if l > 150 else 1 if l > 105 else 0

def dress(src, view):
    img = src.convert('RGBA')
    px = img.load()
    W, H = img.size
    solid = [(x, y) for y in range(H) for x in range(W) if px[x, y][3] > 200]
    top = min(y for _, y in solid)
    feet = max(y for _, y in solid)
    crown = [x for x, y in solid if y <= top + 4]
    cx = (min(crown) + max(crown)) / 2
    out = img.copy()
    o = out.load()
    neck = top + 12                      # baris pertama di bawah kepala
    waist = neck + max(5, (feet - neck) * 45 // 100)
    for y in range(H):
        for x in range(W):
            p = px[x, y]
            if not is_skin(p):
                continue
            t, dy = tone(p), y - top
            head = y < neck and abs(x - cx) <= 7
            if head:
                if dy <= 3 or (view == 'Back' and dy <= 9):
                    o[x, y] = RED[t] + (255,) if dy in (3, 4) or view != 'Back' else PANTS[t] + (255,)
                elif dy == 4:
                    o[x, y] = RED[max(0, t - 1)] + (255,)
                elif dy >= 9 and view != 'Back':
                    o[x, y] = RED[t] + (255,)          # syal menutup mulut
            elif abs(x - cx) >= 8 and y <= waist:
                pass                                   # telapak tangan tetap kulit
            elif y <= neck and view != 'Back':
                o[x, y] = RED[t] + (255,)
            elif y < waist:
                o[x, y] = VEST[t] + (255,)
            elif y == waist:
                o[x, y] = LEATH + (255,)
            elif y >= feet - 3:
                o[x, y] = BOOT[t] + (255,)
            else:
                o[x, y] = PANTS[t] + (255,)
    # sabuk pisau menyilang di dada/punggung
    slope = -1 if view in ('Back', 'Left') else 1
    for i, y in enumerate(range(neck + 1, waist)):
        x = int(cx) + slope * (i - (waist - neck) // 2)
        if 0 <= x < W and o[x, y][3] > 200 and o[x, y][:3] in VEST:
            o[x, y] = LEATH + (255,)
            if i % 2 == 1 and o[x + 1, y][:3] in VEST:
                o[x + 1, y] = STEEL + (255,)
    # ekor ikat kepala berkibar di belakang
    tail = {'Left': 1, 'Right': -1, 'Back': 1}.get(view)
    if tail:
        row = top + 4
        xs = [x for x, y in solid if y == row and abs(x - cx) <= 8]
        if xs:
            edge = max(xs) if tail > 0 else min(xs)
            for k, (ddx, ddy) in enumerate([(1, 0), (2, 1), (3, 1), (4, 2), (2, 2), (3, 3)]):
                x, y = edge + tail * ddx, row + ddy
                if 0 <= x < W and o[x, y][3] < 50:
                    o[x, y] = RED[1 if k > 3 else 2] + (255,)
    return out

def load(name):
    return Image.open(A + name + '.png')

sheet = Image.new('RGBA', (12 * 64, 4 * 64))
for row, v in enumerate(VIEWS):
    names = [v + 'Idle1', v + 'Idle1'] + [f'{v}Walk{i}' for i in range(1, 7)] + [f'{v}Swing ({i})' for i in THROW]
    for col, n in enumerate(names):
        sheet.paste(dress(load(n), v), (col * 64, row * 64))
os.makedirs(os.path.dirname(OUT), exist_ok=True)
sheet.save(OUT)
print(OUT, sheet.size)
