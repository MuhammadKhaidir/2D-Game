#!/usr/bin/env python3
"""
Mummy Juggernaut: badan Juggernaut tanpa kapak, seluruhnya dililit perban, serangannya tinju.
Output: src/Aset/MummyJuggernaut/*.png
Jalankan dari folder 2DGame: python3 tools/generate_mummy_juggernaut.py [walk attack death]
"""
import math
import os
import sys
import numpy as np
from PIL import Image

import generate_juggernaut as G

WRAP = np.array([(96, 82, 58), (142, 126, 92), (180, 164, 124), (210, 196, 156), (232, 222, 188)], np.uint8)
GAP = (104, 88, 62)
G.EYE = (90, 255, 190)


def no_hair(fn, mat_at):
    """Rambut, janggut & mantel bulu dibuang biar siluetnya mummy."""
    def f(*a, **kw):
        if (a[mat_at] if len(a) > mat_at else kw.get("mat")) not in ("hair", "beard", "fur"):
            fn(*a, **kw)
    return f


G.ellipsoid, G.capsule = no_hair(G.ellipsoid, 2), no_hair(G.capsule, 4)
G.loft, G.strand = no_hair(G.loft, 1), no_hair(G.strand, 3)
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
                              **bare))
    elif anim == "attack":            # tinju kanan (frame 0-3), tinju kiri (4-7); kena di frame 2 & 6
        keys = [(-0.45, 0.0, 0, (-30, 66, -12)), (-0.15, 0.1, -3, (-24, 68, 10)),
                (0.45, 0.3, -7, (-9, 66, 42)), (0.25, 0.18, -4, (-18, 60, 28))]
        for side in (1, -1):
            for tw, ln, hp, hand in keys:
                punch, guard = (hand[0] * side, hand[1], hand[2]), (30 * side, 58, 16)
                out.append(G.pose(twist=tw * side, lean=ln, hip=hp, foot_l=(15, 0, 8 * side), foot_r=(-15, 0, -8 * side),
                                  hand_r=punch if side > 0 else guard, hand_l=guard if side > 0 else punch, **bare))
    else:                             # mati: rubuh seperti Juggernaut, tanpa kapak
        out = [dict(p, axe=None, ground_axe=False, trail=None) for p in _poses("death")]
        out += [out[-1]] * (10 - len(out))
    return out


G.poses = poses


def slit(a, eye):
    """Celah perban gelap di sekitar mata biar nyalanya kelihatan."""
    near = np.zeros(eye.shape, bool)
    for dy in range(-2, 3):
        for dx in range(-5, 6):
            near |= np.roll(eye, (dy, dx), (0, 1))
    a[:, :, :3][near & ~eye & (a[:, :, 3] > 0)] = (40, 30, 24)


def wrap(img):
    """Semua warna jadi perban: terang-gelap dipertahankan, ditambah sela lilitan. Mata & garis tepi tetap."""
    a = np.array(img)
    rgb = a[:, :, :3].astype(float)
    lum = rgb @ np.array([0.3, 0.59, 0.11])
    eye = (a[:, :, :3] == G.EYE).all(axis=2)
    body = (a[:, :, 3] > 0) & (lum > 30) & ~eye
    yy, xx = np.indices(lum.shape)
    py, px = (yy % G.H) // 2, (xx % G.W) // 2
    gap = (py * 3 + np.where((py // 8) % 2, px, -px)) % 11 < 3
    tone = np.clip(((lum - 30) / 150 * len(WRAP)).astype(int), 0, len(WRAP) - 1)
    a[:, :, :3][body] = WRAP[tone][body]
    a[:, :, :3][body & gap] = GAP
    slit(a, eye)
    return Image.fromarray(a)


if __name__ == "__main__":
    dest = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "src", "Aset", "MummyJuggernaut")
    os.makedirs(dest, exist_ok=True)
    for anim in sys.argv[1:] or ("walk", "attack", "death"):
        wrap(G.sheet(anim, True)).save(os.path.join(dest, anim + ".png"), optimize=True)
        print(anim, "ok", flush=True)
