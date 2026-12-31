#!/usr/bin/env python3
"""
Generator sprite Juggernaut. Butuh numpy + pillow.
    python3 tools/generate_juggernaut.py            -> tulis src/Aset/Juggernaut/*.png
Cara kerja: badan disusun dari bentuk 3D (titik permukaan), dirender 4 arah dengan lampu tetap dari kiri-atas,
dibulatkan ke ramp warna pixel art, lalu diberi garis tepi. Jadi anatomi di 4 arah & semua frame pasti konsisten.
Koordinat model (piksel): +X = sisi KIRI karakter, +Y = atas, +Z = depan. Telapak kaki di Y = 0.
Sheet: baris = arah (0 depan, 1 belakang, 2 kiri, 3 kanan), kolom = frame.
"""
import math, os, sys
import numpy as np
from PIL import Image, ImageDraw

W = H = 192
FX, FY = 96, 156                       # titik kaki di dalam frame
PITCH = math.radians(15)               # kamera agak dari atas
STEP = 0.42
SCALE = 0.68                           # skala model: Juggernaut diperkecil (1.0 = ukuran lama, tinggi badan 114 px)
PIX = 2                                # 1 piksel sprite = PIX x PIX piksel layar (makin besar makin kasar / "pixel")
K = SCALE / PIX                        # satuan model -> piksel kanvas render
RW, RH = W // PIX, H // PIX            # kanvas render; hasilnya diperbesar PIX kali (nearest) jadi frame 192x192
RFX, RFY = FX // PIX, FY // PIX        # titik kaki di kanvas render
TONE = np.array([1, 3, 4])               # cuma 3 tingkat warna per bahan: gelap / dasar / terang (sebelumnya 6 tingkat)
TONE_CUT = (0.34, 0.74)                  # batas terang -> gelap | dasar | terang (dasar paling luas, jadi warnanya lebih rata)
DETAIL = 0.0                             # tekstur halus (bulu, serat rambut, jahitan): 0 = hilang, 1 = seperti dulu
SHADOW = 0.035                           # kekuatan bayangan sentuh antar bagian (dulu 0.075)
LINE_Z = 6.0 * K                       # selisih kedalaman yang dianggap garis dalam
EYE = (0x7F, 0xE8, 0xFF)               # warna penanda mata (dipakai JuggernautLook buat mata merah / berapi)

RAMPS = {
    "skin":   "3a1c1c 6b372b 9a563d c27a54 de9f74 f2c597",
    "hair":   "4a2c10 7c4f16 ae7a22 d8a738 f0cb60 fde79c",
    "beard":  "33190a 5a2d0e 834716 ab6a24 cb8c38 e6ae5a",
    "leather":"1b0e0a 341b10 53301a 72431f 94602e b98448",
    "strap":  "100b0b 211614 332420 49342a 614739 7d604c",
    "fur":    "1d1613 3a2d25 5a483a 7f6a54 a58f72 cdb999",
    "wool":   "101218 1c2029 2b303d 3c4354 515a6e 6a7489",
    "steel":  "161922 30364a 535b72 7e879d b0b9ca e8eef7",
    "bronze": "2a1505 58310e 895419 bb8228 e2b146 fbe28e",
    "wood":   "1d1008 372011 55341a 734827 925e37 b07b4a",
    "woad":   "0e182c 1a2c4c 27446c 355e8e 4779ac 6697c2",
    "war":    "280809 4b100f 721a15 97281d bc3b2a da5a3e",
    "mouth":  "140607 22090a 33100f 481816 5e221d 753028",
}
MATS = list(RAMPS)
M = {k: i for i, k in enumerate(MATS)}
PAL = np.array([[[int(c[i:i + 2], 16) for i in (0, 2, 4)] for c in RAMPS[k].split()] for k in MATS], dtype=np.uint8)


def v(*a):
    return np.array(a, dtype=float)


def nz(a):
    a = np.asarray(a, dtype=float)
    return a / (np.linalg.norm(a) + 1e-9)


def vnoise(p, scale, seed):
    """Value noise 3D yang halus, stabil di koordinat lokal bagian (jadi teksturnya nggak kedip waktu animasi)."""
    q = p / scale
    i = np.floor(q).astype(np.int64)
    f = q - i
    f = f * f * (3 - 2 * f)
    out = 0
    for dx in (0, 1):
        for dy in (0, 1):
            for dz in (0, 1):
                h = ((i[:, 0] + dx) * 374761393 + (i[:, 1] + dy) * 668265263 + (i[:, 2] + dz) * 1274126177 + seed * 9973) & 0x7fffffff
                h = ((h ^ (h >> 13)) * 1103515245) & 0x7fffffff
                w = (f[:, 0] if dx else 1 - f[:, 0]) * (f[:, 1] if dy else 1 - f[:, 1]) * (f[:, 2] if dz else 1 - f[:, 2])
                out = out + w * ((h >> 8) % 1000) / 999.0
    return out


class Cloud:
    def __init__(self):
        self.P, self.N, self.Mt, self.T = [], [], [], []

    def add(self, p, n, mat, tone=0.0):
        k = len(p)
        if k == 0:
            return
        self.P.append(p)
        self.N.append(n)
        self.Mt.append(mat if isinstance(mat, np.ndarray) else np.full(k, M[mat]))
        self.T.append(tone if isinstance(tone, np.ndarray) else np.full(k, float(tone)))

    def merge(self, other, R=None, t=None):
        for p, n, m, tn in zip(other.P, other.N, other.Mt, other.T):
            if R is not None:
                p, n = p @ R.T, n @ R.T
            if t is not None:
                p = p + t
            self.P.append(p)
            self.N.append(n)
            self.Mt.append(m)
            self.T.append(tn)


def noise_tone(local, amp, scale, seed):
    return (vnoise(local, scale, seed) - 0.5) * 2 * amp


def frame_from(axis):
    a = nz(axis)
    h = v(0, 0, 1) if abs(a[2]) < 0.9 else v(1, 0, 0)
    s = nz(np.cross(h, a))
    return s, a, nz(np.cross(s, a))


def ellipsoid(c, r, mat, pts, n=None, amp=0.05, scale=2.2, seed=1, paint=None, keep=None, R=None):
    r = v(*r)
    n = n or int(4 * math.pi * (((r[0] * r[1]) ** 1.6 + (r[0] * r[2]) ** 1.6 + (r[1] * r[2]) ** 1.6) / 3) ** (1 / 1.6) / STEP ** 2) + 60
    i = np.arange(n) + 0.5
    y = 1 - 2 * i / n
    ph = i * math.pi * (3 - 5 ** 0.5)
    q = np.sqrt(np.maximum(0, 1 - y * y))
    u = np.stack([q * np.cos(ph), y, q * np.sin(ph)], 1)
    local = u * r
    nor = u / r
    nor /= np.linalg.norm(nor, axis=1)[:, None]
    if R is not None:
        local, nor = local @ R.T, nor @ R.T
    p = local + c
    tone = noise_tone(u * r, amp, scale, seed)
    mats = np.full(n, M[mat])
    if paint:
        mats, tone = paint(u * r, p, nor, mats, tone)
    if keep is not None:
        k = keep(p)
        p, nor, mats, tone = p[k], nor[k], mats[k], tone[k]
    pts.add(p, nor, mats, tone)


def capsule(a, b, ra, rb, mat, pts, amp=0.05, scale=2.2, seed=1, paint=None, caps=True):
    a, b = v(*a), v(*b)
    L = np.linalg.norm(b - a)
    if L < 1e-3:
        return ellipsoid(a, (ra, ra, ra), mat, pts, amp=amp, seed=seed)
    s, ax, s2 = frame_from(b - a)
    rm = max(ra, rb)
    nt, na = max(2, int(L / STEP) + 1), max(8, int(2 * math.pi * rm / STEP) + 1)
    t = np.repeat(np.linspace(0, 1, nt), na)
    an = np.tile(np.linspace(0, 2 * math.pi, na, endpoint=False), nt)
    rad = ra + (rb - ra) * t
    radial = np.outer(np.cos(an), s) + np.outer(np.sin(an), s2)
    p = a + np.outer(t * L, ax) + radial * rad[:, None]
    local = np.stack([np.cos(an) * rad, t * L, np.sin(an) * rad], 1)
    tone = noise_tone(local, amp, scale, seed)
    mats = np.full(len(p), M[mat])
    if paint:
        mats, tone = paint(local, t, mats, tone)
    pts.add(p, radial, mats, tone)
    if caps:
        for c, r, tt in ((a, ra, 0.0), (b, rb, 1.0)):
            cl = Cloud()
            ellipsoid(c, (r, r, r), mat, cl, amp=amp, scale=scale, seed=seed)
            if paint:                                  # ujung ikut warna badannya
                m2, t2 = paint(cl.P[0] - c + v(0, tt * L, 0), np.full(len(cl.P[0]), tt), cl.Mt[0].copy(), cl.T[0].copy())
                cl.Mt[0], cl.T[0] = m2, t2
            pts.merge(cl)


def loft(sec, mat, pts, amp=0.05, scale=2.4, seed=3, paint=None):
    """Tabung berpenampang elips; sec = [(y, rx, rz, cz)]."""
    sec = np.array(sec, dtype=float)
    ys = np.arange(sec[0, 0], sec[-1, 0] + 1e-6, STEP)
    rx, rz, cz = (np.interp(ys, sec[:, 0], sec[:, k]) for k in (1, 2, 3))
    na = int(2 * math.pi * max(sec[:, 1].max(), sec[:, 2].max()) / STEP) + 1
    an = np.tile(np.linspace(-math.pi, math.pi, na, endpoint=False), len(ys))
    ys2 = np.repeat(ys, na)
    rx2, rz2, cz2 = np.repeat(rx, na), np.repeat(rz, na), np.repeat(cz, na)
    sx, sz = np.sin(an), np.cos(an)
    p = np.stack([sx * rx2, ys2, sz * rz2 + cz2], 1)
    slope = np.repeat(np.gradient((rx + rz) / 2, STEP), na)
    nor = np.stack([sx / rx2, -slope / ((rx2 + rz2) / 2), sz / rz2], 1)
    nor /= np.linalg.norm(nor, axis=1)[:, None]
    tone = noise_tone(p, amp, scale, seed)
    mats = np.full(len(p), M[mat])
    if paint:
        mats, tone = paint(p, an, mats, tone)
    pts.add(p, nor, mats, tone)


def strand(path, r0, r1, mat, pts, tone=0.0, seed=5):
    path = [v(*q) for q in path]
    n = len(path) - 1
    for i in range(n):
        capsule(path[i], path[i + 1], r0 + (r1 - r0) * i / n, r0 + (r1 - r0) * (i + 1) / n, mat, pts,
                amp=0.09, scale=1.4, seed=seed, caps=(i == n - 1 or i == 0))
        pts.T[-1] = pts.T[-1] + tone


def bez(a, b, c, n=5):
    a, b, c = v(*a), v(*b), v(*c)
    return [a * (1 - t) ** 2 + b * 2 * t * (1 - t) + c * t * t for t in np.linspace(0, 1, n)]


def set_mat(mats, mask, name):
    mats[mask] = M[name]
    return mats


# ------------------------------------------------------------------ bagian badan (pose istirahat)

def torso_paint(p, an, mats, tone):
    x, y, z = p[:, 0], p[:, 1], p[:, 2]
    front = z > 0
    # lapisan kulit kasar berundak di perut
    band = ((y - 49) % 6.5 < 1.1) & (y < 66)
    tone = tone - 0.2 * band + 0.1 * (((y - 49) % 6.5 > 5.2) & (y < 66))
    # jahitan samping depan
    seam = front & (np.abs(np.abs(x) - 11) < 0.7) & (y < 72)
    tone = np.where(seam, -0.25, tone)
    mats = set_mat(mats, seam & (((y * 1.0) % 3) < 1.1), "bronze")
    # dada terbuka berbentuk V
    vee = front & (y > 62) & (np.abs(x) < (y - 62) * 0.5)
    mats = set_mat(mats, vee, "skin")
    tone = np.where(vee, -0.04 - 0.22 * (np.abs(x) < 0.9) - 0.18 * ((y > 66) & (y < 68)), tone)
    lace = front & (y > 56) & (y <= 63) & (np.abs(np.abs(x) - np.abs(((y - 56) % 4) - 2)) < 0.7)
    mats = set_mat(mats, lace, "strap")
    edge = front & (y > 62) & (np.abs(np.abs(x) - (y - 62) * 0.5) < 1.3)
    mats = set_mat(mats, edge, "strap")
    # sabuk silang di dada & punggung
    d = (y - 62) - np.where(front, 1.0, -1.0) * x * 0.95
    cross = (np.abs(d) < 2.6) & (y > 48)
    mats = set_mat(mats, cross, "strap")
    tone = np.where(cross, 0.04 + 0.2 * (np.abs(d) > 1.9), tone)
    mats = set_mat(mats, cross & (np.abs(d) < 1.0) & (((x + 40) % 6) < 1.6), "bronze")
    return mats, tone


def belt_paint(p, an, mats, tone):
    y = p[:, 1]
    tone = tone + 0.22 * (y > 49.2) - 0.18 * (y < 43.6)
    stud = (np.abs(y - 46.5) < 1.1) & ((np.abs(an) * 14) % 5 < 1.7)
    mats = set_mat(mats, stud, "bronze")
    return mats, tone


def buckle_paint(lp, p, nor, mats, tone):
    r = np.hypot(lp[:, 0], lp[:, 1])
    ang = np.arctan2(lp[:, 1], lp[:, 0])
    tone = tone - 0.35 * ((r > 4.6) & (r < 5.8)) + 0.22 * (r > 6.4) + 0.3 * (r < 2.2)
    tone = tone - 0.3 * ((r > 2.6) & (r < 4.4) & (np.cos(ang * 6) > 0.4))
    return mats, tone


def arm_paint(tattoo_side):
    def f(lp, t, mats, tone):
        an = np.arctan2(lp[:, 2], lp[:, 0])
        z = np.abs(((an * 2.4) % 2) - 1)
        band = (np.abs(t - 0.5 - 0.09 * z) < 0.045) | (np.abs(t - 0.68 - 0.09 * z) < 0.03)
        if tattoo_side:
            band |= (t > 0.2) & (t < 0.42) & (np.cos(an * 3 + t * 14) > 0.55)
        mats = set_mat(mats, band, "woad")
        return mats, tone
    return f


def bracer_paint(lp, t, mats, tone):
    band = (np.abs(t - 0.08) < 0.07) | (np.abs(t - 0.5) < 0.05) | (np.abs(t - 0.93) < 0.07)
    mats = set_mat(mats, band, "bronze")
    an = np.arctan2(lp[:, 2], lp[:, 0])
    tone = tone - 0.2 * ((~band) & (np.abs(((t * 7 + an) % 1.6) - 0.8) < 0.18))
    return mats, tone


def boot_paint(lp, t, mats, tone):
    an = np.arctan2(lp[:, 2], lp[:, 0])
    lace = (np.abs((t * 4 + an / math.pi) % 1 - 0.5) < 0.09) | (np.abs((t * 4 - an / math.pi) % 1 - 0.5) < 0.09)
    mats = set_mat(mats, lace, "leather")
    return mats, tone


def ik(root, target, a, b, pole):
    root, target = v(*root), v(*target)
    d = target - root
    L = min(max(np.linalg.norm(d), abs(a - b) + 0.1), a + b - 0.05)
    u = nz(d)
    cos = (a * a + L * L - b * b) / (2 * a * L)
    perp = nz(v(*pole) - u * np.dot(v(*pole), u))
    mid = root + u * a * cos + perp * a * math.sqrt(max(0, 1 - cos * cos))
    return mid, root + u * L


def arm(pts, side, target, elbow=None):
    sh = v(24.5 * side, 76, -0.5)
    if elbow is None:
        el, hand = ik(sh, target, 23, 21, (0.8 * side, -0.15, -0.65))
    else:                                               # siku ditentukan pose (lari): nggak dicari pakai IK
        el, hand = v(*elbow), v(*target)
    up, fo = nz(el - sh), nz(hand - el)
    capsule(v(16 * side, 77, -1), sh, 9, 9.5, "skin", pts, amp=0.035, seed=11)
    ellipsoid(sh + up * 2, (10.3, 10.3, 10.3), "skin", pts, amp=0.035, seed=12)         # deltoid
    capsule(sh, el, 9, 6.8, "skin", pts, amp=0.035, seed=13, paint=arm_paint(side > 0))
    ellipsoid(sh + (el - sh) * 0.55 + v(0, 0, 2.6), (7.1, 7.1, 7.1), "skin", pts, amp=0.035, seed=14)   # bisep
    capsule(el, hand, 7.4, 4.8, "skin", pts, amp=0.035, seed=15)
    ellipsoid(el + fo * 5, (7.5, 7.5, 7.5), "skin", pts, amp=0.035, seed=16)                  # otot lengan bawah
    capsule(el + fo * 8.5, hand - fo * 2.5, 8.2, 6.4, "leather", pts, seed=17, paint=bracer_paint, caps=False)
    ellipsoid(hand + fo * 2.5, (5.8, 6.0, 5.8), "skin", pts, amp=0.06, scale=1.8, seed=18)   # kepalan
    return hand + fo * 2.5


def slab(pts, lo, hi, mat):
    """Balok: sisi-sisinya rata, dipakai buat sol sepatu yang lurus."""
    for ax in range(3):
        i, j = [k for k in range(3) if k != ax]
        gi, gj = np.meshgrid(np.arange(lo[i], hi[i] + 1e-6, STEP), np.arange(lo[j], hi[j] + 1e-6, STEP))
        for face, sign in ((lo[ax], -1.0), (hi[ax], 1.0)):
            q = np.zeros((gi.size, 3))
            q[:, i], q[:, j], q[:, ax] = gi.ravel(), gj.ravel(), face
            n = np.zeros_like(q)
            n[:, ax] = sign
            pts.add(q, n, mat)


def leg(pts, side, hip, foot, flat=False):
    root = v(10 * side, hip, 0)
    ankle = v(*foot) + v(0, 7, 0)
    knee, ankle = ik(root, ankle, 19, 19.5, (0.25 * side, 0, 1))
    capsule(root, knee, 10, 7.4, "wool", pts, amp=0.08, seed=21)
    capsule(knee, ankle, 7.2, 5.6, "wool", pts, amp=0.08, seed=22)
    mid = knee + (ankle - knee) * 0.35
    capsule(mid, ankle, 8, 6.6, "strap", pts, seed=23, paint=boot_paint, caps=False)
    if flat:                                                                            # sepatu bersol rata dan lurus
        base = ankle[1] - 7.5
        ellipsoid(ankle + v(0, -2.6, 3.4), (6.6, 5, 8.8), "strap", pts, seed=24, keep=lambda q: q[:, 1] > base + 1.5)
        slab(pts, ankle + v(-6.6, -7.5, -5.0), ankle + v(6.6, -4.0, 12.5), "strap")
    else:
        ellipsoid(ankle + v(0, -2.6, 3.4), (7, 5, 9.6), "strap", pts, seed=24)          # sepatu
    rng = np.random.RandomState(40 + side)
    for k in range(34):                                                                 # bulu di mulut sepatu
        an = rng.rand() * 2 * math.pi
        base = mid + v(math.sin(an) * 7.6, rng.rand() * 2 - 0.5, math.cos(an) * 7.6)
        strand([base, base + v(math.sin(an) * 2.2, -3.2 - rng.rand() * 2, math.cos(an) * 2.2)], 2.1, 0.8, "fur", pts,
               tone=rng.rand() * 0.34 - 0.15, seed=25)


def skirt(pts, swing_l, swing_r, lunge=0.0):
    rng = np.random.RandomState(7)
    for k in range(12):
        an = -math.pi + (k + 0.5) * math.pi / 6
        sx, sz = math.sin(an), math.cos(an)
        sw = (swing_l if sx > 0 else swing_r) * abs(sx) * 0.9 + 0
        push = (swing_l if sx > 0 else swing_r) * max(0, sz)
        top = v(sx * 15.6, 43, sz * 14)
        bot = v(sx * (19.5 + 0.0 * sw), 31 + (k % 2) * 2.5, sz * 17 + push * 0.8)
        bot = bot + v(0, lunge * (0.6 + 0.3 * abs(sz)), lunge * sz * 0.15)   # kuda-kuda lebar: lidah rok tersingkap ikut paha
        side = nz(v(sz, 0, -sx))
        mat = "leather" if k % 2 else "strap"
        for j in np.linspace(-3.2, 3.2, 9):
            capsule(top + side * j * 0.8, bot + side * j + v(0, abs(j) * 0.55, 0), 1.3, 1.5, mat, pts,
                    amp=0.07, seed=30 + k, caps=False)
        ellipsoid(bot + v(sx * 1.4, 3, sz * 1.4), (1.5, 1.5, 1.5), "bronze", pts)
    for j in range(-6, 7):                                                              # lidah bulu di depan
        base = v(j * 0.9, 41, 15.4)
        strand([base, v(j * 1.15, 30 + abs(j) * 0.5 + rng.rand() * 3, 18 + max(swing_l, swing_r) * 0.6)], 1.9, 0.6, "fur", pts,
               tone=rng.rand() * 0.3 - 0.12, seed=33)


def torso(pts):
    loft([(40, 15, 12.5, 0), (49, 15.4, 13.6, 0.5), (57, 17.5, 15, 0.8), (66, 22.5, 17.4, 0.8), (73, 24.5, 18, 0.4),
          (79, 22.5, 15, -1), (84, 13, 11, -0.5), (86, 8, 7, 0)], "leather", pts, amp=0.11, paint=torso_paint)
    for s in (-1, 1):                                                                   # otot dada di celah V
        ellipsoid(v(4.8 * s, 71.5, 15.4), (5.2, 4.2, 3.6), "skin", pts, amp=0.03,
                  keep=lambda p: (np.abs(p[:, 0]) < (p[:, 1] - 62) * 0.5) & (p[:, 2] > 14))
    loft([(42, 16.6, 14.6, 0.3), (51, 16.6, 15.4, 0.6)], "strap", pts, amp=0.06, seed=4, paint=belt_paint)
    ellipsoid(v(0, 46.5, 15.8), (8, 7.4, 3), "bronze", pts, amp=0.05, paint=buckle_paint)
    capsule((-14, 46, 8.5), (-15.5, 38, 9), 4.4, 5, "leather", pts, seed=34)            # kantong
    ellipsoid(v(-14.8, 42.5, 13.8), (1.3, 1.3, 1.3), "bronze", pts)


def mantle(pts):
    rng = np.random.RandomState(3)
    blobs = [((19.5, 82.5, -2), (10.5, 6.5, 13)), ((-19.5, 82.5, -2), (10.5, 6.5, 13)),
             ((0, 82, -9), (20, 8, 6.5)), ((10, 83, -6), (10, 6, 8)), ((-10, 83, -6), (10, 6, 8)),
             ((0, 74, -12), (15, 9, 4))]
    for c, r in blobs:
        ellipsoid(v(*c), r, "fur", pts, amp=0.22, scale=2.0, seed=8)
    for c, r in blobs:
        c, r = v(*c), v(*r)
        for k in range(int(r[0] * r[2] * 0.6) + 14):
            u = nz(rng.randn(3))
            u[1] = abs(u[1]) * 0.8 - 0.25
            base = c + u * r
            if base[2] > 6 and abs(base[0]) < 13:
                continue
            d = nz(nz(u * r) * 0.6 + v(0, -1.0, -0.15))
            strand([base, base + d * (3.5 + rng.rand() * 3.5)], 1.9, 0.55, "fur", pts, tone=rng.rand() * 0.46 - 0.2, seed=9)
    for s in (-1, 1):                                                                   # bros bulat penahan bulu
        ellipsoid(v(14.5 * s, 79, 13.4), (3.8, 3.8, 2.4), "bronze", pts, paint=lambda lp, p, n, m, t: (m, t - 0.35 * (np.abs(np.hypot(lp[:, 0], lp[:, 1]) - 2.1) < 0.6)))
    for i in range(13):                                                                 # rantai antar bros
        x = -12 + i * 2.0
        ellipsoid(v(x, 76 - 3.0 * (1 - (x / 12) ** 2), 18), (1.15, 1.15, 1.15), "bronze", pts)


HEAD_OFF = (0, 1.5, 4.0)


def flowing(path, flow, k, side):
    """Rambut lentur: akar diam, makin ke ujung makin terbawa angin; gelombangnya merambat telat dari akar ke ujung."""
    if not flow:
        return path
    th, amp = flow                                  # th = fase siklus langkah, amp = 1 lari, lebih kecil waktu jalan
    out, n = [], len(path) - 1
    lock = int(k // 8)                              # helai dikelompokkan jadi gerai; tiap gerai punya ayunan sendiri
    for i, q in enumerate(path):
        t = i / n
        wave = math.sin(2 * th - 4.6 * t + 1.9 * lock)                    # dua pantulan per siklus, ikut naik turun badan
        swing = math.sin(th - 3.4 * t + 1.3 * lock)
        out.append(q + amp * v(side * 9 * t * t + 6.5 * swing * t ** 1.3,
                               13 * t * t + 2.5 * (lock % 3 - 1) * t * t * 2 + 8.5 * wave * t ** 1.4,
                               -13 * t ** 1.5 - 5 * wave * t))
    return out


def head(out, sway, roar, chin=0.0, flow=None):
    capsule((0, 80, -0.5), (0, 92.5, 5.0), 8.2, 7.2, "skin", out, amp=0.03, seed=50)
    pts = Cloud()
    band = Cloud()
    def face_paint(lp, p, nor, mats, tone):
        x, y, z = lp[:, 0], lp[:, 1], lp[:, 2]
        war = (z > 3) & (np.abs(y - 0.8 - 0.06 * np.abs(x)) < 1.9)                      # cat perang melintang di mata
        mats = set_mat(mats, war, "war")
        claw = (z > 3) & (np.abs(x - 4.6 + y * 0.25) < 0.75) & (y < 0) & (y > -6)
        mats = set_mat(mats, claw, "war")
        return mats, tone + 0.06 * (y > 4)
    ellipsoid(v(0, 95, 1.4), (9.2, 10.8, 9.4), "skin", pts, amp=0.025, paint=face_paint)
    ellipsoid(v(0, 90.5, 4), (8.4, 5.4, 7.4), "skin", pts, amp=0.02)                    # rahang
    for s in (-1, 1):
        ellipsoid(v(9.2 * s, 94.5, 0.5), (1.8, 3, 2), "skin", pts, amp=0.02)
        capsule((1.4 * s, 97.3, 11), (6.8 * s, 98.4, 8.6), 1.25, 0.8, "beard", pts, amp=0.1, seed=51)   # alis tebal
    capsule((0, 96.4, 10.2), (0, 92.8, 13.4), 1.3, 2.3, "skin", pts, amp=0.02, seed=52)  # hidung
    for i in range(40):                                                                 # ikat kepala kulit
        a, b = (2 * math.pi * k / 40 for k in (i, i + 1))
        capsule((math.sin(a) * 9.7, 101.0 + 0.9 * math.cos(a), 1.4 + math.cos(a) * 9.6), (math.sin(b) * 9.7, 101.0 + 0.9 * math.cos(b), 1.4 + math.cos(b) * 9.6),
                1.1, 1.1, "strap", band, caps=False)
    ellipsoid(v(0, 101.9, 11.5), (1.7, 1.7, 1.2), "bronze", band)
    # ---- janggut tebal
    if roar:
        ellipsoid(v(0, 87.6, 10.4), (3.8, 2.8, 2.6), "mouth", pts, amp=0.02)
    drop = 2.4 if roar else 0.0
    ellipsoid(v(0, 84.5 - drop, 9), (10.2, 7.2, 6.6), "beard", pts, amp=0.2, scale=1.7, seed=53)
    for s in (-1, 1):
        ellipsoid(v(7.0 * s, 87.6, 5.4), (3.4, 4.4, 4.8), "beard", pts, amp=0.18, scale=1.6, seed=54)
    rng = np.random.RandomState(11)
    for k in range(34):
        a = -1.25 + 2.5 * k / 33
        base = v(math.sin(a) * 9.6, 87.5 - math.cos(a) * 3 - drop, 4 + math.cos(a) * 8)
        ln = 8 + 9 * math.cos(a) + rng.rand() * 4
        end = v(base[0] * (1.05 + rng.rand() * 0.15) + sway[0] * 0.4, base[1] - ln, base[2] + 3.6 + rng.rand() * 1.8 + sway[1] * 0.3)
        mid = (base + end) / 2 + v(rng.rand() * 2 - 1, 0, 2.2)
        strand(bez(base, mid, end, 4), 2.0, 0.55, "beard", pts, tone=rng.rand() * 0.42 - 0.18, seed=55)
    for s in (-1, 1):                                                                   # kumis
        strand(bez((0.8 * s, 90.6, 12.4), (6.5 * s, 90.5, 12.4), (9.6 * s, 82.5 - drop, 11), 5), 2.2, 0.7, "beard", pts, tone=0.1, seed=56)
        # kepang janggut + cincin perunggu
        for i in range(9):
            t = i / 8
            c = v((3.8 + 1.4 * t) * s + (0.9 if i % 2 else -0.9) + sway[0] * t, 82 - 18 * t - drop, 14.6 + 2.2 * math.sin(t * 2.5) + sway[1] * t)
            ellipsoid(c, (2.6 - 0.9 * t, 2.0, 2.3 - 0.8 * t), "beard", pts, amp=0.08, seed=57)
        end = v(5.2 * s + sway[0], 63 - drop, 15.8 + sway[1])
        ellipsoid(end, (2.2, 1.5, 2.2), "bronze", pts)
        for k in range(3):
            strand([end, end + v((k - 1) * 1.6, -4.6, 0)], 1.2, 0.4, "beard", pts, tone=0.1, seed=58)
    # ---- rambut pirang panjang
    ellipsoid(v(0, 98.2, 0.4), (10.4, 9.6, 10.6), "hair", pts, amp=0.14, scale=1.5, seed=60,
              keep=lambda p: ~((p[:, 2] > -0.5) & (p[:, 1] < 102.8 - 0.05 * p[:, 0] ** 2 - 0.35 * np.minimum(p[:, 2], 4))))
    rng = np.random.RandomState(5)
    for k in range(46):                                                                 # helai belakang, sampai punggung
        a = math.pi * (0.5 + k / 45.0)                                                  # dari samping kiri lewat belakang ke kanan
        sx, sz = math.sin(a), math.cos(a)
        base = v(sx * 4.5, 105.6 + rng.rand() * 1.2, sz * 4.5)
        length = 34 + rng.rand() * 13 + 8 * max(0, -sz)
        mid = v(sx * (13 + rng.rand() * 2), 101, sz * 26)
        end = v(sx * (11 + rng.rand() * 7) + sway[0], 101 - length - rng.rand() * 7, sz * 21.5 - 1 + sway[1])
        path = bez(base, mid, end, 7)
        for i, q in enumerate(path):
            w = math.sin(i * 1.9 + k) * 0.9 * (i / 6)
            path[i] = q + v(w, 0, w * 0.5)
        strand(flowing(path, flow, k, sx), 1.8, 0.7, "hair", pts, tone=rng.rand() * 0.44 - 0.2, seed=61)
    for s in (-1, 1):                                                                   # helai depan di bahu
        for k in range(5):
            base = v(s * (2 + k * 1.1), 106.8 - k * 0.7, 2.0 - k * 1.6)
            mid = v(s * (12.5 + k * 0.6), 99 - k, -2.5 - k * 1.3)
            end = v(s * (13 + k * 1.9) + sway[0] * 0.7, 71 + rng.rand() * 7 - k, 8 - k * 1.6 + sway[1] * 0.7)
            strand(flowing(bez(base, mid, end, 6), flow, k * 3 + s, s * 0.6), 2.1, 0.6, "hair", pts, tone=rng.rand() * 0.4 - 0.12, seed=62)
    pts.merge(band, t=v(0, 0, 0))
    if chin:
        piv, up = v(0, 87, 0), v(0, 3.5 * chin, 1.5 * chin)               # leher memanjang: kepala keluar dari mantel bulu
        for k in range(len(pts.P)):
            p, n, m = pts.P[k], pts.N[k], pts.Mt[k]
            hair = (m == M["hair"]) & (p[:, 1] < 99)
            w = np.where(hair, 0.0, np.where(m == M["beard"], np.clip((p[:, 1] - 62) / 26.0, 0.0, 0.85), 1.0))
            a = chin * w
            c, sn = np.cos(a), np.sin(a)
            for q, o in ((p, piv), (n, v(0, 0, 0))):                       # +Z (muka) naik ke +Y
                y, z = q[:, 1] - o[1], q[:, 2].copy()
                r = q.copy()
                r[:, 1], r[:, 2] = c * y + sn * z + o[1], -sn * y + c * z
                if q is p:
                    pts.P[k] = r + up * np.where(hair, 0.4, 1.0)[:, None]
                else:
                    pts.N[k] = r
    out.merge(pts, t=v(*HEAD_OFF))


AXE_HEAD = [(-3.5, 2), (-8, 9), (-13.5, 14.5), (-8, 18), (-1, 19.5), (7, 18), (12.5, 14), (7, 9), (3.5, 2)]   # (sepanjang gagang, keluar)


def in_poly(x, y, poly):
    inside = np.zeros(len(x), bool)
    j = len(poly) - 1
    for i in range(len(poly)):
        xi, yi = poly[i]
        xj, yj = poly[j]
        cond = (yi > y) != (yj > y)
        inside ^= cond & (x < (xj - xi) * (y - yi) / (yj - yi + 1e-9) + xi)
        j = i
    return inside


def axe(pts, grip, u, b):
    grip, u = v(*grip), nz(u)
    b = nz(v(*b) - u * np.dot(v(*b), u))
    n = nz(np.cross(u, b))
    butt, top = grip - u * 17, grip + u * 45
    def wrap(lp, t, mats, tone):
        s = t * 62
        grip_band = ((s > 10) & (s < 25)) | ((s > 40) & (s < 45))
        mats = set_mat(mats, grip_band, "strap")
        return mats, tone + 0.25 * (grip_band & ((s % 3) < 1))
    capsule(butt, top, 2.3, 2.3, "wood", pts, amp=0.14, scale=1.6, seed=70, paint=wrap)
    ellipsoid(butt, (3.2, 3.2, 3.2), "bronze", pts)
    centre = grip + u * 37
    gu, gv = np.meshgrid(np.arange(-14, 13.5, STEP * 0.85), np.arange(1.5, 20, STEP * 0.85))
    gu, gv = gu.ravel(), gv.ravel()
    k = in_poly(gu, gv, AXE_HEAD)
    gu, gv = gu[k], gv[k]
    edge = gv > 14.8 - 0.035 * (gu + 0.5) ** 2 + 0.2
    rune = (np.abs(gv - 9) < 2.0) & (np.abs(gu) < 6) & (((gu + 20) % 3.4) < 1.1)
    for side in (1, -1):                                                                # dua mata kapak
        for face in (1, -1):
            p = centre + np.outer(gu, u) + np.outer(gv * side, b) + n * face * np.where(edge, 0.5, 1.6)[:, None]
            nor = np.tile(n * face, (len(gu), 1)) + np.outer(np.where(edge, 0.9 * side, 0), b) + np.outer(gu * 0.035, u)
            nor /= np.linalg.norm(nor, axis=1)[:, None]
            mats = np.full(len(gu), M["steel"])
            mats[rune] = M["bronze"]
            tone = noise_tone(np.stack([gu, gv * side, gu * 0], 1), 0.1, 2.6, 71) + 0.3 * edge - 0.08
            pts.add(p, nor, mats, tone)
    capsule(centre - u * 6, centre + u * 6, 3.6, 3.6, "bronze", pts, seed=72)
    capsule(top, top + u * 7, 2.2, 0.4, "steel", pts, seed=73)


# ------------------------------------------------------------------ pose & render

def rot(axis, a):
    c, s = math.cos(a), math.sin(a)
    if axis == "x":
        return np.array([[1, 0, 0], [0, c, -s], [0, s, c]])
    if axis == "y":
        return np.array([[c, 0, s], [0, 1, 0], [-s, 0, c]])
    return np.array([[c, -s, 0], [s, c, 0], [0, 0, 1]])


def carry(hand, u, b):
    """Pegang dekat ujung gagang (kayak gagang pedang): titik pegang kapak digeser 13 piksel ke arah mata."""
    return tuple(v(*hand) + nz(u) * 13), tuple(u), b


# diam / jalan: tangan kanan di depan dada, gagang menyilang di atas pundak, mata kapak di belakang pundak
REST_HAND, REST_U, REST_B = (-28, 62, 21), (-0.03, 0.76, -0.65), (0.8, 0.35, 0.45)
REST_EMPTY = (-32, 39, 5)            # kapak lagi terbang: lengan kanan menggantung biasa


def pose(**kw):
    p = dict(hip=0.0, lean=0.04, twist=0.0, up=0.0, foot_l=(12, 0, 5), foot_r=(-12, 0, -4), hand_l=(32, 39, 5),
             hand_r=REST_HAND, axe=carry(REST_HAND, REST_U, REST_B), sway=(0.0, 0.0), roar=False, skirt=(0.0, 0.0),
             fall=0.0, ground_axe=False, trail=None)
    p.update(kw)
    return p


def two_hand(G, u, plane):
    G, u = v(*G), nz(u)
    # mata kapak sengaja dimiringkan 45 derajat biar tetap kelihatan lebar dari depan maupun samping
    b = nz(np.cross(u, v(1, 0, 0))) + v(0.9, 0, 0) if plane == "v" else nz(np.cross(v(0, 1, 0), u)) + v(0, 0.95, 0)
    return dict(hand_r=tuple(G + u * 6 + v(-3, 0, 0)), hand_l=tuple(G - u * 7 + v(3, 0, 0)), axe=(tuple(G), tuple(u), tuple(b)))


def diagonal(tw, G, u, free, side):
    """Ayunan satu tangan buat tebasan diagonal. G dan u ditulis relatif arah hadap, jadi putaran badan dibatalkan dulu."""
    back = rot("y", -tw)
    G, u = back @ G, back @ nz(u)
    b = nz((u[1], -u[0], 0)) + v(0, 0, 0.6)
    hold = tuple(G + u * 4)
    right, left = (hold, free) if side > 0 else (free, hold)
    return dict(hand_r=right, hand_l=left, axe=(tuple(G), tuple(u), tuple(b)))


def swoosh(spec, t_of):
    """Titik jejak mata kapak (pasangan dalam-luar): kurva Bezier dari pose awal ke pose sekarang."""
    first, now, bend = spec

    def tip(key):
        tw, ln, hp, G, u = key[:5]
        back = rot("y", -tw)
        R, t = t_of(tw, ln, hp)
        return R @ (back @ (G + u * 49)) + t, R @ (back @ (G + u * 4)) + t

    ctrl = [tip(first)[0], *bend, tip(now)[0]]
    hand = tip(now)[1]
    pts = []
    for k in np.linspace(0, 1, 34):
        q = ctrl
        while len(q) > 1:
            q = [a + (b - a) * k for a, b in zip(q, q[1:])]
        pts.append((q[0] + (hand - q[0]) * (0.04 + 0.48 * k ** 1.2), q[0]))      # ekor tipis, pangkal lebar
    return pts


def planted(tw, ln, hp, hand, u, free, blade=(0.75, 0.66, 0.0)):
    """Pose satu tangan yang ditulis di koordinat dunia (tangan kapak, arah gagang, tangan bebas); putaran badan dibatalkan di sini."""
    R = rot("y", tw) @ rot("x", ln)
    pivot = v(0, 42, 0)
    t = pivot - R @ pivot + v(0, hp, 0)
    h = R.T @ (v(*hand) - t)
    return dict(twist=tw, lean=ln, hip=hp, hand_r=tuple(h), hand_l=tuple(R.T @ (v(*free) - t)),
                axe=carry(h, R.T @ nz(u), tuple(R.T @ nz(blade))))


STRIDE = {"run_short": 0.65, "run": 1.0, "run_long": 1.15}   # RUN_PX di Juggernaut.java = skala ini x 10.88 x 1.3 (sengaja lebih lambat, badannya berat)


def poses(anim):
    out = []
    if anim == "idle":
        for i, b in enumerate((0, 0.8, 1.6, 0.8)):
            out.append(pose(up=b, hand_l=(32 + b * 0.5, 39 + b * 0.4, 5), sway=(0, -b * 0.4),
                            hand_r_empty=(-32 - b * 0.5, 39 + b * 0.4, 5)))
    elif anim == "walk":
        for i in range(6):
            th = (i + 0.5) / 6 * 2 * math.pi
            s, c = math.sin(th), math.cos(th)
            r = tuple(v(*REST_HAND) + v(0, abs(c) * 1.6 - 0.8, -s * 2))
            out.append(pose(hip=-2.6 * abs(s) + 0.6, lean=0.11, twist=0.13 * s,
                            foot_r=(-11, max(0, c) * 8, 14 * s), foot_l=(11, max(0, -c) * 8, -14 * s),
                            hand_l=(31, 41 + 3 * abs(s), 4 + 15 * s), hand_r=r, axe=carry(r, REST_U, REST_B), hand_r_empty=(-31, 41 + 3 * abs(s), 4 - 15 * s),
                            sway=(2.2 * c, -3.5 - abs(s)), flow=(th, 0.4), skirt=(max(0, -s) * 4, max(0, s) * 4)))
    elif anim in STRIDE or anim == "walk":
        # Lari dengan stride warping: panjang langkah (k) diskalakan, kaki tumpu mundur dengan laju tetap
        # (16*k satuan model per frame) supaya cocok dengan jarak tempuh di game. Frame 3 & 7 melayang.
        k = STRIDE[anim]
        leg_path = ((20, 0), (4, 0), (-12, 0), (-24, 11), (-16, 23), (0, 20), (16, 14), (22, 6))
        lift = 0.7 + 0.3 * k                                        # langkah pendek = angkat kaki lebih rendah
        # Tangan kapak DIAM di posisi idle. Cuma lengan bebas yang mengayun di bidang depan-belakang (sagital):
        # sudut ditulis di koordinat dunia (+ = ke depan), lalu putaran + condong badan dibatalkan.
        swing = [58 * math.cos(i / 8 * 2 * math.pi) for i in range(8)]               # sudut bahu: depan = belakang
        # siku SELALU menekuk, juga di ayunan belakang: lengan bawah tetap mengarah ke depan,
        # jadi yang paling belakang itu sikunya, bukan genggaman
        bend = [80 - 12 * math.cos(i / 8 * 2 * math.pi - 0.5) for i in range(8)]
        amp = 0.85 + 0.15 * k                                                        # lengan tetap ayun penuh di langkah pendek
        lean = 0.29

        def reach(side, R, shoulder, elbow, out_up=0.36, out_fo=0.14):     # out_* = renggang dari badan
            a, b = math.radians(shoulder), math.radians(shoulder + elbow)
            sh = v(24.5 * side, 76, -0.5)
            el = sh + R.T @ (nz((out_up * side, -math.cos(a), math.sin(a))) * 23)
            hand = el + R.T @ (nz((out_fo * side, -math.cos(b), math.sin(b))) * 21)
            return tuple(el), tuple(hand)

        for i in range(8):
            (zr, yr), (zl, yl) = leg_path[i], leg_path[(i + 4) % 8]
            th = i / 8 * 2 * math.pi
            s, c = math.sin(th), math.cos(th)                       # c > 0 = kaki kanan di depan
            j = (i + 4) % 8                                         # lengan kanan setengah siklus dari kiri
            tw = -0.18 * c * k                                      # bahu kiri maju barengan lengan kiri
            R = rot("y", tw) @ rot("x", lean)
            el_l, hl = reach(1, R, swing[i] * amp, bend[i])
            el_e, he = reach(-1, R, swing[j] * amp, bend[j])
            out.append(pose(hip=(-2.5, -4.5, -1.0, 3.5)[i % 4] * k - max(0.0, k - 1) * 3, lean=lean, twist=tw,
                            foot_r=(-11, yr * lift, zr * k), foot_l=(11, yl * lift, zl * k), roar=True, flat=True,
                            hand_l=hl, elbow_l=el_l, hand_r_empty=he, elbow_r_empty=el_e,   # hand_r & axe = default (sama dengan idle)
                            sway=(1.0 * s, -8), flow=(th, 1.0), skirt=(max(0, -c) * 6, max(0, c) * 6)))
    elif anim == "jump":
        out.append(pose(hip=-10, lean=0.42, foot_l=(16, 0, 6), foot_r=(-16, 0, -7), hand_l=(27, 45, 22),
                        hand_r=(-27, 55, 10), axe=((-27, 55, 10), (0.0, 0.55, -0.83), (0.8, 0.3, 0.3)), sway=(0, 2)))
        out.append(pose(hip=4, lean=-0.14, foot_l=(13, 15, -5), foot_r=(-13, 9, 7), sway=(0, -5), roar=True,
                        skirt=(3, 3), **two_hand((0, 108, 2), (0, 0.55, -0.84), "v")))
        out.append(pose(hip=-13, lean=0.55, foot_l=(19, 0, 9), foot_r=(-19, 0, -9), sway=(0, 4), roar=True,
                        **two_hand((0, 52, 25), (0, 0.14, 1.0), "v")))
    elif anim == "attack":
        # Basic attack: SATU tebasan horizontal berat dari kanan ke kiri (sisi karakter). Kaki dipaku biar nggak kayak joget.
        # 0-1 tarik ke kanan, 2-3 ancang-ancang ditahan, 4 nyabet, 5 kena (updatePunch), 6 tindak lanjut, 7 bangkit.
        keys = [  # putar, condong, pinggul, tangan kapak, arah gagang, tangan bebas, rambut, teriak
            (-0.30, 0.06, -5, (-42, 64, 4), (-0.90, 0.20, -0.20), (24, 56, 26), (1, 0), False),
            (-0.60, 0.10, -8, (-43, 68, -12), (-0.70, 0.22, -0.68), (14, 60, 30), (3, 0), False),
            (-0.80, 0.14, -11, (-39, 70, -21), (-0.52, 0.22, -0.83), (8, 60, 32), (4, -1), False),
            (-0.86, 0.16, -12, (-37, 70, -24), (-0.45, 0.22, -0.87), (7, 60, 32), (4, -1), True),
            (-0.20, 0.28, -13, (-34, 62, 30), (-0.55, 0.05, 0.84), (28, 56, 6), (-2, -2), True),
            (0.42, 0.38, -15, (-2, 56, 42), (0.82, -0.08, 0.56), (38, 49, -12), (-6, -4), True),
            (0.78, 0.30, -13, (22, 58, 26), (0.86, 0.04, -0.50), (31, 43, -18), (-7, 0), True),
            (0.30, 0.14, -7, (-18, 56, 30), (0.10, 0.20, 0.97), (32, 46, 2), (-2, 0), False),
        ]
        level = 60.0                                                  # tinggi ayunan (setinggi dada), sama di semua frame
        world = []                                                    # (putar, condong, pinggul, tangan, arah gagang) di dunia
        for tw, ln, hp, hand, u, free, sway, roar in keys:
            R = rot("y", tw) @ rot("x", ln)
            t = v(0, 42, 0) - R @ v(0, 42, 0) + v(0, hp, 0)
            hw, uw = v(hand[0], level, hand[2]), nz((u[0], 0.0, u[2]))   # condong badan nggak bikin kapaknya turun
            i = len(world)
            if i <= 5:    # ancang-ancang s/d kena: lengan lurus penuh, searah gagang (frame 6-7 baru ditekuk)
                sh = R @ v(-24.5, 76, -0.5) + t                       # bahu kanan (sama dengan arm())
                reach, dy = 23 + 21 - 0.05, level - sh[1]
                hw = sh + (uw if i < 5 else nz((0.35, 0.0, 0.94))) * math.sqrt(reach ** 2 - dy ** 2) + v(0, dy, 0)
            h, um = R.T @ (hw - t), R.T @ uw
            world.append((tw, ln, hp, hw, uw))
            out.append(pose(twist=tw, lean=ln, hip=hp, sway=sway, roar=roar, hand_r=tuple(h),
                            hand_l=tuple(rot("y", -tw) @ v(*free)), foot_l=(17, 0, 14), foot_r=(-17, 0, -13),
                            axe=(tuple(h + um * 13), tuple(um), (0, 1, 0))))
        own = [(w[0], w[1], w[4]) for w in world]
        for i, p in enumerate(out):                                   # 0-3 (ancang-ancang) miringnya sama, biar nggak goyang
            p["edge"] = (own[i], own[:4] if i < 4 else [own[i]])
        out[5].update(noaxe=True, flash=level)                        # frame kena: kapaknya hilang, jadi kilat tebasan putih
    elif anim == "throw":
        # Ayunan lempar kapak (throwTick di Juggernaut.java): tebasan diagonal satu tangan, frame 2 = kapak lepas.
        keys = [  # putar badan, condong, pinggul, pegangan, arah gagang, tangan bebas (ditulis buat tebasan dari kanan)
            (-0.55, -0.10, 0, (-18, 84, 7), (-0.55, 0.48, -0.70), (30, 62, 20), (3, 1), False),    # angkat ke belakang
            (-0.15, 0.06, -3, (-12, 79, 22), (-0.10, 0.82, 0.56), (34, 54, 12), (4, -2), True),     # puncak ayunan
            (0.40, 0.30, -7, (2, 59, 28), (0.70, -0.32, 0.64), (37, 47, -8), (-4, -4), True),       # kena
            (0.58, 0.28, -6, (10, 54, 22), (0.78, -0.54, 0.32), (33, 43, -13), (-5, -1), False)]    # tindak lanjut
        for side in (1,):
            stance = (dict(foot_l=(15, 0, 10), foot_r=(-16, 0, -8)) if side > 0
                      else dict(foot_l=(16, 0, -8), foot_r=(-15, 0, 10)))
            ks = [(tw * side, ln, hp, v(G[0] * side, G[1], G[2]), nz((u[0] * side, u[1], u[2])),
                   (f[0] * side, f[1], f[2]), (sw[0] * side, sw[1]), roar)
                  for tw, ln, hp, G, u, f, sw, roar in keys]
            for i, (tw, ln, hp, G, u, f, sw, roar) in enumerate(ks):
                # jejak = kurva mulus dari awal ayunan ke mata kapak sekarang, lewat atas kepala biar nggak nutup muka
                bend = {1: ((-32, 134, 12),), 2: ((-32, 146, 16), (42, 136, 46))}.get(i)
                trail = None if bend is None else (ks[0], ks[i], [v(x * side, y, z) for x, y, z in bend])
                out.append(pose(twist=tw, lean=ln, hip=hp, sway=sw, roar=roar, trail=trail, **stance,
                                **diagonal(tw, G, u, f, side)))
    elif anim == "smash":
        # Hantaman Bumi: kaki kiri maju, kapak diangkat ke belakang, diayun satu tangan ke depan sampai menancap di tanah.
        # Kuda-kuda akhir: kaki kiri menekuk di depan, kaki kanan lurus ke belakang, badan membungkuk. Frame 5 = saat kena.
        keys = [  # putar, condong, pinggul, tangan kapak, arah gagang, arah bilah, tangan bebas, kaki kiri (z), kaki kanan (z), rambut, teriak
            (-0.10, 0.06, -3, (-31, 56, 6), (-0.34, 0.74, -0.58), (0.6, 0.6, 0.5), (32, 44, 12), 15, -11, (0, -1), False),    # melangkah
            (-0.22, -0.06, -3, (-33, 84, -2), (-0.34, 0.68, -0.65), (0.6, 0.6, 0.5), (32, 56, 22), 19, -16, (0, 1), False),   # kapak diangkat
            (-0.34, -0.18, -4, (-33, 94, -13), (-0.40, 0.22, -0.89), (0.5, 0.8, 0.0), (28, 66, 28), 21, -21, (0, 3), True),   # ancang-ancang penuh
            (-0.12, 0.10, -4, (-31, 106, 8), (-0.24, 0.97, 0.05), (0.65, 0.0, 0.76), (36, 62, 14), 22, -25, (0, -4), True),   # di atas kepala
            (0.10, 0.46, -9, (-28, 68, 46), (-0.40, 0.42, 0.82), (0.6, 0.8, 0.0), (40, 54, -2), 22, -30, (0, -9), True),      # turun
            (0.14, 0.70, -16, (-28, 23, 42), (-0.58, -0.24, 0.78), (-0.7, 0.7, 0.0), (40, 52, -12), 22, -35, (0, -5), True),   # kena
            (0.16, 0.76, -18, (-28, 21, 42), (-0.58, -0.22, 0.78), (-0.7, 0.7, 0.0), (39, 49, -10), 22, -36, (0, 3), True),    # tertahan
            (0.04, 0.38, -7, (-31, 38, 30), (-0.48, -0.06, 0.87), (-0.7, 0.7, 0.0), (34, 43, 4), 19, -20, (0, 0), False),      # bangkit
        ]
        for i, (tw, ln, hp, hand, u, blade, free, zl, zr, sway, roar) in enumerate(keys):
            out.append(pose(foot_l=(13, 0, zl), foot_r=(-13, 0, zr), sway=sway, roar=roar, buried=i >= 5, lunge=(0, 1, 2, 3, 8, 13, 13, 6)[i],
                            skirt=(max(0, zl - 12) * 0.35, 0), **planted(tw, ln, hp, hand, u, free, blade)))
    elif anim == "taunt":
        # Teriakan tantangan: kuda-kuda lebar, dua tangan mengepal di bawah agak terbuka, kepala mendongak. Mulut diam.
        # 0 ancang-ancang (menunduk), 1 naik, 2 & 3 teriak (badan gemetar, dipakai bergantian).
        keys = [  # condong, pinggul, dongak, rentang tangan, tinggi tangan, lebar kaki
            (0.20, -8, -0.15, 31, 42, 18),
            (-0.02, -6, 0.4, 35, 39, 19),
            (-0.16, -5, 0.9, 40, 38, 20),
            (-0.19, -6, 1.0, 42, 39, 20),
        ]
        for i, (ln, hp, chin, hx, hy, fx) in enumerate(keys):
            r = (-hx, hy, 8)
            out.append(pose(lean=ln, hip=hp, chin=chin, foot_l=(fx, 0, 6), foot_r=(-fx, 0, -6), hand_l=(hx, hy, 8), hand_r=r,
                            axe=carry(r, (-0.55, -0.32, 0.77), (-0.6, 0.75, 0.2)), hand_r_empty=r, sway=(0, (2, 0, -3, -5)[i])))
    elif anim == "death":
        out.append(pose(lean=-0.24, hip=-2, roar=True, hand_l=(40, 55, 8), hand_r=(-38, 58, 6), ground_axe=False,
                        axe=((-38, 58, 6), (-0.5, 0.8, -0.3), (0.7, 0.4, 0.5)), sway=(0, 5)))
        out.append(pose(lean=0.1, hip=-9, hand_l=(36, 42, 12), hand_r=(-36, 42, 12), axe=None, ground_axe=True,
                        foot_l=(14, 0, 8), foot_r=(-14, 0, -10)))
        out.append(pose(lean=0.3, hip=-19, hand_l=(33, 34, 14), hand_r=(-33, 34, 14), axe=None, ground_axe=True,
                        foot_l=(14, 0, 6), foot_r=(-14, 0, -14), sway=(0, 5)))
        for f, hp in ((0.42, -15), (0.74, -8), (1.0, -4)):
            out.append(pose(lean=0.12, hip=hp, fall=f, hand_l=(34, 40, 8), hand_r=(-34, 40, 8), axe=None, ground_axe=True))
    return out


def edge_blade(frames, d):
    """Arah mata kapak = arah gerak ayunan + sedikit miring. frames = pose yang harus miring ke sisi yang sama."""
    a = YAWS[d]
    cam = v(-math.sin(a) * math.cos(PITCH), math.sin(PITCH), math.cos(a) * math.cos(PITCH))
    def blade(tw, ln, uw, k):
        R = rot("y", tw) @ rot("x", ln)
        b = nz((uw[2], 0.0, -uw[0])) + v(0, k, 0)
        b = nz(b - uw * np.dot(b, uw))
        return R.T @ b, abs(np.dot(cam, nz(np.cross(uw, b))))
    k = max((0.7, -0.7), key=lambda k: sum(blade(*f, k)[1] for f in frames[1]))
    return blade(*frames[0], k)[0]


def build(p, armed, d):
    lower, upper, scene = Cloud(), Cloud(), Cloud()
    hip = 42 + p["hip"]
    for side, foot in ((1, p["foot_l"]), (-1, p["foot_r"])):
        leg(lower, side, hip - 1, foot, p.get("flat", False))
    sk = Cloud()
    skirt(sk, *p["skirt"], lunge=p.get("lunge", 0.0))
    lower.merge(sk, t=v(0, p["hip"], 0))
    torso(upper)
    mantle(upper)
    head(upper, p["sway"], p["roar"], p.get("chin", 0.0), p.get("flow"))
    if armed:
        hr = arm(upper, -1, p["hand_r"], p.get("elbow_r"))
    else:
        hr = arm(upper, -1, p.get("hand_r_empty", p["hand_r"]), p.get("elbow_r_empty"))
    arm(upper, 1, p["hand_l"], p.get("elbow_l"))
    if armed and p["axe"] is not None and not p.get("noaxe"):
        G, u, b = p["axe"]
        if p.get("buried") and d == 3:      # dari kanan: bilah menghadap kamera biar nggak tinggal garis tipis
            b = (rot("y", p["twist"]) @ rot("x", p["lean"])).T @ v(0, 1, 0)
        if p.get("edge"):    # mata tajam di depan arah ayunan (kanan -> kiri); miringnya dipilih yang bilahnya paling kelihatan
            b = edge_blade(p["edge"], d)
        weapon = Cloud() if p.get("buried") else upper
        axe(weapon, G, u, b)
    R = rot("y", p["twist"]) @ rot("x", p["lean"])
    pivot = v(0, 42, 0)
    t = pivot - R @ pivot + v(0, p["hip"] + p["up"], 0)
    scene.merge(lower)
    scene.merge(upper, R=R, t=t)
    if armed and p["axe"] is not None and p.get("buried"):    # bilah yang masuk tanah nggak digambar (menancap)
        sunk = Cloud()
        sunk.merge(weapon, R=R, t=t)
        for pp, nn, mm, tn in zip(sunk.P, sunk.N, sunk.Mt, sunk.T):
            keep = pp[:, 1] > 0.0
            scene.add(pp[keep], nn[keep], mm[keep], tn[keep])
    chin = p.get("chin", 0.0)                                 # mata ikut kepala yang mendongak (sama dengan head())
    eye, lift = rot("x", -chin), v(0, 3.5 * chin, 1.5 * chin)
    eyes = [(R @ (eye @ (v(*q) - v(0, 87, 0)) + v(0, 87, 0) + lift + v(*HEAD_OFF)) + t) for q in FACE_PTS]
    if p["fall"] > 0:                               # rubuh: depan/belakang ke samping, kiri/kanan telungkup ke depan
        a = p["fall"] * math.radians(86)
        F = rot("z", -a) if d < 2 else rot("x", a)
        shift = v(-52 * p["fall"], 25 * p["fall"], 0) if d < 2 else v(0, 9 * p["fall"], -48 * p["fall"])
        fallen = Cloud()
        fallen.merge(scene, R=F, t=shift)
        scene = fallen
        eyes = []
    if armed and p["ground_axe"]:
        axe(scene, (-34, 3, 4), (0.15, 0.02, 1.0), (1, 0.05, 0))
    trail = None
    if armed and p["trail"]:
        def body(tw, ln, hp):
            Rm = rot("y", tw) @ rot("x", ln)
            return Rm, pivot - Rm @ pivot + v(0, hp + p["up"], 0)
        trail = swoosh(p["trail"], body)
    return scene, eyes, trail


FACE_PTS = [(3.9 * s, 95.6, 11.2) for s in (-1, 1)]      # titik muka (model) yang digambar 1:1 setelah render


def draw_face(out, view, eyes, z, c, s):
    """Mata digambar 1:1 (bukan kotak PIX x PIX): kecil, dua-duanya kelihatan."""
    fin = np.array(out)
    E = view(np.array(eyes))
    for ex, ey, ez in E:
        lx, ly = int(round(RFX + ex * K)), int(round(RFY - ey * K))
        if c < -0.5 or not (3 <= lx < RW - 3 and 3 <= ly < RH - 3) or z[ly, lx] > ez * K + 2.2 * K + 0.5:
            continue
        x, y = int(round(FX + ex * SCALE)), int(round(FY - ey * SCALE))
        wide = 1 if abs(s) > 0.5 else 2
        x0 = x - (1 if (wide == 2 and ex < 0) else 0)
        fin[y - 1, x0 - 1:x0 + wide + 1] = (40, 14, 10, 255)
        fin[y, x0:x0 + wide] = EYE + (255,)
        fin[y + 1, x0:x0 + wide] = (60, 20, 16, 255)
    return Image.fromarray(fin, "RGBA")


def render(cloud, yaw, eyes, trail=None):
    P, N = np.concatenate(cloud.P), np.concatenate(cloud.N)
    Mt, T = np.concatenate(cloud.Mt), np.concatenate(cloud.T)
    c, s = math.cos(yaw), math.sin(yaw)
    cp, sp = math.cos(PITCH), math.sin(PITCH)

    def view(q):
        sx = q[:, 0] * c + q[:, 2] * s
        d = -q[:, 0] * s + q[:, 2] * c
        return np.stack([sx, q[:, 1] * cp - d * sp, d * cp + q[:, 1] * sp], 1)

    V, VN = view(P) * K, view(N)
    px = np.round(RFX + V[:, 0]).astype(int)
    py = np.round(RFY - V[:, 1]).astype(int)
    ok = (px >= 1) & (px < RW - 1) & (py >= 1) & (py < RH - 1)
    idx = np.flatnonzero(ok)
    idx = idx[np.argsort(V[idx, 2], kind="stable")]
    buf = np.full(RW * RH, -1)
    buf[py[idx] * RW + px[idx]] = idx
    buf = buf.reshape(RH, RW)
    solid = buf >= 0
    k = np.where(solid, buf, 0)
    z = np.where(solid, V[k, 2], -1e4)
    n = VN[k]
    mat = np.where(solid, Mt[k], -1)

    L = nz((-0.55, 0.68, 0.5))
    H_ = nz(L + v(0, 0, 1))
    diff = np.clip(n @ L, 0, 1)
    light = 0.17 + 0.66 * diff + 0.09 * np.clip(n[..., 1], 0, 1) + 0.10 * np.clip(n @ nz((0.85, 0.15, -0.35)), 0, 1)
    occ = 0
    for dy, dx in ((-1, 0), (1, 0), (0, -1), (0, 1), (-1, -1), (-1, 1), (1, -1), (1, 1), (-2, -1), (-2, 1)):
        nb = np.roll(np.roll(z, dy, 0), dx, 1)
        occ = occ + np.where(nb > -9e3, np.clip((nb - z - 1.5 * K) / (7.0 * K), 0, 1), 0)
    light -= SHADOW * np.minimum(occ, 4.5)
    light += np.where(solid, T[k] * DETAIL, 0)                # tekstur halus (bulu, serat, dll)
    spec = np.clip(n @ H_, 0, 1) ** 18
    metal = (mat == M["steel"]) | (mat == M["bronze"])
    light += np.where(metal, spec * 0.55 - 0.04, 0) + np.where(mat == M["skin"], spec * 0.12 + 0.04, 0)
    light += np.where((mat == M["hair"]) | (mat == M["beard"]), 0.07, 0)
    ci = TONE[np.searchsorted(TONE_CUT, light, side="right")]
    ci = np.where(metal & (light > 0.97), 5, ci)              # kilau logam tetap

    # garis dalam: piksel yang jauh di belakang tetangganya digelapkan
    line = np.zeros((RH, RW), bool)
    for dy, dx in ((-1, 0), (1, 0), (0, -1), (0, 1)):
        nbz = np.roll(np.roll(z, dy, 0), dx, 1)
        line |= solid & (nbz - z > LINE_Z * 1.6)               # garis dalam cuma di lipatan yang tegas
    # ratakan: bercak / garis tipis yang warnanya beda dari kebanyakan tetangga semateri ikut tetangganya (3 putaran)
    for _ in range(3):
        nl, ns = [], []
        for dy, dx in ((-1, 0), (1, 0), (0, -1), (0, 1), (-1, -1), (-1, 1), (1, -1), (1, 1)):
            nl.append(np.roll(np.roll(ci, dy, 0), dx, 1))
            ns.append(np.roll(np.roll(mat, dy, 0), dx, 1) == mat)
        nl, ns = np.array(nl), np.array(ns)
        cnt = np.array([(ns & (nl == t)).sum(0) for t in range(6)])
        best, top = cnt.argmax(0), cnt.max(0)
        ci = np.where(solid & (top >= 5) & (best != ci), best, ci)
    ci = np.where(line, np.maximum(ci - 2, 0), ci)

    img = np.zeros((RH, RW, 4), np.uint8)
    img[solid, :3] = PAL[mat[solid], ci[solid]]
    img[solid, 3] = 255
    edge = np.zeros((RH, RW), bool)
    for dy, dx in ((-1, 0), (1, 0), (0, -1), (0, 1)):
        edge |= ~solid & np.roll(np.roll(solid, dy, 0), dx, 1)
    img[edge] = (24, 14, 14, 255)

    if trail:                                            # jejak tebasan: di depan badan kalau lebih dekat ke kamera
        col, seg = np.zeros((RH, RW, 3)), np.zeros((RH, RW))
        for i in range(len(trail) - 1):
            q = view(np.array([trail[i][0], trail[i][1], trail[i + 1][1], trail[i + 1][0]])) * K
            k = (i + 1) / (len(trail) - 1)
            a, c_, d_, b_ = [(RFX + x, RFY - y) for x, y, _ in q]
            mid = lambda m, n_: (m[0] + (n_[0] - m[0]) * 0.72, m[1] + (n_[1] - m[1]) * 0.72)
            for quad, rgb, alpha in (((a, c_, d_, b_), (92, 140, 232), 140 + 90 * k),
                                     ((mid(a, c_), c_, d_, mid(b_, d_)), (238, 248, 255), 170 + 85 * k)):
                mask = Image.new("L", (RW, RH), 0)
                ImageDraw.Draw(mask).polygon([(float(x), float(y)) for x, y in quad], fill=1)
                hit = (np.asarray(mask) == 1) & (~(solid | edge) | (q[:, 2].mean() > z + K))
                col[hit], seg[hit] = rgb, np.maximum(seg[hit], alpha)
        under = img[..., 3] / 255.0
        a = seg / 255.0
        out_a = a + under * (1 - a)
        rgb = (col * a[..., None] + img[..., :3] * (under * (1 - a))[..., None]) / np.maximum(out_a, 1e-6)[..., None]
        on = seg > 0
        img[on, :3] = rgb[on].astype(np.uint8)
        img[on, 3] = np.round(out_a[on] * 255).astype(np.uint8)

    out = Image.fromarray(img, "RGBA").resize((W, H), Image.NEAREST)
    if eyes:
        out = draw_face(out, view, eyes, z, c, s)
    return out


YAWS = (0.0, math.pi, -math.pi / 2, math.pi / 2)     # depan, belakang, kiri, kanan
ANIMS = ("idle", "walk", "run", "run_short", "run_long", "jump", "attack", "throw", "smash", "taunt", "death")


def slash_flash(frame, yaw, level):
    """Kilat tebasan putih setinggi dada, kanan -> kiri. Bagian di belakang badan digambar di balik sprite."""
    c, sn = math.cos(yaw), math.sin(yaw)
    cp, sp = math.cos(PITCH), math.sin(PITCH)
    front, back = Image.new("RGBA", (W, H)), Image.new("RGBA", (W, H))
    pts = []
    for t in np.linspace(0, 1, 41):
        a = math.radians(-105 + 180 * t)
        x, y, z = 88 * math.sin(a), level, 88 * math.cos(a)
        sx, d = x * c + z * sn, -x * sn + z * c
        px = (RFX + sx * K) * W / RW
        py = (RFY - (y * cp - d * sp) * K) * H / RH
        half = 6.0 * t ** 0.7 * (1 - t ** 6) ** 0.5             # ekor lancip, tebal di dekat ujung depan
        pts.append((px, py, half, d * cp + y * sp - level * sp))
    for (x0, y0, h0, d0), (x1, y1, h1, d1) in zip(pts, pts[1:]):
        draw = ImageDraw.Draw(front if d0 + d1 > 0 else back)
        for grow, rgba in ((1.0, (170, 205, 255, 235)), (0.62, (255, 255, 255, 255))):
            draw.polygon([(x0, y0 - h0 * grow), (x1, y1 - h1 * grow), (x1, y1 + h1 * grow), (x0, y0 + h0 * grow)], fill=rgba)
    back.alpha_composite(frame)
    back.alpha_composite(front)
    return back


# 26 warna sheet Juggernaut yang dipakai game sekarang
FINAL_PAL = np.array([[int(c[i:i + 2], 16) for i in (0, 2, 4)] for c in (
    "100f12 180e0e 1f191b 200f09 221412 2d3343 312523 361c10 413735 524646 563013 5e5046 6b372b 73411f 7f6a54 "
    "7fe8ff 864e18 958d86 99573b ab6a24 ae7a22 c0852d c27a54 d8a738 de9f74 e7cd81").split()])


def pixelize(img):
    """Samakan dengan gaya aset terbaru: piksel 2x2, 26 warna, garis tepi gelap, mata biru."""
    a = np.array(img).astype(float)
    h, w = a.shape[0] // 2, a.shape[1] // 2
    bl = a.reshape(h, 2, w, 2, 4).transpose(0, 2, 1, 3, 4).reshape(h, w, 4, 4)
    on = bl[..., 3] > 0
    n = on.sum(2)
    mean = (bl[..., :3] * on[..., None]).sum(2) / np.maximum(n, 1)[..., None]
    col = FINAL_PAL[((mean[..., None, :] - FINAL_PAL) ** 2).sum(-1).argmin(-1)]
    op = n >= 2
    q = np.pad(op, 1)
    col[op & ~(q[:-2, 1:-1] & q[2:, 1:-1] & q[1:-1, :-2] & q[1:-1, 2:])] = (0x22, 0x14, 0x12)
    col[op & ((bl[..., :3] == EYE).all(-1) & on).any(-1)] = EYE
    out = np.dstack([col, op * 255]).astype(np.uint8)
    out[~op] = 0
    return Image.fromarray(out.repeat(2, 0).repeat(2, 1), "RGBA")


def sheet(anim, armed, rows=(0, 1, 2, 3), only=None):
    ps = poses(anim)
    if only is not None:
        ps = [ps[i] for i in only]
    out = Image.new("RGBA", (W * len(ps), H * len(rows)))
    for r, d in enumerate(rows):
        for i, p in enumerate(ps):
            cloud, eyes, trail = build(p, armed, d)
            frame = render(cloud, YAWS[d], eyes, trail)
            if armed and p.get("flash"):
                frame = slash_flash(frame, YAWS[d], p["flash"])
            if anim in STRIDE or anim == "walk":
                frame = pixelize(frame)
            out.paste(frame, (i * W, r * H))
    return out


def axe_icon():
    c = Cloud()
    axe(c, (0, 30, 0), (0, 1, 0), (1, 0, 0))
    img = render(c, 0.0, [])
    return img.crop(img.getbbox())


def halus():
    """Setelan sheet Juggernaut yang lebih detail (piksel 1:1, 4 tingkat warna, tekstur tipis).
    Sengaja cuma dipasang waktu skrip ini dijalankan langsung: generator Troll / Zombie / Mummy yang meng-import tetap seperti dulu."""
    global PIX, K, RW, RH, RFX, RFY, LINE_Z, TONE, TONE_CUT, DETAIL, SHADOW
    PIX = 1
    K = SCALE / PIX
    RW, RH, RFX, RFY = W, H, FX, FY
    LINE_Z = 6.0 * K
    TONE, TONE_CUT = np.array([1, 2, 3, 4]), (0.3, 0.52, 0.76)
    DETAIL, SHADOW = 0.5, 0.055


if __name__ == "__main__":
    halus()
    dest = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "src", "Aset", "Juggernaut")
    os.makedirs(dest, exist_ok=True)
    anims = sys.argv[1:] or ANIMS                                  # mis. "run" buat bikin ulang lari saja
    for anim in anims:
        sheet(anim, True).save(os.path.join(dest, anim + ".png"), optimize=True)
        if anim not in ("death", "smash"):       # smash cuma dipakai selagi kapaknya di tangan
            sheet(anim, False).save(os.path.join(dest, anim + "_empty.png"), optimize=True)
        print(anim, "ok", flush=True)
    if not sys.argv[1:]:
        axe_icon().save(os.path.join(dest, "axe.png"), optimize=True)
