"""
TROLL 3D. Gerak & pose = persis Skull Juggernaut (juggernaut_tengkorak.py), renderer & kapak sama;
yang diganti cuma badannya. Tidak menulis apa pun ke folder sprite lain.
    python3 tools/generate_troll.py     -> src/Aset/Troll/{idle,walk,attack,death}.png
"""
import os, sys
sys.dont_write_bytecode = True
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import generate_juggernaut as G
import juggernaut_tengkorak as T

T.ALBEDO.update({
    "skin":  ((112, 130, 88), 0.08), "belly": ((140, 150, 108), 0.08), "tusk": ((228, 218, 188), 0.30),
    "eye":   ((224, 168, 48), 0.40), "mouth": ((52, 30, 26), 0.0),     "nail": ((96, 86, 66), 0.20),
})
V = T.V3


def halus(lp, p, nor, mats, tone):          # kulit: bercak dibuat tipis biar bersih
    return mats, tone * 0.3


def b(pts, c, r, mat="skin", seed=5):
    T.blob(pts, c, r, mat, seed=seed, paint=halus)


def t(pts, path, radii, mat="skin", seed=6):
    T.tube(pts, path, radii, mat, seed)


def torso(pts):
    b(pts, (0, 52, 0), (12.5, 11, 9.5))
    b(pts, (0, 57, 4.5), (11.5, 11, 8), "belly")
    b(pts, (0, 72, -1.5), (19, 13, 11.5))
    for s in (-1, 1):
        b(pts, (s * 7.5, 73, 5.5), (9.5, 6.5, 4.2))                                # dada
        t(pts, [(s * 4, 85, -1), (s * 15, 81, -1), (s * 23, 77, -0.5)], [6, 6.5, 6])   # bahu
    b(pts, (0, 80, -5), (13, 8, 8))                                          # punuk


def arm(pts, side, target):
    sh = V(24.5 * side, 76, -0.5)                                            # sendi sama dengan tengkorak
    el, hand = G.ik(sh, target, 23, 21, (0.8 * side, -0.15, -0.65))
    fo = G.nz(hand - el)
    b(pts, sh, (7, 7, 7))
    t(pts, [sh, (sh + el) / 2, el], [6, 6.2, 4.6])
    t(pts, [el, el + (hand - el) * 0.4, hand], [4.6, 6, 3.8])
    t(pts, [hand - fo * 5.5, hand - fo * 1.5], [4.5, 4.3], "leather")        # gelang kulit
    b(pts, hand + fo * 2.2, (4.6, 4.6, 4.6))                                 # kepalan
    return hand + fo * 2.5


def leg(pts, side, hip, foot):
    root = V(10 * side, hip, 0)
    ankle = V(*foot) + V(0, 7, 0)
    knee, ankle = G.ik(root, ankle, 19, 19.5, (0.25 * side, 0, 1))
    t(pts, [root, (root + knee) / 2, knee], [7, 6.6, 5])
    t(pts, [knee, knee + (ankle - knee) * 0.35, ankle], [5, 5.4, 3.8])
    base = ankle - V(0, 7, 0)
    b(pts, base + V(side * 0.5, 4, 2.5), (5.2, 4, 7.5))
    for k in (-1, 0, 1):
        b(pts, base + V(k * 3.1 + side * 0.5, 2.3, 9.6), (1.8, 1.9, 2.4))
        b(pts, base + V(k * 3.1 + side * 0.5, 2.6, 11.6), (1.1, 1.0, 0.9), "nail")


def cawat(pts, swing_l=0, swing_r=0, lunge=0.0):
    b(pts, (0, 42, 0), (13.5, 7, 9.5), "leather")                            # pinggul
    for z in (10.0, -9.0):                                                   # kain depan & belakang
        for x in (-4.5, 0, 4.5):
            t(pts, [(x, 44, z * 0.92), (x, 35, z), (x, 27, z * 0.95)], [3.0, 2.8, 2.2], "leather", 8)
    an = [i / 24 * 6.2832 for i in range(25)]
    t(pts, [(13.4 * G.math.cos(a), 46.5, 9.8 * G.math.sin(a)) for a in an], [1.8, 1.8], "strap")
    b(pts, (0, 46.5, 10.6), (3, 2.6, 1.2), "bronze")


def kosong(pts):
    pass


def head(out, sway, roar, chin=0.0):
    h = G.Cloud()
    drop = 2.6 if roar else 0.0
    t(h, [(0, 80, -1), (0, 87, 2), (0, 91, 4)], [8, 6.8, 6])                 # leher tebal
    b(h, (0, 96, 3), (9, 8.5, 8.5))                                          # tempurung
    b(h, (0, 91, 7), (8, 4.6, 6.5))                                          # moncong
    b(h, (0, 86.5 - drop, 7.5), (8.2, 3.6, 6.5))                             # rahang bawah
    b(h, (0, 89 - drop * 0.5, 11.2), (5.2, 0.9 + drop * 0.6, 2.4), "mouth")
    t(h, [(-7, 98.5, 8.5), (0, 99.3, 11), (7, 98.5, 8.5)], [1.7, 2.1, 1.7])  # alis
    t(h, [(0, 97, 11), (0, 93.5, 13.8)], [1.6, 2.7])                         # hidung
    for s in (-1, 1):
        b(h, (s * 3.8, 96.3, 10.6), (1.7, 1.2, 1.0), "eye")
        b(h, (s * 3.6, 96.3, 11.6), (0.6, 0.9, 0.4), "mouth")
        t(h, [(s * 4.6, 87.5 - drop, 12.6), (s * 5.2, 91 - drop, 13.6), (s * 5.4, 93.5 - drop, 13.2)],
          [1.8, 1.4, 0.45], "tusk")
        t(h, [(s * 8, 95, 1), (s * 13, 97, -0.5), (s * 18, 101, -3)], [3.2, 2.2, 0.4])   # telinga runcing
    out.merge(h, t=V(*G.HEAD_OFF))


# palet troll sendiri (dipakai langkah "jadi pixel" hanya selama render troll)
T.PALET = G.np.array([[int(c[i:i + 2], 16) for i in (0, 2, 4)] for c in (
    "0a0c08 171c12 25301c 354426 475a32 5c7240 758c52 93a76a "          # kulit hijau lumut
    "251a12 3d2a1c 5a3e28 7a5636 b67a30 9a7046 b5a183 ead6b3 e0a830 "          # kulit samak, gading, mata
    "30364a 535b72 7e879d b0b9ca e8eef7").split()], dtype=float)        # baja kapak (sama dengan tengkorak)
T.GARIS = (16, 20, 12)

def pentungan(pts, grip, u, b):
    """Pentungan kayu (menggantikan kapak, khusus troll). Kepala ada di jarak yang sama dengan mata kapak."""
    grip, u = V(*grip), G.nz(u)

    def lilit(lp, tr, mats, tone):                                           # lilitan kulit di pegangan
        s = tr * 30
        return G.set_mat(mats, (s > 7) & (s < 23), "strap"), tone * 0.5

    G.capsule(grip - u * 13, grip + u * 17, 2.6, 2.8, "wood", pts, amp=0.1, scale=1.6, seed=70, paint=lilit)
    G.capsule(grip + u * 13, grip + u * 39, 3.6, 8.8, "wood", pts, amp=0.12, scale=2.2, seed=71)   # makin gemuk ke ujung
    G.ellipsoid(grip + u * 39, (8.8, 8.8, 8.8), "wood", pts)                 # ujung bulat
    G.ellipsoid(grip - u * 13, (3.2, 3.2, 3.2), "wood", pts)                 # pangkal


T.pasang(G)
G.axe = pentungan
G.arm, G.leg, G.skirt, G.torso, G.mantle, G.head = arm, leg, cawat, torso, kosong, head
G.FACE_PTS = []                                   # mata troll = geometri, tanpa bara biru tengkorak

_poses = G.poses
# per frame attack (derajat: 0 = depan, 90 = atas, 180 = belakang): lengan pentungan, pentungan, lengan bebas
# 7 frame (frame "di atas kepala" bawaan tengkorak dibuang biar ayunannya nyentak). Frame 4 = saat kena.
# (derajat: 0 = depan, 90 = atas, 180 = belakang): lengan pentungan, pentungan, lengan bebas, condong badan
AYUN = ((-20, 30, -70, None), (80, 130, -50, -0.16), (148, 172, -25, -0.34), (55, 95, -60, 0.22),
        (-45, -16, -105, None), (-47, -17, -105, None), (-25, 20, -80, None))


def arah(derajat):
    a = G.math.radians(derajat)
    return V(0, G.math.sin(a), G.math.cos(a))


def poses_troll(anim):
    """Attack: lengan hampir lurus, berputar di satu bidang di samping badan, jadi siku gak bengkok ke mana-mana."""
    out = _poses(anim)
    if anim != "attack":
        return out
    del out[3]
    for p, (lengan, gada, bebas, condong) in zip(out, AYUN):
        if condong is not None:
            p["lean"] = condong
        p["twist"] = 0.0
        R, pivot = G.rot("x", p["lean"]), V(0, 42, 0)
        t = pivot - R @ pivot + V(0, p["hip"] + p["up"], 0)

        def tangan(side, derajat):                 # titik tangan (koordinat badan) sejauh 42.5 dari bahu
            bahu = R @ V(24.5 * side, 76, -0.5) + t
            return R.T @ (bahu + V(6.5 * side, 0, 0) + arah(derajat) * 42 - t)

        h = tangan(-1, lengan)
        p["hand_r"], p["hand_l"] = tuple(h), tuple(tangan(1, bebas))
        p["axe"] = G.carry(h, R.T @ arah(gada), p["axe"][2])
    return out


G.poses = poses_troll

if __name__ == "__main__":
    dest = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "src", "Aset", "Troll")
    os.makedirs(dest, exist_ok=True)
    for anim in sys.argv[1:] or ("idle", "walk", "attack", "death"):
        G.sheet(anim, True).save(os.path.join(dest, anim + ".png"), optimize=True)
        print(anim, "ok", flush=True)
