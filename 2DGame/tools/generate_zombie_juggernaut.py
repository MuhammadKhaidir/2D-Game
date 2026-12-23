#!/usr/bin/env python3
"""
Generator sprite Zombie Juggernaut: Juggernaut yang sudah mati dan bangkit lagi. Butuh numpy + pillow.
    python3 tools/generate_zombie_juggernaut.py            -> tulis src/Aset/ZombieJuggernaut/*.png
    python3 tools/generate_zombie_juggernaut.py walk       -> satu animasi aja
Badan, kapak, 4 arah, dan alur render dipakai langsung dari generate_juggernaut.py (import). Bedanya cuma:
kulit abu-hijau busuk, rambut kusam, bulu berlumut, kapak berkarat, tato jadi urat ungu, rusuk terbuka + luka,
mata hijau menyala, dan jalannya membungkuk. Sheet sama formatnya: baris = arah (depan, belakang, kiri, kanan), kolom = frame.
"""
import os, sys
import numpy as np
from PIL import Image, ImageDraw

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import generate_juggernaut as G

ZOMBIE_RAMPS = {
    "skin":   "1c2a22 3a4b3a 5d7258 7f9477 a3b596 c5d3b6",
    "hair":   "14120f 26231e 3a362e 4f4a40 666054 7d7668",
    "beard":  "12110e 211f1a 322f27 47433a 5c574b 736d5f",
    "leather":"0e0d0a 1c1a14 2d2a20 403b2c 584f3b 71654b",
    "strap":  "0a0a09 151513 20201c 2d2c26 3b3a32 4b4940",
    "fur":    "10140f 1c241a 2b3a28 3d5238 52704a 6c8c60",
    "steel":  "1a110c 3a2216 5e3a1f 85552b a8743c c79a5a",       # karat
    "bronze": "1b1a12 3a3820 5c5a30 7e7a42 a09a58 c0ba78",       # berlumut
    "woad":   "170f1f 2a1a38 3f2654 573672 76508f 9a72b0",       # urat ungu
    "war":    "1a0505 330a0a 551010 7a1a14 9a2a1e b83c2a",       # darah kering
    "bone":   "2b261c 5a5140 8b7f62 b5a888 d6caa9 efe6c8",
    "wound":  "1a0404 330808 561010 7d1a1a 9e2a22 c04030",
}
G.RAMPS.update(ZOMBIE_RAMPS)
G.MATS = list(G.RAMPS)
G.M = {k: i for i, k in enumerate(G.MATS)}
G.PAL = np.array([[[int(c[i:i + 2], 16) for i in (0, 2, 4)] for c in G.RAMPS[k].split()] for k in G.MATS], dtype=np.uint8)
G.EYE = (0xB8, 0xFF, 0x4A)                                        # mata hijau menyala

_torso_paint = G.torso_paint


def torso_paint(p, an, mats, tone):
    mats, tone = _torso_paint(p, an, mats, tone)
    x, y, z = p[:, 0], p[:, 1], p[:, 2]
    front = z > 0
    # rusuk terbuka di perut kanan karakter (kiri layar): luka gelap + tulang melintang
    hole = front & (x > 2) & (x < 13) & (y > 49) & (y < 66)
    mats = G.set_mat(mats, hole, "wound")
    tone = np.where(hole, -0.1, tone)
    ribs = hole & (((y - 50) % 3.6) < 1.5)
    mats = G.set_mat(mats, ribs, "bone")
    tone = np.where(ribs, 0.1, tone)
    # sobekan besar di punggung
    gash = (~front) & (x < -2) & (x > -12) & (y > 54) & (y < 70)
    mats = G.set_mat(mats, gash, "wound")
    # jahitan kasar melintang di dada
    stitch = front & (np.abs(y - 60 - 0.25 * x) < 0.6) & (x < -2) & (x > -12) & ((np.round(x) % 2) == 0)
    mats = G.set_mat(mats, stitch, "bone")
    return mats, tone


G.torso_paint = torso_paint
G.swoosh = lambda *a, **k: None                                   # tanpa jejak tebasan biru

_poses = G.poses


def poses(anim):
    out = _poses(anim)
    if anim == "walk":                                            # membungkuk, seret langkah
        for p in out:
            p["lean"] += 0.12
            p["sway"] = (p["sway"][0], p["sway"][1] - 1.5)
    return out


G.poses = poses

# ---------------------------------------------------------------- mati: meledak (badan jadi daging, anggota badan mental)
BOOM_FRAMES = 10
HANG = 32, 39, 5                        # tangan menggantung diam (nggak diangkat)


def _part(fn, *args):
    c = G.Cloud()
    fn(c, *args)
    return c


def _centre(c):
    return np.concatenate(c.P).mean(axis=0)


def _fly(scene, part, u, to, arc, spin, axis):
    """Lempar satu bagian: parabola dari posisi asal ke titik jatuh `to`, sambil berputar."""
    c = _centre(part)
    pos = c + (np.array(to, float) - c) * u
    pos[1] += arc * 4 * u * (1 - u)
    R = G.rot(axis, spin * u)
    scene.merge(part, R=R, t=pos - R @ c)
    return R, pos - R @ c


def boom(i):
    """Frame ke-i: 0 diam, 1 badan menggembung, 2.. meledak, 2 frame terakhir sudah berserakan."""
    scene = G.Cloud()
    u = min(max(i - 1, 0) / 6.0, 1.0)
    u = 1 - (1 - u) ** 1.6              # cepat di awal, melambat pas jatuh
    swell = 1.14 if i == 1 else 1.0
    G.axe(scene, (-34, 3, 4), (0.15, 0.02, 1.0), (1, 0.05, 0))

    body = G.Cloud()
    if i <= 1:
        G.torso(body)
        G.mantle(body)
        sk = G.Cloud()
        G.skirt(sk, 0.0, 0.0)
        scene.merge(sk)
        scene.merge(body, R=np.diag([swell, 1.0, swell]))

    parts = [  # (bagian, titik putus, jatuh di, tinggi lemparan, putaran, sumbu)
        (_part(G.arm, -1, (-HANG[0], HANG[1], HANG[2])), (-22, 76, 0), (-92, 8, 14), 55, 4.4, "z"),
        (_part(G.arm, 1, HANG), (22, 76, 0), (90, 8, -8), 62, -4.4, "z"),
        (_part(G.leg, -1, 41, (-12, 0, -4)), (-10, 40, 0), (-52, 9, 46), 34, 1.57, "x"),
        (_part(G.leg, 1, 41, (12, 0, 5)), (10, 40, 0), (56, 9, 36), 40, -1.57, "z"),
        (_part(G.head, (0.0, 0.0), False), (0, 83, 1), (22, 12, 58), 80, 7.0, "x"),
    ]
    eyes = []
    for n, (part, cut, to, arc, spin, axis) in enumerate(parts):
        if i >= 2 and n < 2:                # dua bagian pertama = tangan: hancur bareng badan, nggak mental
            continue
        if i >= 2:
            G.ellipsoid(G.v(*cut), (6, 5, 6), "war", part, seed=60 + n)      # bekas putus
        if i <= 1:
            scene.merge(part)
        else:
            _fly(scene, part, u, to, arc, spin, axis)
    if i <= 1:
        eyes = [G.v(3.9 * e, 95.6, 11.2) + G.v(*G.HEAD_OFF) for e in (-1, 1)]
    else:
        rng = np.random.RandomState(7)
        for k in range(26):             # gumpalan daging dari badan
            start = np.array((rng.uniform(-14, 14), rng.uniform(46, 78), rng.uniform(-10, 10)))
            an, dist = rng.uniform(0, 2 * np.pi), rng.uniform(8, 66)
            r = rng.uniform(3.5, 8.5) if k > 3 else 11.0
            end = np.array((np.sin(an) * dist, r * 0.6, np.cos(an) * dist * 0.8))
            pos = start + (end - start) * u
            pos[1] += rng.uniform(15, 70) * 4 * u * (1 - u)
            mat = ("war", "wound", "war", "wound", "skin", "leather")[k % 6]
            G.ellipsoid(pos, (r, r * (1 - 0.35 * u), r * 0.9), mat, scene, amp=0.3, scale=3.0, seed=70 + k)
            if k % 5 == 0:              # pecahan tulang
                G.capsule(pos + (-4, 2, 0), pos + (5, 4, 2), 1.6, 1.2, "bone", scene, seed=100 + k)
    return scene, eyes


# ---------------- darah: stempel pixel art di kanvas 96x96 (diperbesar 2x, sama dengan sprite)
INK = {"o": (52, 6, 12), "m": (122, 16, 24), "l": (172, 30, 32), "h": (226, 88, 70)}


def _art(text):
    rows = text.split()
    img = Image.new("RGBA", (max(map(len, rows)), len(rows)))
    for y, row in enumerate(rows):
        for x, c in enumerate(row):
            if c in INK:
                img.putpixel((x, y), (*INK[c], 255))
    return img


BURST = _art("""
.........ooo.........
..oo.....olo.....oo..
..omo....omo....omo..
...omo...omo...omo...
....ommoomlmoommo....
.....ommmlllmmmo.....
oooooommllhllmmoooooo
ommmmmmlhhhhhlmmmmmmo
oooooommllhllmmoooooo
.....ommmlllmmmo.....
....ommooomooommo....
...omo....o....omo...
..oo.............oo..
""")
SPURT = _art("""
.........ooo.
.......oomhlo
.....oommmllo
....ommmmmmo.
...ommoooo...
..ommo.......
.ommo........
.omo.........
omo..........
oo...........
""")
CROWN = _art("""
......o......
.o...olo...o.
olo..omo..olo
.omo.omo.omo.
..omoomoomo..
.oommmlmmmoo.
ommmmlllmmmmo
.ooooooooooo.
""")
SPLAT_A = _art("""
....oooo.......
..oommllmoo..o.
oommmlhlmmmoomo
ommmmmmmmmmo.o.
.oooommmmooo...
.....oooo......
""")
SPLAT_B = _art("""
..oooo....
.omllmo...
ommmmmmooo
ommmmmmmmo
.ooooooo..
""")


def _puddle(rx, ry):
    """Genangan datar: gabungan beberapa oval, garis tepi 1 px, pinggir atas lebih terang."""
    m = Image.new("L", (96, 96))
    dr = ImageDraw.Draw(m)
    for dx, dy, w, h in ((0, 0, 1.0, 1.0), (-0.7, 0.25, 0.5, 0.7), (0.75, -0.2, 0.45, 0.65), (0.25, 0.55, 0.4, 0.6)):
        x, y = 48 + dx * rx, 78 + dy * ry
        dr.ellipse((x - w * rx, y - h * ry, x + w * rx, y + h * ry), fill=255)
    a = np.array(m) > 0
    inner = a & np.roll(a, 1, 0) & np.roll(a, -1, 0) & np.roll(a, 1, 1) & np.roll(a, -1, 1)
    out = np.zeros((96, 96, 4), np.uint8)
    out[a] = (*INK["o"], 255)
    out[inner] = (*INK["m"], 255)
    out[inner & ~np.roll(inner, 2, 0)] = (*INK["l"], 255)
    return Image.fromarray(out)


def blood(i, d):
    """(tanah, belakang badan, depan badan) untuk frame ke-i."""
    ground, back, front = (Image.new("RGBA", (96, 96)) for _ in range(3))

    def put(layer, art, x, y, flip_x=False, flip_y=False):
        if flip_x:
            art = art.transpose(Image.FLIP_LEFT_RIGHT)
        if flip_y:
            art = art.transpose(Image.FLIP_TOP_BOTTOM)
        layer.alpha_composite(art, (x - art.width // 2, y - art.height // 2))

    spots = ((24, 68, SPLAT_A, False), (71, 66, SPLAT_A, True), (30, 91, SPLAT_B, True), (67, 91, SPLAT_B, False))
    if i >= 4:
        ground.alpha_composite(_puddle(*{4: (9, 4), 5: (15, 6)}.get(i, (22, 8))))
    if i == 2:                                   # muncratan pertama
        put(front, BURST, 48, 60)
    elif i == 3:                                 # semburan naik
        for x, y, flip in ((27, 46, True), (69, 46, False), (31, 62, True), (65, 62, False)):
            put(front if y > 50 else back, SPURT, x, y, flip_x=flip)
    elif i == 4:                                 # semburan jatuh
        for x, y, flip in ((19, 60, True), (77, 60, False)):
            put(front, SPURT, x, y, flip_x=flip, flip_y=True)
    elif i == 5:                                 # nyiprat ke tanah
        for x, y, _, _flip in spots:
            put(front, CROWN, x, y - 3)
    if i >= 6:
        for x, y, art, flip in spots:
            put(ground, art, x, y, flip_x=flip)

    return tuple(x.resize((G.W, G.H), Image.NEAREST) for x in (ground, back, front))


def boom_sheet():
    out = Image.new("RGBA", (G.W * BOOM_FRAMES, G.H * 4))
    for d in range(4):
        for i in range(BOOM_FRAMES):
            cloud, eyes = boom(i)
            ground, back, front = blood(i, d)
            frame = Image.new("RGBA", (G.W, G.H))
            for layer in (ground, back, G.render(cloud, G.YAWS[d], eyes), front):
                frame.alpha_composite(layer.convert("RGBA"))
            out.paste(frame, (i * G.W, d * G.H))
    return out


ANIMS = ("walk", "attack", "death")

if __name__ == "__main__":
    dest = os.path.join(HERE, "..", "src", "Aset", "ZombieJuggernaut")
    os.makedirs(dest, exist_ok=True)
    for anim in sys.argv[1:] or ANIMS:
        (boom_sheet() if anim == "death" else G.sheet(anim, True)).save(os.path.join(dest, anim + ".png"), optimize=True)
        print(anim, "ok", flush=True)
