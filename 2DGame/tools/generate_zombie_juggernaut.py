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

ANIMS = ("walk", "attack", "death")

if __name__ == "__main__":
    dest = os.path.join(HERE, "..", "src", "Aset", "ZombieJuggernaut")
    os.makedirs(dest, exist_ok=True)
    for anim in sys.argv[1:] or ANIMS:
        G.sheet(anim, True).save(os.path.join(dest, anim + ".png"), optimize=True)
        print(anim, "ok", flush=True)
