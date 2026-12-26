#!/usr/bin/env python3
"""
Sprite Sword Taoist (idle melayang di atas pedang). Butuh pillow.
    python3 tools/generate_sword_taoist.py   -> src/Aset/SwordTaoist/idle.png, float.png
Badan = sprite player (FrontIdle1 dst.), pedang = BasicSword.png diwarnai biru. Jubah & rambut digambar di sini.
Sheet: baris = arah (0 depan, 1 belakang, 2 kiri, 3 kanan), kolom = frame; satu frame 64x64.
"""
import math, os
from PIL import Image, ImageDraw

ASET = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "src", "Aset")
FRAMES = 8
BACK_STEP = 5

LINE = (26, 30, 54, 255)
ROBE, SHADE, LIGHT = (214, 226, 240, 255), (160, 180, 212, 255), (246, 250, 255, 255)
BLUE, BLUE_D = (58, 104, 184, 255), (36, 62, 126, 255)
HAIR, HAIR_L = (30, 26, 40, 255), (66, 60, 88, 255)
GOLD, JADE = (232, 190, 76, 255), (96, 214, 172, 255)
SKIN = (248, 216, 184, 255)


def load(name):
    return Image.open(os.path.join(ASET, name + ".png")).convert("RGBA")


def blue_sword():
    """Pedang terbang biru ramping (ujung ke kanan), digambar per piksel: bilah cuma setebal 3 piksel."""
    img = Image.new("RGBA", (42, 9))
    d = ImageDraw.Draw(img)
    d.rectangle([0, 3, 8, 5], fill=LINE)                        # gagang
    d.line([(1, 4), (7, 4)], fill=BLUE_D)
    d.point([(3, 4), (5, 4)], fill=GOLD)
    d.rectangle([8, 1, 10, 7], fill=LINE)                       # pelindung tangan
    d.line([(9, 2), (9, 6)], fill=GOLD)
    d.polygon([(11, 2), (37, 2), (41, 4), (37, 6), (11, 6)], fill=LINE)
    d.line([(10, 3), (37, 3)], fill=(190, 240, 255, 255))       # bilah: terang, sedang, gelap
    d.line([(10, 4), (39, 4)], fill=(96, 186, 240, 255))
    d.line([(10, 5), (37, 5)], fill=(52, 122, 205, 255))
    return img


def poly(d, pts, fill, line=LINE):
    d.polygon(pts, fill=fill, outline=line)


def aura(d, f, dir_):
    """Jejak qi biru yang tertinggal di belakang pedang (berlawanan dengan arah hadap)."""
    dx, dy = ((0, 1), (0, -1), (-1, 0), (1, 0))[dir_]           # arah hadap
    for i in range(7):
        t = ((f + i * 8 / 7) % FRAMES) / FRAMES
        far = 4 + int(t * 14)
        side = (i % 3 - 1) * 4
        if dy:
            x, y = 32 + side + (2 if side >= 0 else -2), 47 - dy * far
        else:
            x, y = 32 - dx * (far + 6 + i), 50 + int(t * 6) + (i % 2)
        d.rectangle([x, y, x + (1 if t < .5 else 0), y], fill=(130, 220, 255, int(230 * (1 - t))))


def front_back(img, f, back):
    d = ImageDraw.Draw(img)
    w = round(math.sin(f / FRAMES * 2 * math.pi))               # kibasan jubah: -1, 0, 1
    poly(d, [(28, 27), (36, 27), (37, 33), (40 + w, 42), (24 + w, 42), (27, 33)], ROBE)
    d.line([(29, 36), (27 + w, 41)], fill=SHADE)
    d.line([(35, 36), (37 + w, 41)], fill=SHADE)
    d.line([(25 + w, 41), (39 + w, 41)], fill=BLUE)
    for s in (-1, 1):                                           # lengan lebar
        m = lambda x: 32 + s * x
        poly(d, [(m(4), 27), (m(7), 29), (m(10) + (w if s > 0 else -w), 36), (m(6), 37), (m(4), 32)], ROBE if s < 0 else SHADE)
        d.line([(m(6), 36), (m(9), 35)], fill=BLUE)
        d.point([(m(7), 37), (m(8), 37)], fill=SKIN)
    d.rectangle([28, 33, 36, 34], fill=BLUE_D)
    if back:
        d.line([(32, 35), (32, 40)], fill=SHADE)
    else:
        d.line([(29, 27), (33, 32)], fill=BLUE)
        d.line([(35, 27), (32, 30)], fill=BLUE)
        d.line([(31, 35), (30 + w, 40)], fill=BLUE)             # ujung ikat pinggang
        d.point((32, 33), fill=JADE)
    if back:
        poly(d, [(27, 15), (31, 13), (34, 13), (38, 16), (39, 24), (37, 28), (35 + w, 35), (32 + w, 37),
                 (29 + w, 34), (27, 28), (25, 23), (25, 18)], HAIR, HAIR)
        d.line([(29, 18), (28, 27)], fill=HAIR_L)
        d.line([(34, 17), (35, 29), (33 + w, 34)], fill=HAIR_L)
    else:
        poly(d, [(26, 17), (29, 14), (35, 14), (38, 17), (39, 20), (36, 20), (34, 18), (32, 20), (30, 18),
                 (28, 20), (25, 20)], HAIR, HAIR)
        poly(d, [(25, 19), (27, 19), (27, 27), (26 + w, 32), (25, 27)], HAIR, HAIR)
        poly(d, [(37, 19), (39, 19), (39, 27), (38 + w, 32), (37, 27)], HAIR, HAIR)
        d.line([(29, 16), (33, 15)], fill=HAIR_L)
    poly(d, [(30, 13), (30, 10), (31, 9), (33, 9), (34, 10), (34, 13)], HAIR, LINE)      # sanggul
    d.line([(28, 12), (36, 12)], fill=GOLD)
    d.point((37, 12), fill=JADE)
    d.line([(35, 13), (38 + w, 16), (40 + w, 19 + w)], fill=BLUE)                         # pita


def side(img, f):
    """Menghadap kiri; kanan = cerminan."""
    d = ImageDraw.Draw(img)
    w = round(math.sin(f / FRAMES * 2 * math.pi))
    poly(d, [(29, 27), (34, 27), (36, 33), (41 + w, 40), (38 + w, 42), (27, 42), (28, 33)], ROBE)
    d.line([(33, 36), (37 + w, 41)], fill=SHADE)
    d.line([(28, 41), (38 + w, 41)], fill=BLUE)
    d.rectangle([28, 33, 35, 34], fill=BLUE_D)
    d.line([(35, 34), (39 + w, 37)], fill=BLUE)
    poly(d, [(30, 28), (34, 29), (38 + w, 35), (33, 37), (30, 32)], SHADE)               # lengan di belakang punggung
    d.line([(33, 36), (37 + w, 35)], fill=BLUE)
    d.line([(29, 27), (31, 31)], fill=BLUE)
    poly(d, [(25, 19), (26, 16), (29, 14), (34, 14), (38, 17), (39, 22), (42 + w, 28), (44 + w, 33 - w), (39, 31),
             (35, 27), (33, 24), (32, 21), (30, 20), (25, 21)], HAIR, HAIR)          # poni maju sampai dahi
    d.line([(27, 17), (31, 15)], fill=HAIR_L)
    d.line([(34, 16), (38, 22), (41 + w, 29)], fill=HAIR_L)
    poly(d, [(31, 13), (31, 10), (32, 9), (34, 9), (35, 10), (35, 13)], HAIR, LINE)
    d.line([(29, 12), (37, 12)], fill=GOLD)
    d.point((28, 12), fill=JADE)
    d.line([(36, 13), (41, 14 + w), (44 + w, 17 + w)], fill=BLUE)


def frame(dir_, f, sword):
    img = Image.new("RGBA", (64, 64))
    if sword is not None:
        aura(ImageDraw.Draw(img, "RGBA"), f, dir_)
    # pedang searah hadap: depan = ujung ke bawah, belakang = ke atas, kiri / kanan = mendatar
    if sword is None:
        pass                                                # float.png: pedang lagi dipakai menyerang
    elif dir_ == 0:
        img.alpha_composite(sword.transpose(Image.ROTATE_270), (28, 22))
    elif dir_ == 1:
        img.alpha_composite(sword.transpose(Image.ROTATE_90), (28, 22))
    else:
        s = sword.transpose(Image.FLIP_LEFT_RIGHT) if dir_ == 2 else sword
        img.alpha_composite(s, (32 - s.width // 2, 42))
    d = 2 if dir_ == 3 else dir_
    char = Image.new("RGBA", (64, 64))
    char.alpha_composite(load(("FrontIdle1", "BackIdle1", "LeftIdle1")[d]))
    if d == 2:
        side(char, f)
    else:
        front_back(char, f, d == 1)
    if dir_ == 3:
        char = char.transpose(Image.FLIP_LEFT_RIGHT)
    # hadap belakang: berdiri mundur mendekati gagang, masih ada sisa bilah di antara kaki dan pelindung tangan
    img.alpha_composite(char, (0, BACK_STEP if dir_ == 1 else 0))
    return img


if __name__ == "__main__":
    sword = blue_sword()
    out = os.path.join(ASET, "SwordTaoist")
    os.makedirs(out, exist_ok=True)
    for name, blade in (("idle", sword), ("float", None)):
        sheet = Image.new("RGBA", (64 * FRAMES, 64 * 4))
        for r in range(4):
            for i in range(FRAMES):
                sheet.paste(frame(r, i, blade), (i * 64, r * 64))
        sheet.save(os.path.join(out, name + ".png"), optimize=True)
    sword.save(os.path.join(out, "pedang.png"), optimize=True)      # dipakai juga buat serangan pedang terbang
