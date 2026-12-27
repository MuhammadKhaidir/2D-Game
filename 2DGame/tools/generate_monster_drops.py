#!/usr/bin/env python3
"""Ikon drop monster (pixel art 32x32 -> 64x64). Jalankan dari folder 2DGame."""
from PIL import Image, ImageDraw

OUTLINE = (26, 16, 22, 255)

def outline(im):
    out = im.copy()
    for y in range(32):
        for x in range(32):
            if im.getpixel((x, y))[3]:
                continue
            for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                if 0 <= x + dx < 32 and 0 <= y + dy < 32 and im.getpixel((x + dx, y + dy))[3]:
                    out.putpixel((x, y), OUTLINE)
                    break
    return out

def heart(dark, mid, light, tube):
    """Jantung anatomis: dua bilik + pembuluh di atas."""
    im = Image.new('RGBA', (32, 32))
    d = ImageDraw.Draw(im)
    d.rectangle((11, 4, 14, 12), fill=tube)
    d.rectangle((17, 3, 21, 11), fill=tube)
    d.rectangle((21, 3, 24, 6), fill=tube)
    d.ellipse((5, 9, 18, 22), fill=dark)
    d.ellipse((13, 8, 27, 21), fill=dark)
    d.polygon([(6, 18), (26, 16), (20, 26), (15, 29)], fill=dark)
    d.ellipse((7, 10, 17, 20), fill=mid)
    d.ellipse((15, 9, 25, 18), fill=mid)
    d.polygon([(9, 18), (22, 16), (16, 26)], fill=mid)
    d.rectangle((9, 12, 11, 14), fill=light)
    d.rectangle((18, 11, 20, 12), fill=light)
    return im, d

# Putrid Heart: hijau busuk, pembuluh ungu kusam, ada lubang + tetesan
im, d = heart((52, 68, 34, 255), (100, 120, 52, 255), (168, 184, 88, 255), (92, 60, 82, 255))
for box in ((10, 19, 12, 20),):
    d.rectangle(box, fill=(34, 26, 24, 255))
d.line((16, 12, 17, 18, 14, 24), fill=(92, 60, 82, 255))
d.rectangle((21, 24, 22, 27), fill=(150, 196, 60, 255))
d.point((21, 29), fill=(150, 196, 60, 255))
outline(im).resize((64, 64), Image.NEAREST).save('src/drop/PutridHeart.png')

# Troll Heart: besar, hijau lumut kemerahan, urat menyala (regenerasi)
im, d = heart((88, 30, 34, 255), (150, 52, 46, 255), (222, 110, 84, 255), (66, 112, 72, 255))
glow = (138, 232, 112, 255)
d.line((14, 11, 16, 17, 13, 21, 16, 26), fill=glow)
d.line((16, 17, 21, 19, 23, 16), fill=glow)
for p in ((4, 7), (27, 24), (5, 25)):                 # tanda plus = pulih
    d.line((p[0] - 1, p[1], p[0] + 1, p[1]), fill=glow)
    d.line((p[0], p[1] - 1, p[0], p[1] + 1), fill=glow)
outline(im).resize((64, 64), Image.NEAREST).save('src/drop/TrollHeart.png')

# Colossus Soul: kristal ungu gelap dengan inti berdenyut
im = Image.new('RGBA', (32, 32))
d = ImageDraw.Draw(im)
d.polygon([(16, 2), (24, 10), (22, 24), (16, 30), (10, 24), (8, 10)], fill=(62, 26, 100, 255))
d.polygon([(16, 2), (16, 30), (10, 24), (8, 10)], fill=(88, 40, 140, 255))
d.polygon([(16, 2), (12, 10), (16, 14), (20, 10)], fill=(150, 90, 210, 255))
d.polygon([(3, 17), (7, 14), (8, 22), (5, 25)], fill=(88, 40, 140, 255))
d.polygon([(28, 14), (30, 19), (26, 24), (24, 19)], fill=(62, 26, 100, 255))
d.ellipse((11, 12, 21, 22), fill=(174, 84, 232, 255))
d.ellipse((13, 14, 19, 20), fill=(232, 170, 255, 255))
d.rectangle((15, 16, 17, 18), fill=(255, 244, 255, 255))
d.line((12, 8, 11, 11), fill=(214, 172, 255, 255))
for p in ((5, 6), (26, 5), (27, 29)):
    d.point(p, fill=(200, 130, 255, 255))
outline(im).resize((64, 64), Image.NEAREST).save('src/drop/ColossusSoul.png')
