#!/usr/bin/env python3
"""
Render 3D (Blender Cycles) aksesori drop Red Giant Skeleton. Tulang, tengkorak, rusuk, dan ruas tulang belakangnya
memakai definisi bentuk yang SAMA dengan monsternya (tools/juggernaut_tengkorak.py), cuma dirender resolusi tinggi.

    pip install bpy numpy pillow
    python3 tools/render_aksesori.py [nama ...] [--sampel 96] [--ukuran 512]     -> tulis src/drop/<nama>.png (pixel 64x64)
"""
import math
import sys
from pathlib import Path

import bpy                             # harus sebelum bmesh / mathutils
import bmesh
import numpy as np
from mathutils import Matrix, Vector

DIR = Path(__file__).resolve().parent
sys.path.insert(0, str(DIR))
sys.dont_write_bytecode = True
import generate_juggernaut as G            # noqa: E402
import juggernaut_tengkorak as T           # noqa: E402
import pixel_aksesori                      # noqa: E402

T.pasang(G)


def B(p):
    """Koordinat model monster (y atas, z depan) -> Blender (z atas, depan = -y)."""
    return Vector((p[0], -p[2], p[1]))


# ------------------------------------------------------------------ material
def _linear(c):
    return tuple(((v / 255) / 12.92 if v / 255 <= 0.04045 else (((v / 255) + 0.055) / 1.055) ** 2.4) for v in c) + (1.0,)


def bahan(nama, warna, gelap=None, logam=0.0, kasar=0.5, bump=0.0, skala=1.2, ao=1.0, pancar=None, kuat=0.0, kaca=0.0, ior=1.5):
    """PBR: warna bercampur noda (noise), celah digelapkan (ambient occlusion), permukaan diberi pori (bump)."""
    if nama in bpy.data.materials:
        return bpy.data.materials[nama]
    m = bpy.data.materials.new(nama)
    m.use_nodes = True
    nt = m.node_tree
    N, L = nt.nodes, nt.links
    bsdf = N["Principled BSDF"]
    bsdf.inputs["Metallic"].default_value = logam
    bsdf.inputs["Roughness"].default_value = kasar
    bsdf.inputs["IOR"].default_value = ior
    bsdf.inputs["Transmission Weight"].default_value = kaca
    if pancar:
        bsdf.inputs["Emission Color"].default_value = _linear(pancar)
        bsdf.inputs["Emission Strength"].default_value = kuat
    koor = N.new("ShaderNodeNewGeometry")

    def noise_node(s, detail=6.0):
        n = N.new("ShaderNodeTexNoise")
        n.inputs["Scale"].default_value = s
        n.inputs["Detail"].default_value = detail
        L.new(koor.outputs["Position"], n.inputs["Vector"])
        return n

    def campur(a, b, f, mode="MIX"):
        n = N.new("ShaderNodeMix")
        n.data_type, n.blend_type = "RGBA", mode
        for i, x in ((0, f), (6, a), (7, b)):
            if isinstance(x, (int, float, tuple)):
                n.inputs[i].default_value = x
            else:
                L.new(x, n.inputs[i])
        return n.outputs[2]

    def rentang(x, lo, hi):
        n = N.new("ShaderNodeMapRange")
        n.inputs["From Min"].default_value, n.inputs["From Max"].default_value = lo, hi
        L.new(x, n.inputs["Value"])
        return n.outputs["Result"]

    col = _linear(warna)
    if gelap:
        col = campur(col, _linear(gelap), rentang(noise_node(skala * 0.35).outputs["Fac"], 0.46, 0.68))
    if ao:
        a = N.new("ShaderNodeAmbientOcclusion")
        a.inputs["Distance"].default_value = 1.6
        a.samples = 8
        col = campur(col, _linear((48, 30, 20)), rentang(a.outputs["AO"], 0.92, 0.3 if ao >= 1 else 0.05))
    vc = N.new("ShaderNodeAttribute")          # garis sutura / retakan tengkorak
    vc.attribute_name = "retak"
    col = campur(col, _linear((62, 42, 28)), vc.outputs["Fac"])
    L.new(col, bsdf.inputs["Base Color"])
    if bump:
        bp = N.new("ShaderNodeBump")
        bp.inputs["Strength"].default_value = bump
        bp.inputs["Distance"].default_value = 0.35
        L.new(noise_node(skala * 2.2, 10.0).outputs["Fac"], bp.inputs["Height"])
        L.new(bp.outputs["Normal"], bsdf.inputs["Normal"])
    return m


def tulang():
    return bahan("tulang", (204, 190, 160), (128, 98, 66), kasar=0.5, bump=0.95, skala=1.0)


def gigi():
    return bahan("gigi", (238, 228, 200), (180, 154, 108), kasar=0.3, bump=0.2, skala=1.6)


def rongga():
    return bahan("rongga", (26, 17, 13), kasar=0.9, ao=0)


def perunggu():
    return bahan("perunggu", (176, 116, 58), (74, 58, 40), logam=1.0, kasar=0.34, bump=0.4, skala=1.4)


def emas():
    return bahan("emas", (255, 196, 84), (176, 122, 40), logam=1.0, kasar=0.22, bump=0.15, skala=1.4)


def permata(nama, warna):
    return bahan("permata_" + nama, warna, logam=0.0, kasar=0.03, ao=0, pancar=warna, kuat=0.22, kaca=0.85, ior=1.9)


# ------------------------------------------------------------------ pembentuk mesh
def objek(verts, faces, mat, halus=True, nama="m"):
    me = bpy.data.meshes.new(nama)
    me.from_pydata([tuple(v) for v in verts], [], faces)
    me.update()
    bm = bmesh.new()
    bm.from_mesh(me)
    bmesh.ops.recalc_face_normals(bm, faces=bm.faces)
    bm.to_mesh(me)
    bm.free()
    for p in me.polygons:
        p.use_smooth = halus
    me.materials.append(mat)
    ob = bpy.data.objects.new(nama, me)
    bpy.context.collection.objects.link(ob)
    return ob


def bola(c, r, mat, keep=None, R=None, sub=5, tebal=0.7):
    """Elipsoid di koordinat model; keep(p) -> lubang (rongga mata, hidung) lalu dipertebal jadi cangkang."""
    bm = bmesh.new()
    bmesh.ops.create_icosphere(bm, subdivisions=6 if keep else sub, radius=1.0)
    R = np.eye(3) if R is None else np.asarray(R)
    for v in bm.verts:
        d = v.co
        p = np.array(c, float) + R @ (np.array((d.x, d.z, -d.y)) * np.array(r, float))
        v.co = B(p)
    if keep:
        P = np.array([(v.co.x, v.co.z, -v.co.y) for v in bm.verts])
        ok = keep(P)
        bm.verts.ensure_lookup_table()
        bmesh.ops.delete(bm, geom=[v for v, k in zip(bm.verts, ok) if not k], context="VERTS")
    me = bpy.data.meshes.new("bola")
    bm.to_mesh(me)
    bm.free()
    for p in me.polygons:
        p.use_smooth = True
    me.materials.append(mat)
    ob = bpy.data.objects.new("bola", me)
    bpy.context.collection.objects.link(ob)
    if keep:
        mod = ob.modifiers.new("tebal", "SOLIDIFY")
        mod.thickness, mod.offset = tebal, -1.0
    return ob


def pipa(path, radii, mat, sisi=20, langkah=10, ujung=True, tutup=False):
    """Tabung Catmull-Rom (sama dengan tube() monster), jari-jari berubah sepanjang jalur. Koordinat Blender."""
    P = [Vector(p) for p in path]
    Q = ([P[-1]] + P + [P[0], P[1]]) if tutup else ([2 * P[0] - P[1]] + P + [2 * P[-1] - P[-2]])
    s = []
    for i in range(1, len(Q) - 2):
        a, b, c, d = Q[i - 1:i + 3]
        for j in range(langkah + (1 if i == len(Q) - 3 else 0)):
            t = j / langkah
            s.append(0.5 * (2 * b + (c - a) * t + (2 * a - 5 * b + 4 * c - d) * t * t + (3 * b - a - 3 * c + d) * t ** 3))
    L = [0.0]
    for i in range(1, len(s)):
        L.append(L[-1] + (s[i] - s[i - 1]).length)
    rad = np.interp(np.array(L) / max(L[-1], 1e-6), np.linspace(0, 1, len(radii)), radii)
    verts, faces = [], []
    samping = None
    for i, p in enumerate(s):
        t = (s[min(i + 1, len(s) - 1)] - s[max(i - 1, 0)]).normalized()
        if samping is None:
            samping = t.orthogonal()
        samping = (samping - t * samping.dot(t)).normalized()
        lain = t.cross(samping)
        for k in range(sisi):
            a = 2 * math.pi * k / sisi
            verts.append(p + (samping * math.cos(a) + lain * math.sin(a)) * rad[i])
    for i in range(len(s) - 1):
        for k in range(sisi):
            a, b = i * sisi + k, i * sisi + (k + 1) % sisi
            faces.append((a, b, b + sisi, a + sisi))
    faces.append(tuple(range(sisi))[::-1])
    faces.append(tuple(range((len(s) - 1) * sisi, len(s) * sisi)))
    ob = objek(verts, faces, mat)
    if ujung and not tutup:
        for p, r in ((s[0], rad[0]), (s[-1], rad[-1])):
            bola((p.x, p.z, -p.y), (r, r, r), mat, sub=3)
    return ob


def cincin(c, R, r, mat, mayor=64, minor=20, M=None):
    """Torus di bidang xz (menghadap kamera); M = rotasi tambahan."""
    M = M or Matrix.Identity(3)
    path = [Vector(c) + M @ Vector((R * math.cos(a), 0, R * math.sin(a))) for a in np.linspace(0, 2 * math.pi, 24, endpoint=False)]
    return pipa(path, [r, r], mat, sisi=minor, langkah=max(2, mayor // 24), tutup=True)


def batu(c, r, mat, arah=(0, -1, 0), n=8, lonjong=1.0):
    """Permata potong brilian: meja datar, mahkota, korset, dan kerucut bawah; faset tajam."""
    z = Vector(arah).normalized()
    x = z.orthogonal().normalized()
    if abs(z.y) > 0.9:
        x = Vector((1, 0, 0))
    y = z.cross(x)

    def lingkar(rad, tinggi, geser):
        return [Vector(c) + x * (rad * math.cos(a)) + y * (rad * math.sin(a) * lonjong) + z * tinggi
                for a in (2 * math.pi * (i + geser) / n for i in range(n))]

    v = lingkar(r * 0.55, r * 0.52, 0) + lingkar(r * 0.84, r * 0.34, 0.5) + lingkar(r, r * 0.06, 0) \
        + lingkar(r, -r * 0.04, 0) + [Vector(c) - z * r * 0.62]
    f = [tuple(range(n))]
    for i in range(n):
        j = (i + 1) % n
        f += [(i, n + i, j), (j, n + i, n + j), (i, 2 * n + i, n + i), (n + i, 2 * n + i, 2 * n + j), (n + i, 2 * n + j, j + n),
              (2 * n + i, 3 * n + i, 3 * n + j, 2 * n + j), (3 * n + i, 4 * n, 3 * n + j)]
    f = [t for t in f if len(set(t)) == len(t)]
    return objek(v, f, mat, halus=False)


def rantai(path, r=1.3, t=0.34, mat=None):
    """Mata rantai lonjong berselang-seling di sepanjang jalur."""
    mat = mat or perunggu()
    P = [Vector(p) for p in path]
    halus = []
    for i in range(len(P) - 1):
        a, b, c, d = P[max(i - 1, 0)], P[i], P[i + 1], P[min(i + 2, len(P) - 1)]
        for j in range(40):
            u = j / 40
            halus.append(0.5 * (2 * b + (c - a) * u + (2 * a - 5 * b + 4 * c - d) * u * u + (3 * b - a - 3 * c + d) * u ** 3))
    halus.append(P[-1])
    jarak, k, pos = r * 1.55, 0, 0.0
    for i in range(1, len(halus)):
        d = halus[i] - halus[i - 1]
        pos += d.length
        if pos < jarak:
            continue
        pos = 0.0
        u = d.normalized()
        n = u.cross(Vector((0, 1, 0))).normalized()
        v = n if k % 2 == 0 else u.cross(n).normalized()
        if k % 2 == 0:
            v = n
        lingkar = [halus[i] + u * (r * 1.12 * math.cos(a)) + v * (r * 0.7 * math.sin(a))
                   for a in np.linspace(0, 2 * math.pi, 16, endpoint=False)]
        pipa(lingkar, [t, t], mat, sisi=12, langkah=3, tutup=True)
        k += 1


# ------------------------------------------------------------------ tulang dari monster
def pasang_perekam(catatan):
    """blob / tube / plate monster diarahkan ke mesh Blender, jadi bentuknya persis punya si skeleton."""
    def mat_of(nama):
        return {"tooth": gigi, "void": rongga, "cartilage": tulang}.get(nama, tulang)()

    def blob(pts, c, r, mat="bone", seed=1, keep=None, paint=None, R=None):
        ob = bola(c, r, mat_of(mat), keep=keep, R=R)
        if paint:
            catatan["paint"] = paint
        catatan.setdefault(mat, []).append(ob)

    def tube(pts, path, radii, mat="bone", seed=1, caps=True):
        sebelum = set(bpy.context.collection.objects)
        pipa([B(p) for p in path], radii, mat_of(mat))
        catatan.setdefault(mat, []).extend(o for o in bpy.context.collection.objects if o not in sebelum)

    def plate(pts, a, b, c, tebal=0.9, mat="bone", seed=3):
        n = Vector(G.nz(np.cross(np.subtract(b, a), np.subtract(c, a))))
        v = [B(np.array(p) + np.array(n) * s * tebal * 0.5) for s in (1, -1) for p in (a, b, c)]
        ob = objek(v, [(0, 1, 2), (5, 4, 3), (0, 3, 4, 1), (1, 4, 5, 2), (2, 5, 3, 0)], mat_of(mat))
        catatan.setdefault(mat, []).append(ob)
        for p, q in ((a, b), (b, c), (c, a)):
            tube(pts, [p, q], [tebal * 0.9, tebal * 0.9], mat, seed)

    return blob, tube, plate


def gabung(objs, voxel, mat):
    """Lebur potongan tulang jadi satu pahatan mulus (voxel remesh)."""
    dg = bpy.context.evaluated_depsgraph_get()
    bm = bmesh.new()
    for o in objs:
        me = bpy.data.meshes.new_from_object(o.evaluated_get(dg))
        me.transform(o.matrix_world)
        bm.from_mesh(me)
        bpy.data.meshes.remove(me)
    for o in objs:
        bpy.data.objects.remove(o)
    me = bpy.data.meshes.new("pahat")
    bm.to_mesh(me)
    bm.free()
    me.materials.append(mat)
    ob = bpy.data.objects.new("pahat", me)
    bpy.context.collection.objects.link(ob)
    mod = ob.modifiers.new("remesh", "REMESH")
    mod.mode, mod.voxel_size, mod.use_smooth_shade = "VOXEL", voxel, True
    sm = ob.modifiers.new("licin", "SMOOTH")
    sm.iterations, sm.factor = 3, 0.6
    dg = bpy.context.evaluated_depsgraph_get()
    baru = bpy.data.meshes.new_from_object(ob.evaluated_get(dg))
    ob.modifiers.clear()
    ob.data = baru
    baru.materials.clear()
    baru.materials.append(mat)
    for p in baru.polygons:
        p.use_smooth = True
    return ob


def tengkorak():
    """Kepala Red Giant Skeleton: memanggil T.head() apa adanya (tanpa ruas leher)."""
    catatan = {}
    asli = T.blob, T.tube, T.plate, T.vertebra
    T.blob, T.tube, T.plate = pasang_perekam(catatan)
    T.vertebra = lambda *a, **k: None
    try:
        T.head(G.Cloud(), (0, 0), False)
    finally:
        T.blob, T.tube, T.plate, T.vertebra = asli
    kepala = gabung(catatan["bone"], 0.16, tulang())
    paint = catatan.get("paint")
    if paint:                                                    # sutura + retakan dahi, rumusnya dari monster
        me = kepala.data
        P = np.array([(v.co.x, v.co.z, -v.co.y) for v in me.vertices])
        mats, _ = paint(P, P, P, np.zeros(len(P), int), np.zeros(len(P)))
        at = me.attributes.new("retak", "FLOAT", "POINT")
        at.data.foreach_set("value", (mats == G.M["suture"]).astype(np.float32) * 0.85)
    merah = bahan("bara", (255, 40, 20), ao=0, pancar=(255, 30, 12), kuat=7.0)
    inti = bahan("inti", (255, 190, 140), ao=0, pancar=(255, 170, 110), kuat=9.0)
    for x, y, z in T.MATA:                                       # mata merah di dalam rongga
        bola((x, y, z - 1.0), (1.45, 1.05, 0.8), merah)
        bola((x, y, z - 0.25), (0.45, 0.45, 0.3), inti)
        lamp = bpy.data.lights.new("bara", "POINT")
        lamp.energy, lamp.color, lamp.shadow_soft_size = 260, (1.0, 0.07, 0.03), 0.6
        lo = bpy.data.objects.new("bara", lamp)
        lo.location = B((x, y, z + 1.0))
        bpy.context.collection.objects.link(lo)


# ------------------------------------------------------------------ keempat aksesori
def liontin():                                                  # MYTHIC
    tengkorak()
    # bingkai: sepasang rusuk perunggu-tulang memeluk rahang dari bawah
    for s in (-1, 1):
        pipa([B((0, 80.5, 3)), B((s * 8, 82.0, 3)), B((s * 13.5, 89, 1)), B((s * 14.6, 99, -1)), B((s * 12.0, 108.5, -2)), B((s * 5.5, 113.5, -2))],
             [1.7, 1.5, 1.35, 1.15, 0.9, 0.7], perunggu())
        for y, x in ((88.0, 13.0), (97.0, 14.5), (105.5, 13.4)):   # duri tulang di bingkai
            pipa([B((s * x, y, 0)), B((s * (x + 2.6), y + 1.2, 0)), B((s * (x + 3.8), y + 3.8, 0))], [1.0, 0.6, 0.08], tulang(), ujung=False)
    cincin(B((0, 114.6, -2)), 3.0, 0.95, perunggu())              # gantungan
    cincin(B((0, 80.6, 3)), 2.3, 0.7, perunggu())
    batu(B((0, 76.6, 3.4)), 2.7, permata("merah", (235, 18, 14)), lonjong=1.35)
    pipa([B((0, 80, 3)), B((0, 78.6, 3))], [0.8, 0.8], perunggu())
    for s in (-1, 1):
        rantai([B((s * 1.6, 116.4, -2)), B((s * 8, 120.5, -2)), B((s * 17, 126, -3))], r=1.7, t=0.42)
    return dict(yaw=0, pitch=6)


def cincin_rusuk():                                              # RARE
    cincin((0, 0, 0), 10.0, 1.35, perunggu())
    for s in (-1, 1):                                            # dua rusuk membelit pita, naik jadi cakar
        path = [(s * 1.0, 0, -11.2), (s * 8.0, -1.0, -8.2), (s * 11.6, -1.2, 0), (s * 9.0, -1.2, 7.4), (s * 5.4, -1.6, 10.6)]
        pipa(path, [0.7, 1.5, 1.8, 1.55, 1.2], tulang())
        for dy in (-2.4, 2.4):
            pipa([(s * 5.4, -0.6, 10.4), (s * 5.0, dy - 1.0, 13.6), (s * 2.9, dy - 1.4, 16.2)], [1.05, 0.7, 0.12], tulang(), ujung=False)
    pipa([(-4.6, -0.6, 10.4), (0, -0.8, 9.6), (4.6, -0.6, 10.4)], [1.5, 2.1, 1.5], perunggu())
    cincin((0, -0.6, 13.0), 4.3, 0.75, perunggu(), M=Matrix.Rotation(math.radians(90), 3, "X"))
    batu((0, -0.6, 14.4), 5.0, permata("biru", (40, 122, 255)), arah=(0, -0.55, 1))
    return dict(yaw=24, pitch=20)


def kalung_taring():                                             # EPIC
    for s in (-1, 1):
        rantai([(s * 19, 1, 24), (s * 16.5, 0, 13), (s * 11, 0, 4.5), (s * 5.2, -0.4, 1.0)], r=1.25, t=0.36)
        for c in ((s * 15.6, 0, 11.6), (s * 8.6, -0.2, 2.8)):    # manik tulang berkerah perunggu
            bola((c[0], c[2], -c[1]), (1.9, 1.9, 1.9), tulang())
            cincin(c, 1.5, 0.35, perunggu(), M=Matrix.Rotation(math.radians(-s * 50), 3, "Y"))
    # taring: tengah besar, dua samping
    pipa([(0, 0, -5.2), (0.6, -0.8, -10), (0.0, -1.2, -15), (-2.6, -1.2, -20)], [2.8, 2.45, 1.5, 0.08], gigi(), sisi=32, ujung=False)
    for s in (-1, 1):
        pipa([(s * 6.0, 0, -1.4), (s * 8.4, -0.4, -5.4), (s * 8.6, -0.6, -10), (s * 6.4, -0.6, -14.4)], [2.05, 1.7, 1.05, 0.06],
             gigi(), sisi=28, ujung=False)
        for z, x, m in ((-1.8, 6.2, 2.15), (-3.0, 6.9, 2.05)):
            cincin((s * x, 0, z), m, 0.45, perunggu(), M=Matrix.Rotation(math.radians(s * 32), 3, "Y") @ Matrix.Rotation(math.radians(90), 3, "X"))
    for z, m in ((-5.6, 2.9), (-7.0, 2.85)):
        cincin((0.1, -0.2, z), m, 0.55, perunggu(), M=Matrix.Rotation(math.radians(90), 3, "X"))
    pipa([(-6.4, 0, -0.8), (-3, -0.4, -3.6), (0, -0.5, -4.4), (3, -0.4, -3.6), (6.4, 0, -0.8), (5.2, -0.4, 1.0)], [0.9, 1.4, 1.6, 1.4, 0.9, 0.7], perunggu())
    cincin((0, -0.8, 0.4), 4.5, 1.0, perunggu())
    for a in range(0, 360, 90):
        r = math.radians(a + 45)
        bola((4.5 * math.cos(r), 0.4 + 4.5 * math.sin(r), 1.3), (0.75, 0.75, 0.75), perunggu())
    batu((0, -1.2, 0.4), 4.0, permata("ungu", (168, 38, 255)), lonjong=1.05)
    return dict(yaw=0, pitch=4)


def gelang():                                                    # LEGENDARY
    catatan = {}
    asli = T.blob, T.tube, T.plate
    T.blob, T.tube, T.plate = pasang_perekam(catatan)
    n, R = 11, 15.0
    try:
        for i in range(1, n):                                    # celah di depan diisi pengunci emas
            a = 2 * math.pi * i / n
            sebelum = set(bpy.context.collection.objects)
            T.vertebra(G.Cloud(), 66.0, 3.9, 20 + i)             # ruas tulang belakang si skeleton
            baru = [o for o in bpy.context.collection.objects if o not in sebelum]
            pusat = B((0, 66.0, T.zs(66.0)))
            # sumbu ruas (atas) direbahkan mengikuti lingkaran, tajunya mengarah keluar
            dasar = Matrix(((0, 0, 1), (0, -1, 0), (1, 0, 0)))    # tinggi ruas -> arah lingkar, taju ke luar
            putar = Matrix.Rotation(a, 3, "Z")
            tujuan = putar @ Vector((0, -R, 0))
            M = Matrix.Translation(tujuan) @ (putar @ dasar).to_4x4() @ Matrix.Translation(-pusat)
            for o in baru:
                o.data.transform(M)
    finally:
        T.blob, T.tube, T.plate = asli
    cincin((0, 0, 0), R, 0.75, emas(), mayor=96, M=Matrix.Rotation(math.radians(90), 3, "X"))
    pipa([(R * math.sin(a), -R * math.cos(a), 0) for a in np.linspace(-0.3, 0.3, 7)], [2.2, 3.5, 3.8, 3.5, 2.2], emas(), sisi=40)
    for s in (-1, 1):
        a = s * 0.33
        M = Matrix.Rotation(a, 3, "Z") @ Matrix.Rotation(math.radians(90), 3, "Z")
        cincin((R * math.sin(a), -R * math.cos(a), 0), 3.4, 0.7, emas(), M=M)
    cincin((0, -R - 3.5, 0), 3.3, 0.75, emas())
    batu((0, -R - 3.9, 0), 2.9, permata("jingga", (255, 140, 0)), lonjong=1.0)
    return dict(yaw=14, pitch=40)


AKSESORI = {"RibRing": cincin_rusuk, "FangNecklace": kalung_taring, "SpineBracelet": gelang, "RedSkullAmulet": liontin}


# ------------------------------------------------------------------ studio
def studio(arah, ukuran, sampel):
    sc = bpy.context.scene
    sc.render.engine = "CYCLES"
    sc.cycles.device = "CPU"
    sc.cycles.samples = sampel
    sc.cycles.use_denoising = True
    sc.render.film_transparent = True
    sc.render.resolution_x = sc.render.resolution_y = ukuran
    sc.view_settings.view_transform = "Standard"
    w = bpy.data.worlds.new("w")
    w.use_nodes = True
    w.node_tree.nodes["Background"].inputs[0].default_value = (0.16, 0.14, 0.15, 1)
    sc.world = w
    bpy.context.view_layer.update()

    # putar seluruh benda menghadap kamera, lalu bingkai pas
    R = Matrix.Rotation(math.radians(arah["pitch"]), 4, "X") @ Matrix.Rotation(math.radians(arah["yaw"]), 4, "Z")
    titik = []
    for o in list(sc.collection.all_objects):
        o.matrix_world = R @ o.matrix_world
    bpy.context.view_layer.update()
    for o in sc.collection.all_objects:
        if o.type == "MESH":
            titik += [o.matrix_world @ v.co for v in o.data.vertices]
    P = np.array(titik)
    lo, hi = P.min(0), P.max(0)
    mid = (lo + hi) / 2
    lebar = max(hi[0] - lo[0], hi[2] - lo[2])
    cam = bpy.data.cameras.new("c")
    cam.type, cam.ortho_scale = "ORTHO", float(lebar) * 1.08
    co = bpy.data.objects.new("c", cam)
    co.location = (float(mid[0]), float(lo[1]) - 200, float(mid[2]))
    co.rotation_euler = (math.radians(90), 0, 0)
    sc.collection.objects.link(co)
    sc.camera = co
    pusat = Vector(mid.tolist())
    k = float(lebar)
    for pos, warna, daya, luas in (((-0.9, -1.1, 0.9), (1.0, 0.93, 0.82), 42.0, 0.55), ((1.3, -0.8, 0.1), (0.62, 0.74, 1.0), 14.0, 0.8),
                                   ((0.5, 0.9, 0.9), (1.0, 0.62, 0.42), 45.0, 0.35), ((0.1, -1.4, -0.7), (0.9, 0.86, 0.8), 6.0, 1.0)):
        l = bpy.data.lights.new("a", "AREA")
        l.color, l.size = warna, k * luas
        l.energy = daya * k * k
        o = bpy.data.objects.new("a", l)
        o.location = pusat + Vector(pos) * k
        o.rotation_euler = (pusat - o.location).to_track_quat("-Z", "Y").to_euler()
        sc.collection.objects.link(o)


def main():
    args = sys.argv[1:]

    def angka(flag, bawaan):
        if flag in args:
            i = args.index(flag)
            v = int(args[i + 1])
            del args[i:i + 2]
            return v
        return bawaan

    sampel, ukuran = angka("--sampel", 96), angka("--ukuran", 512)
    dest = DIR.parent / "src" / "drop"
    for nama in args or AKSESORI:
        bpy.ops.wm.read_factory_settings(use_empty=True)
        arah = AKSESORI[nama]()
        studio(arah, ukuran, sampel)
        bpy.context.scene.render.filepath = str(dest / (nama + ".png"))
        bpy.ops.render.render(write_still=True)
        pixel_aksesori.ubah(dest / (nama + ".png"))     # hasil akhir di game = pixel 64x64
        print(nama, "ok", flush=True)


if __name__ == "__main__":
    main()
