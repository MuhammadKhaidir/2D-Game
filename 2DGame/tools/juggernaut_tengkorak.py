"""
Wujud TENGKORAK 3D (monster Skull Juggernaut): anatomi tulang lengkap, dirender 3D lalu dijadikan pixel art.
Pose, frame, dan kapak tetap punya generate_juggernaut.py; yang diganti badan dan cara render-nya.
Render: supersample 4x, pencahayaan halus, bayangan antar tulang (shadow map), ambient occlusion,
tanpa garis tepi kartun. Khusus monster Skull Juggernaut; sprite hero Juggernaut tidak disentuh.
    python3 tools/juggernaut_tengkorak.py      -> tulis src/Aset/SkullJuggernaut/*.png
"""
import math
import os
import sys
import numpy as np
from PIL import Image, ImageDraw

G = None
SKALA = 0.68         # sama dengan SCALE di generate_juggernaut.py; ukuran badan (SkullJuggernaut.bodyHeight() harus ikut kalau ini diubah)
SS = 4               # supersample per piksel sprite
ALBEDO = {
    #            warna dasar        kilap
    "bone":      ((204, 193, 168), 0.14),
    "cartilage": ((166, 155, 134), 0.08),
    "tooth":     ((236, 228, 205), 0.30),
    "suture":    ((128, 108, 84), 0.0),
    "void":      ((34, 25, 20), 0.0),
    "steel":     ((148, 157, 176), 0.75),
    "bronze":    ((176, 124, 52), 0.55),
    "wood":      ((104, 68, 40), 0.08),
    "leather":   ((94, 58, 36), 0.08),
    "strap":     ((66, 49, 40), 0.06),
}


def V3(*a):
    return np.array(a, dtype=float)


# ------------------------------------------------------------------ pembentuk tulang
def kasar(local, seed):
    """Bercak besar + pori halus; nilainya sekitar -1..1."""
    pori = G.vnoise(local, 0.9, seed + 7)
    return (G.vnoise(local, 4.5, seed) - 0.5) * 1.8 + (G.vnoise(local, 1.7, seed + 3) - 0.5) * 0.8 - np.clip(0.24 - pori, 0, 1) * 4


def blob(pts, c, r, mat="bone", seed=1, keep=None, paint=None, R=None):
    def cat(lp, p, nor, mats, tone):
        tone = kasar(lp, seed)
        return paint(lp, p, nor, mats, tone) if paint else (mats, tone)

    G.ellipsoid(V3(*c), r, mat, pts, seed=seed, keep=keep, paint=cat, R=R)


def tube(pts, path, radii, mat="bone", seed=1, caps=True):
    """Tabung mulus (Catmull-Rom) lewat titik-titik path, jari-jari berubah sepanjang tulang."""
    P = [V3(*q) for q in path]
    Q = [2 * P[0] - P[1]] + P + [2 * P[-1] - P[-2]]
    samp = []
    for i in range(1, len(Q) - 2):
        a, b, c, d = Q[i - 1], Q[i], Q[i + 1], Q[i + 2]
        n = max(3, int(np.linalg.norm(c - b) / G.STEP) + 2)
        t = np.linspace(0, 1, n, endpoint=(i == len(Q) - 3))[:, None]
        samp.append(0.5 * (2 * b + (c - a) * t + (2 * a - 5 * b + 4 * c - d) * t ** 2 + (3 * b - a - 3 * c + d) * t ** 3))
    s = np.concatenate(samp)
    L = np.concatenate([[0], np.cumsum(np.linalg.norm(np.diff(s, axis=0), axis=1))])
    rad = np.interp(L / L[-1], np.linspace(0, 1, len(radii)), radii)
    tang = np.gradient(s, axis=0)
    tang /= np.linalg.norm(tang, axis=1)[:, None] + 1e-9
    side = G.frame_from(tang[0])[0]
    na = max(8, int(2 * math.pi * max(radii) / G.STEP) + 1)
    an = np.linspace(0, 2 * math.pi, na, endpoint=False)
    ca, sa = np.cos(an)[:, None], np.sin(an)[:, None]
    pos, nor = [], []
    for p, t, r in zip(s, tang, rad):
        side = G.nz(side - t * np.dot(side, t))
        ring = ca * side + sa * np.cross(t, side)
        pos.append(p + ring * r)
        nor.append(ring)
    pos, nor = np.concatenate(pos), np.concatenate(nor)
    pts.add(pos, nor, mat, kasar(pos - s[0], seed))
    if caps:
        for c, r in ((s[0], rad[0]), (s[-1], rad[-1])):
            blob(pts, c, (r, r, r), mat, seed=seed)


def plate(pts, a, b, c, tebal=0.9, mat="bone", seed=3):
    """Tulang pipih segitiga (belikat, sakrum, rahang belakang) dengan pinggiran menebal."""
    a, b, c = V3(*a), V3(*b), V3(*c)
    n = G.nz(np.cross(b - a, c - a))
    m = int(max(np.linalg.norm(b - a), np.linalg.norm(c - a), np.linalg.norm(c - b)) / G.STEP * 1.4) + 2
    i, j = np.meshgrid(np.arange(m + 1), np.arange(m + 1))
    k = i + j <= m
    u, w = i[k] / m, j[k] / m
    base = a + np.outer(u, b - a) + np.outer(w, c - a)
    cekung = (u * w * (1 - u - w) * 27)[:, None] * tebal * 0.7          # sedikit cekung di tengah
    for s in (1, -1):
        p = base + n * (s * tebal * 0.5) - n * cekung
        pts.add(p, np.tile(n * s, (len(p), 1)), mat, kasar(p - a, seed))
    for q, r in ((a, b), (b, c), (c, a)):
        tube(pts, [q, r], [tebal * 0.9, tebal * 0.9], mat, seed)


def zs(y):
    """Lengkung tulang belakang dilihat dari samping (lordosis pinggang, kifosis dada, leher maju)."""
    return float(np.interp(y, [46, 50, 57, 65, 73, 80, 86, 92], [-6, -4.2, -2.2, -5.5, -8.2, -6.4, -2.6, -0.8]))


def vertebra(pts, y, r, seed):
    z = zs(y)
    blob(pts, (0, y, z), (r, r * 0.38, r * 0.8), seed=seed)                                    # badan ruas
    blob(pts, (0, y + r * 0.56, z), (r * 0.72, r * 0.2, r * 0.58), "cartilage", seed=seed)     # bantalan antar ruas
    tube(pts, [(0, y, z - r * 0.5), (0, y - r * 0.25, z - r * 1.25), (0, y - r * 0.65, z - r * 1.7)], [r * 0.34, r * 0.2], seed=seed)
    for s in (-1, 1):                                                                          # taju samping
        tube(pts, [(s * r * 0.7, y, z - r * 0.4), (s * (r + 2.0), y + 0.5, z - r * 0.9)], [r * 0.28, r * 0.22], seed=seed)


# ------------------------------------------------------------------ badan
def torso(pts):
    for i, (y, r) in enumerate(((50.5, 4.6), (54.6, 4.5), (58.7, 4.2), (62.8, 3.8),             # pinggang
                                (66.7, 3.4), (70.4, 3.3), (74.0, 3.2), (77.5, 3.1), (80.8, 3.0))):  # dada
        vertebra(pts, y, r, 20 + i)
    blob(pts, (0, 71, -0.8), (10.0, 9.0, 4.6), "void")                                         # rongga dada gelap

    # 7 pasang rusuk: belakang -> samping -> depan, lalu tulang rawan ke tulang dada
    lebar = (9.5, 13.0, 15.8, 17.3, 17.8, 16.8, 15.0)
    depan = (7.2, 9.4, 11.0, 11.8, 11.8, 10.4, 7.8)
    dada = (78.6, 75.4, 72.2, 69.2, 66.6)
    for s in (-1, 1):
        for i, (w, zf) in enumerate(zip(lebar, depan)):
            yb = 81.2 - i * 3.55
            zb = zs(yb)
            ujung = (s * w * (0.56 if i < 5 else 0.66 + 0.14 * (i - 5)), yb - 5.6, zf * (0.9 if i < 5 else 0.82))
            tube(pts, [(s * 2.4, yb + 0.6, zb), (s * w * 0.55, yb + 0.5, zb - 2.3), (s * w * 0.93, yb - 1.4, zb * 0.45),
                       (s * w, yb - 3.2, 1.2), (s * w * 0.87, yb - 4.6, zf * 0.62), ujung], [1.0, 1.15, 1.15, 0.95], seed=60 + i)
            if i < 5:
                tube(pts, [ujung, (s * w * 0.3, (ujung[1] + dada[i]) / 2 - 0.4, zf + 0.5), (s * 1.6, dada[i], zf + 0.4)],
                     [0.9, 0.75], "cartilage", seed=70 + i)
        tube(pts, [(s * 11.7, 61.8, 9.4), (s * 7.5, 63.6, 11.0), (s * 4.0, 66.4, 12.0)], [0.8, 0.9], "cartilage", seed=77)   # lengkung iga
    blob(pts, (0, 78.4, 9.8), (3.2, 2.7, 1.4), seed=80)                                        # manubrium
    tube(pts, [(0, 75.6, 11.2), (0, 71, 12.4), (0, 66.4, 12.6)], [1.7, 1.55, 1.8], seed=81)    # badan tulang dada
    tube(pts, [(0, 65.0, 12.4), (0, 61.6, 11.2)], [1.0, 0.35], seed=82)                        # xifoid

    for s in (-1, 1):
        tube(pts, [(s * 2.0, 80.6, 10.2), (s * 8, 82.4, 10.2), (s * 15, 81.4, 4.6), (s * 22.5, 81.0, -0.2)], [1.8, 1.25, 1.2, 1.7], seed=83)   # selangka
        plate(pts, (s * 6.0, 80.5, -11.0), (s * 19.5, 78.5, -6.4), (s * 9.5, 64.5, -12.0), 1.2, seed=84)                                        # belikat
        tube(pts, [(s * 6.4, 76.2, -12.6), (s * 15, 79.4, -10.6), (s * 21.5, 81.6, -5), (s * 23.0, 81.0, -0.8)], [0.9, 1.3, 1.7], seed=85)      # spina + akromion
        blob(pts, (s * 20.6, 76.6, -2.0), (2.0, 3.0, 2.6), seed=86)                                                                            # glenoid
    panggul(pts)


def panggul(pts):
    def bez(a, b, c, t):
        return V3(*a) * (1 - t) ** 2 + V3(*b) * 2 * t * (1 - t) + V3(*c) * t * t

    for s in (-1, 1):
        nu, nv = 96, 72
        u, w = np.meshgrid(np.linspace(0, 1, nu), np.linspace(0, 1, nv))
        u, w = u.ravel()[:, None], w.ravel()[:, None]
        krista = ((s * 16.0, 50.5, 5.6), (s * 21.0, 64.0, -2.0), (s * 3.8, 51.5, -7.4))
        atas = bez(*krista, u)
        bawah = bez((s * 9.4, 42.5, 3.4), (s * 8.0, 42.0, -1.0), (s * 4.0, 43.5, -5.4), u)
        cekung = np.sin(math.pi * w) * np.sin(math.pi * u)
        p = atas * (1 - w) + bawah * w - V3(0, 0, 3.4) * cekung
        g = p.reshape(nv, nu, 3)
        nor = np.cross(np.gradient(g, axis=1), np.gradient(g, axis=0)).reshape(-1, 3) * -s
        nor /= np.linalg.norm(nor, axis=1)[:, None] + 1e-9
        for sisi in (1, -1):
            q = p + nor * 0.55 * sisi
            pts.add(q, nor * sisi, "bone", kasar(q - p[0], 90))
        t = np.linspace(0, 1, 11)[:, None]
        tube(pts, bez(*krista, t), [1.8, 1.3, 1.7], seed=91)
        tube(pts, [(s * 16.0, 50.5, 5.6), (s * 11.6, 46.6, 3.6), (s * 10.0, 43.6, 3.4)], [1.6, 1.2, 1.8], seed=91)
        an = np.linspace(0, 2 * math.pi, 12)
        tube(pts, [(s * (10.4 + 0.3 * math.cos(a)), 41.5 + 3.2 * math.sin(a), 0.6 + 3.2 * math.cos(a)) for a in an], [1.2, 1.2], seed=92, caps=False)   # asetabulum
        tube(pts, [(s * 9.6, 42.0, 3.2), (s * 5.2, 40.4, 6.4), (s * 1.0, 39.2, 7.0)], [2.0, 1.3, 1.8], seed=93)                                      # ramus atas pubis
        tube(pts, [(s * 9.6, 39.6, -0.8), (s * 8.4, 34.0, -1.0), (s * 6.0, 32.8, 2.0), (s * 1.0, 36.4, 6.6)], [2.0, 2.3, 1.2, 1.3], seed=94)          # iskium (lubang obturator)
    blob(pts, (0, 37.8, 6.8), (1.2, 2.4, 1.2), "cartilage")                                    # simfisis
    plate(pts, (-4.6, 51.0, -6.0), (4.6, 51.0, -6.0), (0, 40.5, -5.2), 2.2, seed=95)           # sakrum
    for i in range(3):
        for s in (-1, 1):
            blob(pts, (s * (2.3 - i * 0.5), 48.4 - i * 2.6, -4.3), (0.65, 0.65, 0.65), "void")
            blob(pts, (s * (2.3 - i * 0.5), 48.4 - i * 2.6, -7.2), (0.65, 0.65, 0.65), "void")
    tube(pts, [(0, 40.5, -5.2), (0, 37.0, -3.4)], [1.1, 0.5], seed=96)                         # tulang ekor


def arm(pts, side, target, elbow=None):
    sh = V3(24.5 * side, 76, -0.5)
    el, hand = G.ik(sh, target, 23, 21, (0.8 * side, -0.15, -0.65))
    up, fo = G.nz(el - sh), G.nz(hand - el)
    ax = G.nz(np.cross(up, V3(0, 0, 1)))
    blob(pts, sh + V3(-side * 1.2, 0.3, 0), (3.6, 3.8, 3.6), seed=12)                          # kepala humerus
    blob(pts, sh + V3(side * 1.6, -1.8, 0.6), (2.4, 3.6, 2.4), seed=12)                        # tuberkel besar
    tube(pts, [sh + up * 1.5, sh + up * 7, sh + up * 15, el - up * 1.5], [3.6, 2.5, 2.3, 3.0], seed=13, caps=False)
    tube(pts, [el + ax * 3.6 - up * 1.0, el + ax * 1.2 - up * 0.2, el - ax * 1.2 - up * 0.2, el - ax * 3.6 - up * 1.0], [1.3, 2.0, 1.5, 1.2], seed=13)   # epikondilus + troklea

    across = G.nz(np.cross(fo, V3(0, 0, 1)))
    belakang = G.nz(np.cross(across, fo))
    if belakang[2] > 0:
        belakang = -belakang
    blob(pts, el + belakang * 2.4 - fo * 1.0, (1.6, 2.0, 1.6), seed=14)                        # olekranon (siku)
    tube(pts, [el + across * 1.9 + fo * 1.0, el + across * 3.0 + fo * 10, hand + across * 2.3 - fo * 1.8], [2.2, 1.35, 1.15, 1.3], seed=15)   # ulna
    blob(pts, el - across * 2.0 + fo * 2.2, (1.9, 1.5, 1.9), seed=16)
    tube(pts, [el - across * 2.0 + fo * 2.6, el - across * 3.2 + fo * 11, hand - across * 2.2 - fo * 2.0], [1.2, 1.3, 2.2], seed=16)           # radius

    for k, (a, f) in enumerate(((-1.8, -0.8), (0, -0.9), (1.8, -0.8), (-1.1, 0.7), (1.1, 0.7))):   # karpal
        blob(pts, hand + across * a + fo * f, (1.3, 1.2, 1.3), seed=30 + k)
    telapak = G.nz(np.cross(fo, across))
    if np.dot(telapak, V3(-side, 0, 0.4)) < 0:
        telapak = -telapak
    for k in (-1.5, -0.5, 0.5, 1.5):                                                           # metakarpal + ruas jari
        a = hand + across * k * 1.1 + fo * 1.4
        b = hand + across * k * 2.3 + fo * 5.6
        c = b + telapak * 3.0 + fo * 1.0
        d = c + telapak * 0.8 - fo * 3.0
        for p, q, r in ((a, b, 0.85), (b, c, 0.8), (c, d, 0.7)):
            tube(pts, [p, q], [r, r * 0.75], seed=40, caps=False)
            blob(pts, q, (r * 1.02, r * 1.02, r * 1.02), seed=41)
    j0 = hand - across * 2.6 + fo * 0.4
    j1 = j0 - across * 1.4 + telapak * 2.2 + fo * 2.2
    tube(pts, [j0, j1, j1 + telapak * 2.0 + fo * 1.2 + across * 1.2], [1.15, 0.95, 0.65], seed=42)       # jempol
    return hand + fo * 2.5


def leg(pts, side, hip, foot, flat=False):
    root = V3(10 * side, hip, 0)
    ankle = V3(*foot) + V3(0, 7, 0)
    knee, ankle = G.ik(root, ankle, 19, 19.5, (0.25 * side, 0, 1))
    blob(pts, root, (3.1, 3.1, 3.1), seed=21)                                                  # kepala femur
    troc = root + V3(side * 4.6, -2.6, -0.4)
    tube(pts, [root, troc], [2.4, 2.8], seed=21, caps=False)                                   # leher femur
    blob(pts, troc + V3(side * 0.4, 0.5, -0.4), (2.2, 3.4, 2.4), seed=22)                      # trokanter besar
    u = G.nz(knee - troc)
    tube(pts, [troc, troc + (knee - troc) * 0.5 + V3(0, 0, 1.2), knee - u * 1.0], [3.2, 2.45, 2.35, 3.4], seed=23, caps=False)
    tube(pts, [knee + V3(-3.3, 0.2, -0.4), knee + V3(-1.0, 1.0, 0.2), knee + V3(1.0, 1.0, 0.2), knee + V3(3.3, 0.2, -0.4)], [2.5, 2.1, 2.1, 2.5], seed=24)   # kondilus
    blob(pts, knee + V3(0, -0.4, 4.6), (1.8, 2.2, 1.2), seed=25)                               # tempurung lutut

    atas = knee + V3(0, -3.0, 0)
    blob(pts, atas, (4.2, 1.3, 3.2), seed=26)                                                  # dataran tibia
    d = ankle - atas
    tube(pts, [atas, atas + d * 0.22 + V3(-side * 0.7, 0, 0.7), atas + d * 0.65 + V3(-side * 0.9, 0, 0.5), ankle + V3(-side * 0.6, 0, 0)],
         [3.6, 2.3, 1.9, 2.5], seed=27)                                                        # tibia
    tube(pts, [atas + V3(side * 3.9, -0.6, -1.0), atas + d * 0.5 + V3(side * 3.8, 0, -0.8), ankle + V3(side * 2.9, -1.0, -0.4)],
         [1.6, 0.95, 1.0, 1.6], seed=28)                                                       # fibula
    blob(pts, ankle + V3(-side * 2.2, -1.0, 0), (1.5, 2.0, 1.6), seed=29)                      # maleolus

    b = ankle - V3(0, 7, 0)                                                                    # telapak
    blob(pts, ankle + V3(0, -2.2, 0.6), (2.6, 2.0, 2.8), seed=30)                              # talus
    blob(pts, b + V3(side * 0.3, 2.3, -3.0), (2.5, 2.4, 4.0), seed=31)                         # tumit
    for k, x in enumerate((-2.2, 0.0, 2.2)):
        blob(pts, b + V3(x, 3.6 - 0.2 * k, 3.0), (1.3, 1.4, 1.6), seed=32 + k)                 # tarsal
    for k in range(5):
        t = k - 2                                                                              # t * side < 0 = sisi jempol
        jempol = t * side < -1.5
        r = 1.35 if jempol else 0.9
        a = b + V3(t * 1.25, 3.4, 4.2)
        m = b + V3(t * 2.35, 1.7, 9.6 - 0.35 * t * side)
        e = b + V3(t * 2.6, 1.1, 12.0 - 0.6 * t * side)
        f = b + V3(t * 2.7, 0.9, 13.8 - 0.8 * t * side)
        tube(pts, [a, m], [r, r * 0.8], seed=33, caps=False)                                   # metatarsal
        for p in (m, e, f):
            blob(pts, p, (r * 1.05, r * 0.95, r * 1.05), seed=34)
        tube(pts, [m, e, f], [r * 0.75, r * 0.6], seed=35, caps=False)                         # ruas jari kaki


def rok(pts, swing_l, swing_r, lunge=0.0):
    pass                                                                                       # tanpa kain: panggul & paha kelihatan


def mantle(pts):
    pass


# ------------------------------------------------------------------ tengkorak
NAIK = 1.0
MATA = [(-4.3, 98.3 + NAIK, 9.2), (4.3, 98.3 + NAIK, 9.2)]


def head(out, sway, roar, chin=0.0, flow=None):
    for i, y in enumerate((83.6, 86.4, 89.2, 92.0)):                                           # ruas leher
        vertebra(out, y, 2.7, 50 + i)
    pts = G.Cloud()
    n = NAIK
    drop = 3.0 if roar else 0.0

    def lubang(p):
        x, y, z = p[:, 0], p[:, 1] - n, p[:, 2]
        miring = y - 98.4 + 0.12 * (np.abs(x) - 4.3)
        mata = (z > 2.5) & (((np.abs(x) - 4.3) / 3.2) ** 4 + (miring / 2.8) ** 4 < 1)
        hidung = (z > 6) & (y > 92.6) & (y < 96.6) & (np.abs(x) < (96.6 - y) * 0.52 + 0.35) & ~((y < 93.6) & (np.abs(x) < 0.45))
        return ~(mata | hidung)

    def sutura(lp, p, nor, mats, tone):
        x, y, z = p[:, 0], p[:, 1] - n, p[:, 2]
        koronal = (y > 101) & (np.abs(z - 1.6 - 0.45 * np.sin(x * 2.3) - (y - 108) * 0.25) < 0.28)
        sagital = (y > 106) & (z < 1.6) & (np.abs(x - 0.45 * np.sin(z * 2.3)) < 0.26)
        retak = (z > 4) & (y > 103.5) & (np.abs(x - 3.6 - (y - 106) * 0.5 - 0.5 * np.sin(y * 3)) < 0.24)
        mats = G.set_mat(mats, koronal | sagital | retak, "suture")
        return mats, tone

    blob(pts, (0, 101.6 + n, -0.8), (10.2, 9.4, 11.0), seed=51, keep=lubang, paint=sutura)     # tempurung
    blob(pts, (0, 99.8 + n, -1.8), (8.4, 7.4, 8.2), "void")                                    # isi gelap
    blob(pts, (0, 93.2 + n, 7.0), (5.0, 3.3, 4.0), seed=52, keep=lubang)                       # rahang atas
    blob(pts, (0, 94.8 + n, 7.6), (1.9, 2.1, 2.0), "void")
    for s in (-1, 1):
        blob(pts, (s * 4.3, 98.3 + n, 4.9), (3.7, 3.4, 3.2), "void")                           # dasar rongga mata
        an = np.linspace(0, 2 * math.pi, 18)
        tepi = []
        for a in an:
            ca, sa = math.cos(a), math.sin(a)
            x = 4.3 + 3.4 * math.copysign(abs(ca) ** 0.5, ca)
            y = 98.4 + 3.0 * math.copysign(abs(sa) ** 0.5, sa) - 0.12 * (x - 4.3)
            zz = -0.8 + 11.0 * math.sqrt(max(0.05, 1 - (x / 10.2) ** 2 - ((y - 101.6) / 9.4) ** 2))
            tepi.append((s * x, y + n, zz + 0.25))
        tube(pts, tepi, [0.55, 0.55], seed=53, caps=False)                                       # tepi rongga mata
        tube(pts, [(0, 101.4 + n, 10.3), (s * 3.6, 102.6 + n, 10.0), (s * 7.6, 101.6 + n, 7.4)], [0.7, 0.95, 0.65], seed=54)   # tulang alis
        blob(pts, (s * 7.3, 94.9 + n, 6.4), (1.9, 1.7, 2.2), seed=55)                          # tulang pipi
        tube(pts, [(s * 7.8, 94.8 + n, 6.6), (s * 11.0, 95.6 + n, 2.6), (s * 9.9, 96.6 + n, -1.8)], [1.1, 0.8, 1.0], seed=56)   # lengkung zigoma
        blob(pts, (s * 8.2, 94.0 + n, -4.0), (1.6, 2.6, 1.8), seed=57)                         # prosesus mastoid
    tube(pts, [(0, 100.6 + n, 10.4), (0, 97.0 + n, 11.6)], [0.85, 1.0], seed=58)               # tulang hidung

    def busur(x):
        return 11.3 - 3.2 * (x / 4.8) ** 2

    for x in (-4.0, -2.4, -0.8, 0.8, 2.4, 4.0):                                                # gigi satu per satu
        tube(pts, [(x, 91.3 + n, busur(x) - 0.3), (x, 89.4 + n, busur(x))], [0.66, 0.5], "tooth", seed=59)
        tube(pts, [(x, 86.6 + n - drop, busur(x) - 0.6), (x, 88.4 + n - drop, busur(x) - 0.4)], [0.66, 0.46], "tooth", seed=59)
    blob(pts, (0, 89.0 + n - drop * 0.5, 6.0), (4.4, 1.3 + drop * 0.6, 3.8), "void")           # rongga mulut
    for s in (-1, 1):                                                                          # rahang bawah
        sendi, sudut = (s * 8.8, 95.0 + n, -0.6), (s * 8.0, 87.2 + n - drop * 0.35, 0.2)
        korono = (s * 7.4, 92.6 + n - drop * 0.5, 4.2)
        tube(pts, [sendi, sudut, (s * 6.0, 85.4 + n - drop * 0.8, 6.6), (s * 2.6, 85.0 + n - drop, 10.4), (0, 85.0 + n - drop, 11.0)],
             [1.15, 1.5, 1.2, 1.2, 1.3], seed=61)
        plate(pts, sendi, sudut, korono, 0.9, seed=62)                                         # ramus
        tube(pts, [sudut, (s * 5.4, 86.8 + n - drop * 0.85, 7.0), (s * 1.6, 86.4 + n - drop, busur(1.6) - 0.9)], [0.9, 0.9], seed=63)
    blob(pts, (0, 85.0 + n - drop, 11.0), (2.4, 1.8, 1.4), seed=64)                            # dagu
    if chin:                                                                                   # mendongak
        piv, up = V3(0, 87, 0), V3(0, 3.5 * chin, 1.5 * chin)
        R = G.rot("x", -chin)
        for k in range(len(pts.P)):
            pts.P[k] = (pts.P[k] - piv) @ R.T + piv + up
            pts.N[k] = pts.N[k] @ R.T
    out.merge(pts, t=V3(*G.HEAD_OFF))


# ------------------------------------------------------------------ renderer 3D
def _geser(a, dy, dx):
    return np.roll(np.roll(a, dy, 0), dx, 1)


def render(cloud, yaw, eyes, trail=None):
    W, H, FX, FY, S = G.W, G.H, G.FX, G.FY, G.SCALE
    P, N = np.concatenate(cloud.P), np.concatenate(cloud.N)
    Mt, T = np.concatenate(cloud.Mt), np.concatenate(cloud.T)
    c, s = math.cos(yaw), math.sin(yaw)
    cp, sp = math.cos(G.PITCH), math.sin(G.PITCH)

    def view(q):
        sx = q[:, 0] * c + q[:, 2] * s
        d = -q[:, 0] * s + q[:, 2] * c
        return np.stack([sx, q[:, 1] * cp - d * sp, d * cp + q[:, 1] * sp], 1)

    Vw, VN = view(P), view(N)
    px = np.floor(FX * SS + Vw[:, 0] * S * SS).astype(int)
    py = np.floor(FY * SS - Vw[:, 1] * S * SS).astype(int)
    x0, x1 = max(0, px.min() // SS - 5), min(W, px.max() // SS + 6)
    y0, y1 = max(0, py.min() // SS - 5), min(H, py.max() // SS + 6)
    cw, ch = (x1 - x0) * SS, (y1 - y0) * SS
    lx, ly = px - x0 * SS, py - y0 * SS
    idx = np.flatnonzero((lx >= 1) & (lx < cw - 2) & (ly >= 1) & (ly < ch - 2))
    idx = idx[np.argsort(Vw[idx, 2], kind="stable")]
    buf = np.full(cw * ch, -1)
    buf[((ly[idx] * cw + lx[idx])[:, None] + np.array([0, 1, cw, cw + 1])).ravel()] = np.repeat(idx, 4)
    yy, xx = np.nonzero(buf.reshape(ch, cw) >= 0)
    k = buf[yy * cw + xx]
    z = np.full((ch, cw), -1e4)
    z[yy, xx] = Vw[k, 2]

    n = VN[k] * np.where(VN[k, 2] < -0.05, -1.0, 1.0)[:, None]                 # tulang tipis: dua sisi
    L = G.nz((-0.6, 0.62, 0.5))

    # shadow map: tulang saling membayangi
    a = G.nz(np.cross((0, 1, 0), L))
    b = np.cross(L, a)
    su, sv, sw = Vw @ a, Vw @ b, Vw @ L
    R = 2.2
    gu, gv = ((su - su.min()) * R).astype(int) + 2, ((sv - sv.min()) * R).astype(int) + 2
    mw, mh = gu.max() + 3, gv.max() + 3
    urut = np.argsort(sw, kind="stable")
    smap = np.full(mw * mh, -1e9)
    smap[((gv[urut] * mw + gu[urut])[:, None] + np.array([0, 1, mw, mw + 1])).ravel()] = np.repeat(sw[urut], 4)
    lit = 0
    for dy, dx in ((0, 0), (1, 1), (-1, 0), (0, -1)):
        lit = lit + (smap[(gv[k] + dy) * mw + gu[k] + dx] <= sw[k] + 2.6)
    lit = lit / 4.0

    # ambient occlusion: celah antar rusuk / ruas / rongga jadi gelap
    occ = 0
    for j in range(14):
        rad = 2.0 + 15.0 * (j + 0.5) / 14
        an = j * 2.39996
        d = _geser(z, int(round(rad * math.sin(an))), int(round(rad * math.cos(an))))[yy, xx] - Vw[k, 2] - 0.8
        occ = occ + np.clip(d / 3.5, 0, 1) * np.where(d < 16, 1.0, 0.35)
    ao = 1 - np.minimum(1, occ / 14 * 2.0) * 0.68

    alb = np.zeros((len(G.MATS), 3))
    gloss = np.zeros(len(G.MATS))
    for nama, (rgb, g) in ALBEDO.items():
        alb[G.M[nama]], gloss[G.M[nama]] = rgb, g
    m = Mt[k]
    t = T[k]
    col = alb[m] * (1 + 0.15 * t)[:, None]
    col = np.where(((t < -0.15) & (m == G.M["bone"]))[:, None], col * np.array([0.95, 0.88, 0.76]), col)   # noda tulang tua
    diff = np.clip(n @ L, 0, 1) * lit
    hemi = (0.5 + 0.5 * n[:, 1])[:, None]
    amb = np.array([0.20, 0.16, 0.16]) * (1 - hemi) + np.array([0.42, 0.43, 0.49]) * hemi
    cahaya = amb * ao[:, None] + np.array([0.95, 0.91, 0.82]) * (diff * (0.55 + 0.45 * ao))[:, None]
    cahaya += np.array([0.10, 0.12, 0.17]) * (np.clip(n @ G.nz((0.85, 0.1, 0.25)), 0, 1) * ao)[:, None]
    rim = np.clip(n @ G.nz((0.7, 0.35, -0.6)), 0, 1) * (1 - np.abs(n[:, 2])) ** 1.5
    cahaya += np.array([0.34, 0.42, 0.56]) * (rim * ao)[:, None]
    spec = np.clip(n @ G.nz(L + np.array([0, 0, 1.0])), 0, 1) ** 26 * gloss[m] * lit
    col = np.clip(col * cahaya + spec[:, None] * 230, 0, 255)

    # perkecil 4x (anti-alias)
    rgb = np.zeros((ch, cw, 3))
    rgb[yy, xx] = col
    cnt = (z > -9e3).reshape(y1 - y0, SS, x1 - x0, SS).sum((1, 3)).astype(float)
    rgb = rgb.reshape(y1 - y0, SS, x1 - x0, SS, 3).sum((1, 3)) / np.maximum(cnt, 1)[..., None]
    alpha = np.clip((cnt / SS ** 2 - 0.10) / 0.72, 0, 1)
    zk = z.reshape(y1 - y0, SS, x1 - x0, SS).max((1, 3))

    # pertajam detail tulang
    bobot = sum(_geser(alpha, dy, dx) for dy in (-1, 0, 1) for dx in (-1, 0, 1))
    blur = sum(_geser(rgb * alpha[..., None], dy, dx) for dy in (-1, 0, 1) for dx in (-1, 0, 1)) / np.maximum(bobot, 1e-6)[..., None]
    rgb = np.clip(rgb + 0.65 * (rgb - blur) * (alpha > 0)[..., None], 0, 255)

    # bayang tipis di tepi luar biar kebaca di tanah terang (bukan garis hitam kartun)
    halo = np.max([_geser(alpha, dy, dx) for dy, dx in ((-1, 0), (1, 0), (0, -1), (0, 1))], axis=0) * 0.5
    oa = alpha + halo * (1 - alpha)
    rgb = (rgb * alpha[..., None] + np.array([16, 11, 10]) * (halo * (1 - alpha))[..., None]) / np.maximum(oa, 1e-6)[..., None]

    img = np.zeros((H, W, 4), np.uint8)
    img[y0:y1, x0:x1, :3] = np.round(rgb).astype(np.uint8)
    img[y0:y1, x0:x1, 3] = np.round(oa * 255).astype(np.uint8)
    zf = np.full((H, W), -1e4)
    zf[y0:y1, x0:x1] = zk

    if trail:                                                  # jejak tebasan kapak
        cl, seg = np.zeros((H, W, 3)), np.zeros((H, W))
        for i in range(len(trail) - 1):
            q = view(np.array([trail[i][0], trail[i][1], trail[i + 1][1], trail[i + 1][0]]))
            f = (i + 1) / (len(trail) - 1)
            a_, c_, d_, b_ = [(FX + x * S, FY - y * S) for x, y, _ in q]
            mid = lambda m1, m2: (m1[0] + (m2[0] - m1[0]) * 0.72, m1[1] + (m2[1] - m1[1]) * 0.72)
            for quad, warna, al in (((a_, c_, d_, b_), (104, 140, 205), 55 + 90 * f), ((mid(a_, c_), c_, d_, mid(b_, d_)), (228, 238, 250), 80 + 130 * f)):
                mask = Image.new("L", (W, H), 0)
                ImageDraw.Draw(mask).polygon([(float(x), float(y)) for x, y in quad], fill=1)
                hit = (np.asarray(mask) == 1) & ((img[..., 3] < 128) | (q[:, 2].mean() > zf + 1))
                cl[hit], seg[hit] = warna, np.maximum(seg[hit], al)
        under, al = img[..., 3] / 255.0, seg / 255.0
        out_a = al + under * (1 - al)
        mix = (cl * al[..., None] + img[..., :3] * (under * (1 - al))[..., None]) / np.maximum(out_a, 1e-6)[..., None]
        on = seg > 0
        img[on, :3] = mix[on].astype(np.uint8)
        img[on, 3] = np.round(out_a[on] * 255).astype(np.uint8)

    if eyes and c > -0.5:                                      # bara mata jauh di dalam rongga
        for ex, ey, ez in view(np.array(eyes)):
            x, y = int(math.floor(FX + ex * S)), int(math.floor(FY - ey * S))
            if not (3 <= x < W - 3 and 3 <= y < H - 3) or zf[y, x] > ez + 2.0:
                continue
            x0e = x - 1 if (abs(s) < 0.5 and ex < 0) else x
            lebar = 1 if abs(s) > 0.5 else 2
            for yy_, xx_ in [(y - 1, x0e + i) for i in range(lebar)] + [(y + 1, x0e + i) for i in range(lebar)] + [(y, x0e - 1), (y, x0e + lebar)]:
                if img[yy_, xx_, 3] > 200 and tuple(img[yy_, xx_, :3]) != G.EYE:
                    img[yy_, xx_, :3] = (img[yy_, xx_, :3] * 0.6 + np.array([40, 130, 170]) * 0.4).astype(np.uint8)
            img[y, x0e:x0e + lebar] = G.EYE + (255,)
    return jadi_pixel(Image.fromarray(img, "RGBA"), G.EYE)


# ------------------------------------------------------------------ jadikan pixel art
# Hanya mengubah grafiknya: gradasi halus diratakan, warna dikunci ke
# palet yang diambil dari sprite aslinya, tepi tegas. Bentuk, pose, dan anatomi tulang tidak diubah.
PALET = np.array([[int(c[i:i + 2], 16) for i in (0, 2, 4)] for c in (
    "060404 171211 251f1c 312b28 3e3836 4c4847 6b4e30 635c57 7e7262 b67a30 9a8970 b5a183 ceba9b ead6b3 faf5dc 30364a 535b72 7e879d b0b9ca e8eef7").split()], dtype=float)
GARIS = (24, 14, 14)


def jadi_pixel(img, mata):
    a = np.asarray(img.convert("RGBA")).astype(float)
    al, rgb = a[..., 3], a[..., :3]
    biru = rgb[..., 2] > rgb[..., 0] * 1.25
    jejak = (al >= 45) & (al < 215) & biru                                  # jejak tebasan tetap tembus pandang
    solid = (al >= 160) & ~jejak                                            # bayang lembut di tepi dibuang

    # pertajam supaya rusuk, ruas, dan sendi terpisah tegas setelah warnanya diratakan
    bobot = sum(_geser(solid * 1.0, dy, dx) for dy in (-1, 0, 1) for dx in (-1, 0, 1))
    rata = sum(_geser(rgb * solid[..., None], dy, dx) for dy in (-1, 0, 1) for dx in (-1, 0, 1)) / np.maximum(bobot, 1)[..., None]
    rgb = np.where(solid[..., None], np.clip(rgb + 0.45 * (rgb - rata), 0, 255), rgb)
    jarak = (((rgb[..., None, :] - PALET) * (0.55, 0.77, 0.45)) ** 2).sum(-1)
    baja = rgb[..., 2] > rgb[..., 0] * 1.04                                 # warna dingin (mata kapak) tetap baja
    sisi_baja = (PALET[:, 2] > PALET[:, 0] * 1.1)
    idx = np.where(baja[..., None] != sisi_baja, jarak + 1e7, jarak).argmin(-1)

    # buang bintik: piksel yang warnanya sendirian ikut warna mayoritas tetangganya
    tetangga = [(dy, dx) for dy in (-1, 0, 1) for dx in (-1, 0, 1) if dy or dx]
    nl = np.array([np.where(_geser(solid, dy, dx), _geser(idx, dy, dx), -1) for dy, dx in tetangga])
    jumlah = np.array([(nl == t).sum(0) for t in range(len(PALET))])
    idx = np.where(solid & ((nl == idx).sum(0) == 0) & (jumlah.max(0) >= 3), jumlah.argmax(0), idx)
    warna = PALET[idx]

    out = np.zeros(a.shape, np.uint8)
    out[solid, :3] = warna[solid]
    out[solid, 3] = 255
    out[jejak, :3] = warna[jejak]
    out[jejak, 3] = 150
    tepi = ~solid & ~jejak & (al >= 40) & (_geser(solid, 1, 0) | _geser(solid, -1, 0) | _geser(solid, 0, 1) | _geser(solid, 0, -1))
    out[tepi] = GARIS + (255,)
    bara = (a[..., :3] == np.array(mata)).all(-1) & (al == 255)             # mata tidak boleh berubah
    out[bara] = tuple(mata) + (255,)
    return Image.fromarray(out, "RGBA")


# ------------------------------------------------------------------ pose diam & jalan: kaki & tangan bebas lurus
KAKI = 38.4          # panjang paha + tulang kering (lurus penuh)
LENGAN = 43.9        # panjang lengan atas + bawah (lurus penuh)


def pinggul(z):
    """Tinggi pinggul supaya kaki yang menapak sejauh z dari badan tetap lurus."""
    return 7 + math.sqrt(KAKI ** 2 - 1 - z * z) - 41


def gantung(side, ayun=0.0, panjang=LENGAN):
    """Posisi tangan menggantung dari bahu; ayun (radian) ke depan / belakang."""
    d = G.nz((0.13 * side, -math.cos(ayun), 0.04 + math.sin(ayun)))
    return tuple(V3(24.5 * side, 76, -0.5) + d * panjang)


# Jalan 6 frame, berat & reot: 0 kaki kanan menghantam (ditahan), 1 kaki kiri terangkat, 2 kaki kiri di puncak,
# 3 kaki kiri menghantam (ditahan), 4-5 gantian kaki kanan. Lama tiap frame & jarak maju: SkullJuggernaut.java.
TAPAK = ((14, 0), (6, 0), (-4, 0), (-14, 0), (-9, 11), (7, 13))   # kaki kanan: (z, angkat); kiri = geser 3 frame
# Kalau z kaki tumpu (frame 0-3) diubah, WALK_STEP di SkullJuggernaut.java harus ikut (selisih z x SKALA).


def langkah(i):
    k, sisi = i % 3, 1 if i < 3 else -1            # sisi 1 = kaki kanan yang menumpu
    (zr, yr), (zl, yl) = TAPAK[i], TAPAK[(i + 3) % 6]
    hip = (pinggul(14) - 3.0, pinggul(6) - 1.0, pinggul(4) - 0.3)[k]     # ambruk saat mendarat, naik saat melangkah
    r = tuple(V3(*G.REST_HAND) + V3(0, (-3.0, -0.8, 1.2)[k], -1.5 * sisi))
    ayun = (0.22, 0.34, 0.08, -0.22, -0.34, -0.08)[i]                    # lengan bebas telat mengikuti kaki
    l = gantung(1, ayun, LENGAN - (2.8, 0.8, 0.4)[k])
    kw = dict(hip=hip, up=(-1.8, -0.4, 0.6)[k], lean=(0.14, 0.08, 0.04)[k],
              twist=sisi * (0.08, 0.02, -0.05)[k], roll=sisi * (0.025, 0.085, 0.055)[k],
              chin=(-0.17, -0.02, -0.07)[k],                             # kepala tersentak, memantul, lalu terkulai
              foot_r=(-11, yr, zr), foot_l=(11, yl, zl), sway=(0, 0))
    return r, l, kw


# ------------------------------------------------------------------ frame sisipan biar gerakannya mulus
TIK = 3                                              # lama tiap frame di game (SkullJuggernaut.FRAME_TICKS)
LANGKAH_PX = (5.44, 6.8, 6.8, 5.44, 6.8, 6.8)        # jarak maju antar pose kunci; total 38.08 px per 60 tick
def campur(k, t):
    """Catmull-Rom antara k[1] dan k[2] untuk angka / tuple / array bersarang; tipe lain ikut k[1]."""
    p0, a, b, p3 = k
    if isinstance(a, bool) or a is None or isinstance(a, str):
        return a
    if isinstance(a, (int, float, np.ndarray, np.floating, np.integer)):
        return 0.5 * (2 * a + (b - p0) * t + (2 * p0 - 5 * a + 4 * b - p3) * t * t + (3 * a - p0 - 3 * b + p3) * t ** 3)
    if not (len(p0) == len(a) == len(b) == len(p3)):
        return a
    return tuple(campur(q, t) for q in zip(p0, a, b, p3))


def lurus(a, b, t):
    if isinstance(a, bool) or a is None or isinstance(a, str):
        return a
    if isinstance(a, (int, float, np.ndarray, np.floating, np.integer)):
        return a + (b - a) * t
    if len(a) != len(b):
        return a
    return tuple(lurus(x, y, t) for x, y in zip(a, b))


def antara(kunci, i, t, putar, halus=True):
    """Satu pose di antara kunci[i] dan kunci[i+1]. Kaki selalu linear supaya telapak yang menapak gak meluncur."""
    n = len(kunci)
    idx = [(i + d) % n if putar else min(max(i + d, 0), n - 1) for d in (-1, 0, 1, 2)]
    q = [kunci[j] for j in idx]
    out = dict(q[1])
    for key in set(q[1]) | set(q[2]):
        nol = (0.0, 0.0) if key == "skirt" else 0.0
        v = [p.get(key, q[1].get(key, nol)) for p in q]
        if key not in q[1] and not isinstance(q[2][key], (int, float)):
            continue
        if key in ("foot_l", "foot_r") or not halus:
            out[key] = lurus(v[1], v[2], t)
        else:
            out[key] = campur(v, t)
    if out.get("axe") is not None:                   # gagang tetap nempel di tangan
        _, u, b = out["axe"]
        u = G.nz(u)
        out["axe"] = (tuple(V3(*out["hand_r"]) + u * 13), tuple(u), tuple(b))
    if "edge" in out:
        (tw, ln, uw), frames = out["edge"]
        out["edge"] = ((tw, ln, G.nz(uw)), frames)
    return out


def jalan(kunci):
    """20 frame: lama tiap pose kunci sebanding jarak majunya, jadi kecepatannya rata (gak nyendat)."""
    waktu = np.cumsum((0,) + LANGKAH_PX) / sum(LANGKAH_PX) * 60
    out = []
    for tik in range(0, 60, TIK):
        k = int(np.searchsorted(waktu, tik, side="right")) - 1
        out.append(antara(kunci, k, (tik - waktu[k]) / (waktu[k + 1] - waktu[k]), True))
    return out


def poses_tengkorak(asli):
    def diam_jalan(anim):
        if anim == "attack":                  # persis pose skill 3 Juggernaut (Hantaman Bumi), 8 frame
            return asli("smash")
        if anim == "idle":
            k = kunci_diam_jalan(anim)
            return [antara(k, i // 2, (i % 2) / 2, True) for i in range(8)]
        if anim == "walk":
            return jalan(kunci_diam_jalan(anim))
        return asli(anim)

    def kunci_diam_jalan(anim):
        if anim not in ("idle", "walk"):
            return asli(anim)
        out = []
        for i in range(4 if anim == "idle" else 6):
            if anim == "idle":
                napas = (0.0, 0.3, 0.6, 0.3)[i]
                r, l = G.REST_HAND, gantung(1)                                     # tangan kapak: pegangan biasa
                kw = dict(hip=pinggul(0), up=napas, lean=0.0, foot_l=(11, 0, 0), foot_r=(-11, 0, 0), sway=(0, 0))
            else:
                r, l, kw = langkah(i)
            out.append(G.pose(hand_r=r, hand_l=l, hand_r_empty=r, axe=G.carry(r, G.REST_U, G.REST_B), **kw))
        return out

    return diam_jalan


def pasang(modul):
    """Ganti bagian badan + renderer di modul generator yang diberikan."""
    global G
    G = modul
    for nama in ALBEDO:
        if nama not in G.M:
            G.M[nama] = len(G.MATS)
            G.MATS.append(nama)
    G.SCALE, G.STEP = SKALA, 0.3
    G.arm, G.leg, G.skirt, G.torso, G.mantle, G.head = arm, leg, rok, torso, mantle, head
    G.FACE_PTS, G.render = MATA, render
    G.pixelize = lambda img: img                  # sheet walk tengkorak sudah pixel art sendiri
    G.poses = poses_tengkorak(G.poses)
    G.build = miring(G.build)


def miring(build):
    """Pose dengan "roll": badan atas (rusuk, bahu, kepala, lengan, kapak, mata) doyong ke samping; kaki tetap."""
    def hasil(p, armed, d):
        roll = p.get("roll", 0.0)
        if not roll:
            return build(p, armed, d)
        rot = G.rot
        G.rot = lambda axis, a: rot("z", roll) @ rot(axis, a) if axis == "y" else rot(axis, a)
        try:
            return build(p, armed, d)
        finally:
            G.rot = rot

    return hasil


if __name__ == "__main__":
    here = os.path.dirname(os.path.abspath(__file__))
    sys.path.insert(0, here)
    import generate_juggernaut
    pasang(generate_juggernaut)
    args = sys.argv[1:]
    merah = "merah" in args                              # versi mata merah: sama persis, cuma warna mata beda
    if merah:
        args.remove("merah")
        G.EYE = (255, 45, 30)
    dest = os.path.join(here, "..", "src", "Aset", "SkullJuggernaut" + ("Red" if merah else ""))
    os.makedirs(dest, exist_ok=True)
    for anim in args or ("idle", "walk", "attack", "death"):
        G.sheet(anim, True).save(os.path.join(dest, anim + ".png"), optimize=True)
        print(anim, "ok", flush=True)
