#!/usr/bin/env python3
"""
Mummy Juggernaut: badan Juggernaut tanpa kapak, dililit perban, serangannya tinju.
Perban dilukis di koordinat LOKAL tiap bagian badan, jadi ikut gerak (bukan pola diam di kanvas).
Mati: berlutut, rontok jadi pasir, habis gak bersisa.
Detail: lilitan 3 warna, ujung perban menjuntai, daging kering yang robek, kalung & sabuk emas.
Output: src/Aset/MummyJuggernaut/*.png
Jalankan dari folder 2DGame: python3 tools/generate_mummy_juggernaut.py [walk attack death]
"""
import math
import os
import sys
import numpy as np
from PIL import Image

import generate_juggernaut as G

# ---------------- bahan baru
G.RAMPS.update({
    "wrap":  "4a3f2c 8c7a58 a89470 d2bf93 ecdcb2 f8eccb",
    "wrap2": "3c3022 7c6a4c 94825f bba67d d5c197 e4d4ac",   # perban tua / kotor
    "gap":   "1c140e 40301f 523f2a 6f583a 8a744d 9e885c",   # bayangan sela lilitan
    "flesh": "170f0c 2d1c15 46291d 643a27 804c32 985f40",
    "gold":  "2e1c05 61430c 946a12 c9981f ecc23a ffe888",
    "lapis": "08132e 0e2352 163a7e 2058ac 2f7fd0 62b4ee",
})
G.MATS = list(G.RAMPS)
G.M = M = {k: i for i, k in enumerate(G.MATS)}
G.PAL = np.array([[[int(c[i:i + 2], 16) for i in (0, 2, 4)] for c in G.RAMPS[k].split()] for k in G.MATS], dtype=np.uint8)
G.EYE = (90, 255, 190)

BAND, EDGE = 12.0, 4.0                       # lebar satu lilitan & garis selanya (satuan model)
CLOTH = ("skin", "leather", "strap", "wool", "war", "wood", "wrap")
BODY = [False]                               # True selama gambar badan / kepala
SWAY = [(0.0, 0.0)]                          # sway pose yang lagi dirender (buat ujung perban)


def bandage(mats, phase, part):
    """Ganti bahan jadi lilitan. phase = posisi melintang lilitan di koordinat lokal bagian badan."""
    cloth = np.isin(mats, [M[n] for n in CLOTH])
    q = phase
    n = np.floor(q / BAND).astype(int)
    out = mats.copy()
    out[cloth] = M["wrap"]
    out[cloth & (n % 3 == 0)] = M["wrap2"]
    out[cloth & (q % BAND < EDGE)] = M["gap"]
    out[mats == M["bronze"]] = M["gold"]
    return out


def chain(paint, extra):
    def run(*a):
        mats, tone = a[-2], a[-1]
        if paint:
            mats, tone = paint(*a[:-2], mats, tone)
        return extra(a, mats), tone
    return run


_capsule, _ellipsoid, _loft = G.capsule, G.ellipsoid, G.loft
HIDDEN = ("hair", "beard", "fur")            # rambut, janggut & mantel bulu dibuang


def capsule(a, b, ra, rb, mat, pts, amp=0.05, scale=2.2, seed=1, paint=None, caps=True):
    if mat in HIDDEN:
        return
    tilt = 0.75 if seed % 2 else -0.75       # arah miring lilitan gantian per bagian
    _capsule(a, b, ra, rb, mat, pts, amp, scale, seed,
             chain(paint, lambda x, m: bandage(m, x[0][:, 1] + tilt * x[0][:, 0], seed)), caps)


def ellipsoid(c, r, mat, pts, n=None, amp=0.05, scale=2.2, seed=1, paint=None, keep=None, R=None):
    if mat in HIDDEN:
        return
    # badan & kepala: posisi pose istirahat (nyambung antar bagian). Tangan & kaki: lokal (ikut anggota badannya).
    ox, oy = (c[0], c[1]) if BODY[0] else (0, 0)
    _ellipsoid(c, r, mat, pts, n, amp, scale, seed,
               chain(paint, lambda x, m: bandage(m, x[0][:, 1] + oy + 0.22 * (x[0][:, 0] + ox), 0)), keep, R)


def loft(sec, mat, pts, amp=0.05, scale=2.4, seed=3, paint=None):
    def body(x, mats):
        p = x[0]
        px, py, pz = p[:, 0], p[:, 1], p[:, 2]
        out = bandage(mats, py + 0.22 * px, 0)
        # lilitan silang di dada & punggung, nimpa lilitan dasar
        d = (py - 64) - 0.85 * px * np.where(pz > 0, 1, -1)
        out[(np.abs(d) < 4.6) & (py > 50)] = M["wrap"]
        out[(np.abs(np.abs(d) - 4.6) < 1.1) & (py > 50)] = M["gap"]
        # perban robek di rusuk kanan: daging kering + 3 tulang rusuk
        hole = (pz > 0) & (((px + 12) / 7.5) ** 2 + ((py - 58) / 7.0) ** 2 < 1)
        out[hole] = M["flesh"]
        out[hole & (((py + px * 0.35) % 4.6) < 1.5)] = M["wrap2"]
        return out
    _loft(sec, mat, pts, amp, scale, seed, chain(paint, body))


G.capsule, G.ellipsoid, G.loft = capsule, ellipsoid, loft


def strand(path, r0, r1, mat, pts, tone=0.0, seed=5):
    """Rambut / bulu asli dibuang; cuma juntaian perban yang digambar."""
    if mat in HIDDEN:
        return
    path = [G.v(*q) for q in path]
    n = len(path) - 1
    for i in range(n):
        _capsule(path[i], path[i + 1], r0 + (r1 - r0) * i / n, r0 + (r1 - r0) * (i + 1) / n, mat, pts, seed=seed)


G.strand = strand


def tail(pts, base, length, seed, mat="wrap"):
    """Ujung perban yang lepas: jatuh ke bawah, goyang ngikutin sway pose."""
    sx, sz = SWAY[0]
    base = G.v(*base)
    k = 1 if seed % 2 else -1
    mid = base + G.v(sx * 0.6 + 1.8 * k, -length * 0.5, sz * 0.6)
    end = base + G.v(sx * 1.5 - 1.2 * k, -length, sz * 1.7)
    strand(G.bez(base, mid, end, 6), 2.3, 1.5, mat, pts, seed=seed)


def mantle(pts):
    """Kalung lebar emas + lapis, gantiin mantel bulu."""
    for ring, (rx, rz, y, mat) in enumerate(((11.5, 11, 84.5, "gold"), (15, 14, 81.5, "lapis"), (18.5, 17, 78.5, "gold"))):
        for i in range(64):
            a, b = (2 * math.pi * k / 64 for k in (i, i + 1))
            at = lambda t: (math.sin(t) * rx, y - 4.0 * max(0, math.cos(t)) * (1 + ring * 0.5), math.cos(t) * rz + 1.5)
            _capsule(at(a), at(b), 2.1, 2.1, mat, pts, seed=80, caps=False)
    for s in (-1, 1):                                                      # pelindung bahu emas
        _ellipsoid(G.v(25.5 * s, 83, -1), (9.5, 4.6, 10.5), "gold", pts, seed=81,
                   paint=lambda lp, p, n, m, t: (np.where(np.abs(np.abs(lp[:, 0]) - 4.2) < 1.3, M["lapis"], m), t))


def skirt(pts, swing_l, swing_r):
    """Cawat kain robek-robek + lidah depan bergaris emas & lapis."""
    for k in range(12):
        an = -math.pi + (k + 0.5) * math.pi / 6
        sx, sz = math.sin(an), math.cos(an)
        push = (swing_l if sx > 0 else swing_r) * max(0, sz)
        top = G.v(sx * 15.6, 43, sz * 14)
        bot = G.v(sx * 19.5, 27 + (k * 5) % 7, sz * 17 + push * 0.8)
        side = G.nz((sz, 0, -sx))
        mat = "wrap2" if k % 2 else "wrap"
        for j in np.linspace(-3.2, 3.2, 9):
            _capsule(top + side * j * 0.8, bot + side * j + G.v(0, abs(j) * 0.9, 0), 1.4, 1.3, mat, pts, seed=30 + k, caps=False)
    low = 22
    swing = max(swing_l, swing_r) * 0.6
    for j in np.linspace(-5.5, 5.5, 13):
        mat = "gold" if abs(j) > 4 else "lapis"
        _capsule((j, 43, 16.5), (j * 1.15, low, 19.5 + swing), 1.3, 1.3, mat, pts, seed=33, caps=False)
    _capsule((-6.5, low, 20 + swing), (6.5, low, 20 + swing), 1.6, 1.6, "gold", pts, seed=34)


def buckle_paint(lp, p, nor, mats, tone):
    """Gesper jadi scarab: badan lapis, pinggiran emas, garis tengah."""
    r = np.hypot(lp[:, 0] / 1.0, lp[:, 1] / 0.85)
    mats = np.where(r < 5.2, M["lapis"], M["gold"])
    mats[(r < 5.2) & (np.abs(lp[:, 0]) < 0.9)] = M["gold"]
    return mats, tone


def torso_paint(p, an, mats, tone):
    return mats, tone                        # jahitan / sabuk kulit Juggernaut gak dipakai


def belt_paint(p, an, mats, tone):
    y = p[:, 1]
    mats = np.full(len(p), M["gold"])
    mats[(np.abs(y - 46.5) < 2.2) & ((np.abs(an) * 14) % 6 < 3)] = M["lapis"]
    return mats, tone


_torso, _head, _build = G.torso, G.head, G.build
G.mantle, G.skirt, G.buckle_paint, G.torso_paint = mantle, skirt, buckle_paint, torso_paint


def belt_loft(sec, mat, pts, amp=0.05, scale=2.4, seed=3, paint=None):
    if paint is G.belt_paint:                # sabuk: emas polos, bukan perban
        return _loft(sec, mat, pts, amp, scale, seed, belt_paint)
    return loft(sec, mat, pts, amp, scale, seed, paint)


G.loft = belt_loft


def torso(pts):
    BODY[0] = True
    _torso(pts)
    BODY[0] = False
    tail(pts, (16, 50, 9), 20, 91)
    tail(pts, (-9, 47, -15), 24, 92, "wrap2")


def head(out, sway, roar):
    BODY[0] = True
    _head(out, sway, roar)
    BODY[0] = False
    tail(out, (-8, 99, -7), 24, 93)
    tail(out, (5, 93, -8), 17, 94, "wrap2")


def arm(pts, side, target):
    """Lengan dari dua tabung polos (tanpa bola otot) biar lilitannya rapi melingkari lengan."""
    sh = G.v(24.5 * side, 76, -0.5)
    el, hand = G.ik(sh, target, 23, 21, (0.8 * side, -0.15, -0.65))
    fo = G.nz(hand - el)
    capsule(G.v(16 * side, 77, -1), sh, 9, 10, "skin", pts, seed=11)
    capsule(sh, el, 10.5, 7.8, "skin", pts, seed=13)
    capsule(el, hand, 8.4, 6.2, "skin", pts, seed=15)
    _capsule(hand - fo * 7, hand - fo * 2, 7.6, 7.2, "gold", pts, seed=17, caps=False)      # gelang emas
    ellipsoid(hand + fo * 2.5, (6.2, 6.4, 6.2), "skin", pts, seed=18)                        # kepalan
    tail(pts, el + G.v(4 * side, 0, -4), 19, 95 if side > 0 else 96)
    tail(pts, el + fo * 9 + G.v(3 * side, -3, 0), 11, 97, "wrap2")
    return hand + fo * 2.5


def leg(pts, side, hip, foot):
    root = G.v(10 * side, hip, 0)
    knee, ankle = G.ik(root, G.v(*foot) + G.v(0, 7, 0), 19, 19.5, (0.25 * side, 0, 1))
    capsule(root, knee, 10.4, 7.8, "wool", pts, seed=21)
    capsule(knee, ankle, 7.8, 6.2, "wool", pts, seed=22)
    ellipsoid(ankle + G.v(0, -2.6, 3.4), (7.2, 5.2, 9.8), "strap", pts, seed=24)
    _capsule(ankle + G.v(0, 2, 0), ankle + G.v(0, 5, 0), 7.4, 7.4, "gold", pts, seed=25, caps=False)
    tail(pts, G.v(foot[0] + 7 * side, foot[1] + 19, foot[2]), 13, 98 if side > 0 else 99)


def build(p, armed, d):
    SWAY[0] = p["sway"]
    return _build(p, armed, d)


G.torso, G.head, G.arm, G.leg, G.build = torso, head, arm, leg, build


def frame_from(axis):
    """Acuan sudut lilitan dibikin stabil: lengan yang nonjok ke depan gak bikin perbannya loncat."""
    a = G.nz(axis)
    h = G.v(1, 0, 0) if abs(a[0]) < 0.95 else G.v(0, 0, 1)
    s = G.nz(np.cross(h, a))
    return s, a, G.nz(np.cross(s, a))


G.frame_from = frame_from
_poses = G.poses


def poses(anim):
    bare = dict(axe=None)
    out = []
    if anim == "walk":
        for i in range(6):
            th = (i + 0.5) / 6 * 2 * math.pi
            s, c = math.sin(th), math.cos(th)
            out.append(G.pose(hip=-2.6 * abs(s) + 0.6, lean=0.13, twist=0.13 * s,
                              foot_r=(-11, max(0, c) * 8, 14 * s), foot_l=(11, max(0, -c) * 8, -14 * s),
                              hand_l=(31, 41 + 3 * abs(s), 4 + 15 * s), hand_r=(-31, 41 + 3 * abs(s), 4 - 15 * s),
                              sway=(3.5 * c, -5 - 2 * abs(s)), skirt=(max(0, -s) * 4, max(0, s) * 4), **bare))
    elif anim == "attack":            # tinju kanan (frame 0-3), tinju kiri (4-7); kena di frame 2 & 6
        keys = [(-0.45, 0.0, 0, (-30, 66, -12), 2), (-0.15, 0.1, -3, (-24, 68, 10), -2),
                (0.45, 0.3, -7, (-9, 66, 42), -5), (0.25, 0.18, -4, (-18, 60, 28), -2)]
        for side in (1, -1):
            for tw, ln, hp, hand, drag in keys:
                punch, guard = (hand[0] * side, hand[1], hand[2]), (30 * side, 58, 16)
                out.append(G.pose(twist=tw * side, lean=ln, hip=hp, foot_l=(15, 0, 8 * side), foot_r=(-15, 0, -8 * side),
                                  hand_r=punch if side > 0 else guard, hand_l=guard if side > 0 else punch,
                                  sway=(-drag * 0.3 * side, drag), **bare))
    else:                             # mati: cuma 3 pose sampai berlutut, sisanya hancur jadi pasir (sand_sheet)
        out = [dict(p, axe=None, ground_axe=False, trail=None) for p in _poses("death")[:3]]
    return out


G.poses = poses


def slit(img):
    """Celah gelap di sekitar mata biar nyalanya kelihatan."""
    a = np.array(img)
    eye = (a[:, :, :3] == G.EYE).all(axis=2)
    near = np.zeros(eye.shape, bool)
    for dy in range(-2, 3):
        for dx in range(-5, 6):
            near |= np.roll(eye, (dy, dx), (0, 1))
    a[:, :, :3][near & ~eye & (a[:, :, 3] > 0)] = (40, 30, 24)
    return Image.fromarray(a)


# ---------------- mati: hancur jadi pasir
SAND = np.array([(78, 54, 28), (132, 96, 50), (172, 134, 76), (204, 168, 104), (232, 202, 140)], np.uint8)
GROUND, CX = 80, 48                                                        # di kanvas 96x96 (1 piksel = 2x2)
CRUMBLE = (0.14, 0.30, 0.48, 0.68, 0.90, 1.14, 1.60)                       # frame 3-9


def crumble(sprite, progress):
    """Badan rontok dari atas ke bawah jadi butiran pasir yang jatuh lalu hilang."""
    src = np.array(sprite.resize((96, 96), Image.NEAREST))
    ys, xs = np.nonzero(src[:, :, 3] > 200)
    rng = np.random.RandomState(12)
    release = (ys - ys.min()) / max(1, ys.max() - ys.min()) * 0.78 + rng.rand(len(ys)) * 0.2
    drift = rng.rand(len(ys)) - 0.5
    keep = rng.rand(len(ys))
    age = progress - release
    lum = src[ys, xs, :3] @ np.array([0.3, 0.59, 0.11])
    tone = np.digitize(lum, (45, 95, 150, 195))

    out = np.zeros_like(src)
    body = age <= 0
    out[ys[body], xs[body]] = src[ys[body], xs[body]]
    turning = body & (age > -0.22)                                         # sebelum rontok, berubah jadi pasir dulu
    out[ys[turning], xs[turning], :3] = SAND[tone[turning]]

    gy = np.round(ys + 7 * age + 75 * age ** 2).astype(int)
    gx = np.round(xs + drift * age * 22 + (xs - CX) * age * 0.5).astype(int)
    fall = (age > 0) & (keep < 0.4) & (gx >= 0) & (gx < 96)
    for i in np.flatnonzero(fall):
        if 0 <= gy[i] < GROUND + 2:                                          # sampai tanah: hilang
            out[gy[i], gx[i]] = (*SAND[max(1, tone[i])], 255)

    return Image.fromarray(out, "RGBA").resize((G.W, G.H), Image.NEAREST)


def sand_sheet():
    base = slit(G.sheet("death", True))
    out = Image.new("RGBA", (G.W * 10, G.H * 4))
    for d in range(4):
        cells = [base.crop((i * G.W, d * G.H, (i + 1) * G.W, (d + 1) * G.H)) for i in range(3)]
        cells += [crumble(cells[2], p) for p in CRUMBLE]
        for i, cell in enumerate(cells):
            out.paste(cell, (i * G.W, d * G.H))
    return out


if __name__ == "__main__":
    dest = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "src", "Aset", "MummyJuggernaut")
    os.makedirs(dest, exist_ok=True)
    for anim in sys.argv[1:] or ("walk", "attack", "death"):
        img = sand_sheet() if anim == "death" else slit(G.sheet(anim, True))
        img.save(os.path.join(dest, anim + ".png"), optimize=True)
        print(anim, "ok", flush=True)
