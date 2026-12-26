#!/usr/bin/env python3
"""
Sprite Elf healer (Lyra). Butuh pillow.
    python3 tools/generate_elf.py
      -> src/Aset/Elf/elf.png                      baris = arah (0 depan, 1 belakang, 2 kiri, 3 kanan),
                                                   kolom = 0-1 diam, 2-7 jalan, 8-11 merapal
      -> src/Aset/HeroPreview/elf_light.gif, elf_bloom.gif   animasi skill di halaman PAHLAWAN
Badan = sprite player; rambut, telinga, gaun, dan tongkat digambar di sini.
"""
import math, os
from PIL import Image, ImageDraw, ImageFont

ASET = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "src", "Aset")

LINE = (28, 40, 32, 255)
DRESS, DRESS_D, DRESS_L = (74, 160, 96, 255), (46, 112, 70, 255), (128, 204, 130, 255)
CREAM, CREAM_D = (240, 236, 210, 255), (200, 194, 160, 255)
HAIR, HAIR_D, HAIR_L = (240, 208, 104, 255), (190, 146, 62, 255), (255, 238, 164, 255)
SKIN, SKIN_D = (249, 215, 184, 255), (218, 156, 122, 255)
GOLD, ORB, ORB_L = (232, 190, 76, 255), (80, 226, 150, 255), (206, 255, 224, 255)
WOOD, WOOD_D = (150, 104, 62, 255), (92, 60, 36, 255)

IDLE = (("FrontIdle1", "FrontIdle2"), ("BackIdle1", "BackIdle2"), ("LeftIdle1", "LeftIdle2"))
WALK = ("FrontWalk", "BackWalk", "LeftWalk")


def load(name):
    return Image.open(os.path.join(ASET, name + ".png")).convert("RGBA")


def head_offset(body):
    """Geseran kepala dibanding frame diam (25..39, 15), supaya rambut ikut naik-turun waktu jalan."""
    top = body.getbbox()[1]
    head = body.crop((0, top, 64, top + 7)).getbbox()
    return (head[0] + head[2]) // 2 - 32, top - 15


def poly(d, pts, fill, line=LINE):
    d.polygon(pts, fill=fill, outline=line)


def staff(img, x, top, glow):
    """Tongkat kayu dengan bola hijau; glow 0..3 = lagi merapal."""
    d = ImageDraw.Draw(img)
    d.line([(x, top + 3), (x, 43)], fill=WOOD, width=1)
    d.line([(x + 1, top + 4), (x + 1, 43)], fill=WOOD_D, width=1)
    for s in (-1, 1):
        d.line([(x, top + 4), (x + 3 * s, top + 1), (x + 3 * s, top - 2)], fill=WOOD)
    if glow:
        r = 3 + glow
        halo = Image.new("RGBA", img.size)                       # dicampur, bukan menimpa rambut
        ImageDraw.Draw(halo).ellipse([x - r, top - r, x + r, top + r], fill=ORB[:3] + (70,))
        img.alpha_composite(halo)
        for i in range(glow * 2):
            a = i * math.pi / glow + glow * .5
            d.point((x + int(math.cos(a) * (r + 2)), top + int(math.sin(a) * (r + 2))), fill=ORB_L)
    d.ellipse([x - 2, top - 3, x + 2, top + 1], fill=ORB, outline=LINE)
    d.point((x - 1, top - 2), fill=ORB_L)


def front_back(d, ox, oy, sway, back, raise_):
    X = lambda x: x + ox
    Y = lambda y: y + oy
    # gaun panjang + lengan
    poly(d, [(X(28), Y(27)), (X(36), Y(27)), (37 + ox, 33 + oy), (40 + sway, 41), (24 + sway, 41), (27 + ox, 33 + oy)], DRESS)
    d.line([(29, 36), (27 + sway, 40)], fill=DRESS_D)
    d.line([(35, 36), (37 + sway, 40)], fill=DRESS_D)
    d.line([(25 + sway, 40), (39 + sway, 40)], fill=CREAM)
    for s in (-1, 1):
        m = lambda x: 32 + ox + s * x
        up = raise_ if s < 0 else 0
        poly(d, [(m(4), Y(27)), (m(7), Y(29)), (m(9), Y(35) - up), (m(6), Y(36) - up), (m(4), Y(31))], CREAM if s < 0 else CREAM_D)
        d.point([(m(7), Y(36) - up), (m(8), Y(36) - up)], fill=SKIN)
    d.line([(X(28), Y(33)), (X(36), Y(33))], fill=GOLD)
    if not back:
        d.polygon([(X(30), Y(27)), (X(34), Y(27)), (X(32), Y(31))], fill=CREAM)
        d.line([(X(32), Y(34)), (32 + sway, 39)], fill=DRESS_L)
        d.point((X(32), Y(30)), fill=ORB)


def ears(d, ox, oy, sides):
    for s in sides:
        m = lambda x: 32 + ox + s * x - (1 if s > 0 else 0)
        poly(d, [(m(6), 20 + oy), (m(12), 16 + oy), (m(9), 21 + oy), (m(6), 23 + oy)], SKIN, SKIN_D)


def circlet(d, ox, oy, gem=True):
    d.line([(27 + ox, 17 + oy), (37 + ox, 17 + oy)], fill=GOLD)
    for x in (27, 36):
        d.point([(x + ox, 16 + oy), (x + ox + 1, 16 + oy)], fill=DRESS_L)
    if gem:
        d.point((32 + ox, 17 + oy), fill=ORB_L)
        d.point((32 + ox, 18 + oy), fill=ORB)


def front(img, ox, oy, sway, raise_, glow):
    d = ImageDraw.Draw(img, "RGBA")
    front_back(d, ox, oy, sway, False, raise_)
    X = lambda x: x + ox
    Y = lambda y: y + oy
    # rambut: poni + dua juntai panjang di samping muka
    poly(d, [(X(25), Y(20)), (X(26), Y(15)), (X(29), Y(13)), (X(35), Y(13)), (X(38), Y(15)), (X(39), Y(20)), (X(36), Y(19)),
             (X(33), Y(16)), (X(30), Y(19)), (X(27), Y(19))], HAIR, HAIR_D)
    poly(d, [(X(24), Y(18)), (X(27), Y(19)), (X(27), Y(28)), (26 + sway, 35), (23 + sway, 33), (X(24), Y(26))], HAIR, HAIR_D)
    poly(d, [(X(37), Y(19)), (X(40), Y(18)), (X(40), Y(26)), (41 + sway, 33), (38 + sway, 35), (X(37), Y(28))], HAIR, HAIR_D)
    d.line([(X(28), Y(15)), (X(32), Y(14))], fill=HAIR_L)
    ears(d, ox, oy, (-1, 1))
    circlet(d, ox, oy)
    staff(img, 22 + ox, 17 + oy - raise_, glow)


def back(img, ox, oy, sway, raise_, glow):
    d = ImageDraw.Draw(img, "RGBA")
    staff(img, 42 + ox, 17 + oy - raise_, glow)
    front_back(d, ox, oy, sway, True, raise_)
    X = lambda x: x + ox
    Y = lambda y: y + oy
    ears(d, ox, oy, (-1, 1))
    poly(d, [(X(25), Y(18)), (X(27), Y(14)), (X(30), Y(13)), (X(34), Y(13)), (X(37), Y(14)), (X(39), Y(18)), (X(39), Y(27)),
             (38 + sway, 36), (32 + sway, 39), (26 + sway, 36), (X(25), Y(27))], HAIR, HAIR_D)
    d.line([(X(29), Y(16)), (28 + sway, 34)], fill=HAIR_L)
    d.line([(X(34), Y(19)), (34 + sway, 36)], fill=HAIR_D)
    circlet(d, ox, oy, False)


def side(img, ox, oy, sway, raise_, glow):
    """Menghadap kiri; kanan = cerminan."""
    d = ImageDraw.Draw(img, "RGBA")
    X = lambda x: x + ox
    Y = lambda y: y + oy
    poly(d, [(X(29), Y(27)), (X(34), Y(27)), (X(36), Y(33)), (40 + sway, 41), (27 - sway, 41), (X(28), Y(33))], DRESS)
    d.line([(X(33), Y(36)), (36 + sway, 40)], fill=DRESS_D)
    d.line([(28 - sway, 40), (39 + sway, 40)], fill=CREAM)
    d.line([(X(28), Y(33)), (X(35), Y(33))], fill=GOLD)
    # rambut panjang tergerai ke belakang, poni maju sampai dahi
    poly(d, [(X(25), Y(19)), (X(26), Y(15)), (X(29), Y(13)), (X(35), Y(13)), (X(39), Y(17)), (X(40), Y(23)), (43 + sway, 33),
             (39 + sway, 37), (X(35), Y(29)), (X(33), Y(21)), (X(30), Y(19)), (X(26), Y(21))], HAIR, HAIR_D)
    d.line([(X(28), Y(15)), (X(33), Y(14))], fill=HAIR_L)
    d.line([(X(35), Y(17)), (40 + sway, 33)], fill=HAIR_L)
    # telinga panjang ke belakang atas
    poly(d, [(X(31), Y(20)), (X(40), Y(16)), (X(35), Y(22)), (X(32), Y(23))], SKIN, SKIN_D)
    d.line([(X(26), Y(17)), (X(34), Y(17))], fill=GOLD)
    d.point((X(27), Y(16)), fill=ORB)
    # lengan depan + tongkat
    poly(d, [(X(30), Y(28)), (X(33), Y(28)), (X(29), Y(34) - raise_), (X(26), Y(35) - raise_), (X(29), Y(31))], CREAM)
    staff(img, 24 + ox, 17 + oy - raise_, glow)
    d.point([(25 + ox, Y(34) - raise_), (26 + ox, Y(34) - raise_)], fill=SKIN)


def frame(dir_, col):
    d = 2 if dir_ == 3 else dir_
    raise_, glow, sway = 0, 0, 0
    if 2 <= col < 8:
        body = load(WALK[d] + str(col - 1))
        sway = (0, 1, 1, 0, -1, -1)[col - 2]
    else:
        body = load(IDLE[d][col % 2 if col < 2 else 0])
        if col >= 8:
            raise_, glow = (2, 4, 5, 3)[col - 8], (1, 2, 3, 2)[col - 8]
    ox, oy = head_offset(body)
    img = body.copy()
    (front, back, side)[d](img, ox, oy, sway, raise_, glow)
    return img.transpose(Image.FLIP_LEFT_RIGHT) if dir_ == 3 else img


# ── GIF pratinjau skill ──
def preview(sheet, name, bloom):
    frames = []
    for t in range(36):
        im = Image.new("RGB", (264, 198), (38, 58, 40))
        d = ImageDraw.Draw(im, "RGBA")
        for gy in range(0, 198, 32):
            for gx in range(0, 264, 32):
                if (gx + gy) // 32 % 2: d.rectangle([gx, gy, gx + 31, gy + 31], fill=(42, 64, 43, 255))
        casting = 6 <= t < 22
        col = 8 + (t - 6) // 4 if casting else (t // 9) % 2
        elf = sheet.crop((col * 64, 3 * 64, col * 64 + 64, 4 * 64)).resize((128, 128), Image.NEAREST)
        ally = load("LeftIdle1").resize((128, 128), Image.NEAREST)
        if bloom and t >= 12:
            r = min(100, (t - 11) * 14)
            d.ellipse([132 - r, 140 - r // 2, 132 + r, 140 + r // 2], fill=(90, 230, 140, 50), outline=(180, 255, 200, 170))
            for i in range(10):
                a = i * math.pi / 5 + t * .05
                x, y = 132 + math.cos(a) * r * .75, 140 + math.sin(a) * r * .37
                d.ellipse([x - 3, y - 2, x + 3, y + 2], fill=(255, 190, 220, 230))
        im.paste(elf, (20, 40), elf)
        im.paste(ally, (128, 40), ally)
        d = ImageDraw.Draw(im, "RGBA")
        hp = .35 + min(.65, max(0, t - 14) * (.02 if bloom else .06))
        if bloom: hp = min(.9, hp)
        for x0, p in ((162, hp),) + (((54, hp),) if bloom else ()):
            d.rectangle([x0, 58, x0 + 60, 63], fill=(30, 20, 20, 255))
            d.rectangle([x0, 58, x0 + int(60 * p), 63], fill=(210, 60, 55, 255))
        if t >= 12:
            for ax in ((192, 84) if bloom else (192,)):
                for i in range(7):
                    k = (t * 3 + i * 13) % 56
                    x, y = ax - 24 + (i * 17) % 48, 150 - k * 1.6
                    d.line([(x - 3, y), (x + 3, y)], fill=(160, 255, 180, 255 - k * 4), width=2)
                    d.line([(x, y - 3), (x, y + 3)], fill=(160, 255, 180, 255 - k * 4), width=2)
        frames.append(im)
    frames[0].save(os.path.join(ASET, "HeroPreview", name + ".gif"), save_all=True,
                   append_images=frames[1:], duration=80, loop=0)


if __name__ == "__main__":
    sheet = Image.new("RGBA", (64 * 12, 64 * 4))
    for r in range(4):
        for c in range(12):
            sheet.paste(frame(r, c), (c * 64, r * 64))
    os.makedirs(os.path.join(ASET, "Elf"), exist_ok=True)
    sheet.save(os.path.join(ASET, "Elf", "elf.png"), optimize=True)
    preview(sheet, "elf_light", False)
    preview(sheet, "elf_bloom", True)
