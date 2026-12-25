# Generator sprite "pendekar" (butuh numpy + Pillow)
import os, math
import numpy as np
from PIL import Image

W = H = 192
FOOT_X, FOOT_Y = 96, 156          # anchor sama kayak sprite besar di game
PITCH = math.radians(12)          # kamera sedikit dari atas
DIST, EYE = 190.0, 55.0           # perspektif ringan: yang dekat kamera tampak lebih besar
def persp(z): return 1.0 - z/DIST
YAW = {"down": 0, "up": 180, "left": -90, "right": 90}
ROWS = ["down", "up", "left", "right"]

def hx(s): return tuple(int(s[i:i+2], 16) for i in (0, 2, 4))
def ramp(*c): return np.array([hx(x) for x in c], np.uint8)   # gelap -> terang

# ---------------- palet ----------------
MATS = {
 "skin":    ramp("4a2a2c","885848","b47660","d89878","f8d8b8","ffeeda"),
 "pants":   ramp("14121c","221f30","312d44","423d5a","565074","6c6690"),
 "boots":   ramp("1a100e","2e1c14","46291a","603a22","7c4f2e","9a683e"),
 "leather": ramp("1c100c","341e12","50301a","6c4324","8c5c30","ae7c44"),
 "sash":    ramp("2a0a14","4c101e","741a26","9c2830","c23c38","de5c48"),
 "metal":   ramp("22222c","44465a","686c84","969cb0","c4cad6","eef2f8"),
 "hair":    ramp("0e0a0e","1a1318","261c20","34262a","473436","5c4644"),
}
MNAMES = list(MATS)
OUT = hx("181014")

def v(*a): return np.array(a, np.float32)
def norm(a): return a / (np.linalg.norm(a) + 1e-9)
def rot_y(a):
    c, s = math.cos(a), math.sin(a); return np.array([[c,0,s],[0,1,0],[-s,0,c]], np.float32)
def rot_x(a):
    c, s = math.cos(a), math.sin(a); return np.array([[1,0,0],[0,c,-s],[0,s,c]], np.float32)
def rot_z(a):
    c, s = math.cos(a), math.sin(a); return np.array([[c,-s,0],[s,c,0],[0,0,1]], np.float32)
def basis_along(d):
    y = norm(d); ref = v(0,0,1) if abs(y[2]) < 0.9 else v(1,0,0)
    x = norm(np.cross(y, ref)); z = np.cross(x, y)
    return np.stack([x, y, z], 1).astype(np.float32)

class Prim:
    __slots__ = ("kind","mat","part","a","b","r1","r2","R","rad","k")
def cone(a, b, r1, r2, mat, part, k=1.6):
    p = Prim(); p.kind="c"; p.a=a.astype(np.float32); p.b=b.astype(np.float32)
    p.r1, p.r2, p.mat, p.part, p.k = r1, r2, mat, part, k; return p
def ell(c, rad, mat, part, R=None, k=1.6):
    p = Prim(); p.kind="e"; p.a=c.astype(np.float32); p.rad=v(*rad)
    p.R = np.eye(3, dtype=np.float32) if R is None else R.astype(np.float32)
    p.mat, p.part, p.k = mat, part, k; return p

def sdf(p, P):
    if p.kind == "c":
        ab = p.b - p.a; t = np.clip((P - p.a) @ ab / (ab @ ab + 1e-9), 0, 1)
        d = P - p.a - t[:,None]*ab
        return np.sqrt((d*d).sum(1)) - (p.r1 + (p.r2 - p.r1)*t)
    q = (P - p.a) @ p.R
    k0 = np.sqrt(((q/p.rad)**2).sum(1)); k1 = np.sqrt(((q/(p.rad**2))**2).sum(1))
    return k0*(k0-1)/(k1+1e-9)

def ik(root, target, l1, l2, pole):
    d = target - root; dist = float(np.linalg.norm(d))
    dist_c = min(max(dist, abs(l1-l2)+0.5), l1+l2-0.3); u = norm(d)
    a = (l1*l1 - l2*l2 + dist_c*dist_c) / (2*dist_c); h = math.sqrt(max(l1*l1 - a*a, 0))
    pv = pole - u*np.dot(pole, u); pv = norm(pv)
    mid = root + u*a + pv*h; end = root + u*dist_c
    return mid, end

# ---------------- rig ----------------
# sumbu: X = kiri karakter (+), Y = atas, Z = depan karakter. Satuan = piksel.
def build(pose):
    P = pose; prims = []; groups = []
    def grp(lst): groups.append(lst)
    pelvis = v(*P["pelvis"])
    Rp = rot_y(P["hip_twist"])
    Rc = rot_y(P["twist"]) @ rot_x(P["lean"]) @ rot_z(P.get("tilt", 0))
    br = P.get("breath", 0.0)
    waist = pelvis + Rc @ v(0, 10, 0)
    def C(x, y, z):  # titik di rangka dada (y relatif pinggang)
        return waist + Rc @ v(x, y, z)

    torso = [
        cone(pelvis + v(0,1,0), C(0,7,0), 9.3, 9.0, "skin", 1, 3.0),
        ell(C(0,17,-0.5), (12.6+br*.5, 12.5, 9.4+br*.6), "skin", 2, Rc, 3.0),
        ell(C(6.6,20.5+br*.4,4.9), (8.0,5.6,5.0+br*.4), "skin", 3, Rc @ rot_z(0.16), 1.1),
        ell(C(-6.6,20.5+br*.4,4.9), (8.0,5.6,5.0+br*.4), "skin", 4, Rc @ rot_z(-0.16), 1.1),
        ell(C(9.6,14,-2.2), (5.4,10.5,5.2), "skin", 5, Rc @ rot_z(-0.28), 2.2),
        ell(C(-9.6,14,-2.2), (5.4,10.5,5.2), "skin", 6, Rc @ rot_z(0.28), 2.2),
        cone(C(0,31,-1), C(12,24.5,-1.5), 4.6, 3.6, "skin", 7, 2.4),
        cone(C(0,31,-1), C(-12,24.5,-1.5), 4.6, 3.6, "skin", 8, 2.4),
        ell(C(5.6,19,-7), (5.0,7.0,3.2), "skin", 9, Rc @ rot_z(0.3), 1.4),
        ell(C(-5.6,19,-7), (5.0,7.0,3.2), "skin", 10, Rc @ rot_z(-0.3), 1.4),
        ell(C(8.0,6,1.5), (3.4,6.5,4.6), "skin", 11, Rc @ rot_z(0.2), 1.3),
        ell(C(-8.0,6,1.5), (3.4,6.5,4.6), "skin", 12, Rc @ rot_z(-0.2), 1.3),
    ]
    pid = 13
    for yy, zz in ((12.2,7.0), (7.4,6.9), (2.8,6.6)):
        for sx in (3.0,-3.0):
            torso.append(ell(C(sx,yy,zz), (3.0,2.35,2.2), "skin", pid, Rc, 0.7)); pid += 1
    grp(torso)

    # kepala
    neck0 = C(0,29,-0.5); Rh = rot_y(P["twist"]*0.35 + P.get("head_yaw",0)) @ rot_x(P["lean"]*0.35 + P.get("head_pitch",0))
    head = C(0,29 - P.get("head_drop",0.0),0.5) + Rh @ v(0,10.6,1.2)
    def Hd(x,y,z): return head + Rh @ v(x,y,z)
    hd = [
        cone(neck0, Hd(0,-5,-0.6), 5.4, 4.4, "skin", 20, 2.0),
        ell(Hd(0,1.2,-0.3), (7.3,8.4,7.8), "skin", 21, Rh, 1.5),
        ell(Hd(0,-3.6,1.6), (5.7,4.6,5.8), "skin", 21, Rh, 2.0),
        cone(Hd(0,0.6,7.2), Hd(0,-2.0,8.6), 0.7, 1.15, "skin", 22, 0.8),
        ell(Hd(7.1,0,-0.6), (1.4,2.5,1.9), "skin", 23, Rh, 0.6),
        ell(Hd(-7.1,0,-0.6), (1.4,2.5,1.9), "skin", 24, Rh, 0.6),
        ell(Hd(0,6.0,-1.2), (7.9,5.0,8.2), "hair", 30, Rh, 1.0),
        ell(Hd(0,2.4,-3.9), (7.9,7.0,5.3), "hair", 30, Rh, 1.0),
    ]
    for x,y,z,r in ((-4,9.6,3.2,2.2),(0.3,10.4,3.8,2.5),(4.4,9.4,2.8,2.1),(-2,10.6,-2,2.3),(3,10.2,-3,2.2)):
        hd.append(cone(Hd(x*0.8,y-2,z*0.6), Hd(x*1.15,y+0.8,z+1.3), r, 0.5, "hair", 30, 1.0))
    grp(hd)

    # lengan
    for side, key, base in ((1,"l",40), (-1,"r",50)):
        sh = C(side*(15.0 + P.get("sh_out",0)), 23.5 + P.get("sh_"+key, 0.0) + br*.5, -1.0 + P.get("shz_"+key,0.0))
        tgt = v(*P.get("hand_"+key, P.get("fist_"+key))); pole = v(*P["elbow_"+key])
        elbow, wrist = ik(sh, tgt, 19.5, 18.0, pole)
        if "fist_"+key in P:          # posisi kepalan dikunci (buat lintasan lurus): cari posisi pergelangannya
            fist_t = v(*P["fist_"+key])
            for _ in range(20):
                elbow, wrist = ik(sh, fist_t - norm(wrist-elbow)*3.8, 19.5, 18.0, pole)
        P.setdefault("_joints", {})[key] = (sh, elbow, wrist)
        ud, fd = norm(elbow-sh), norm(wrist-elbow)
        B = basis_along(ud)
        front = norm(v(0,0,1) - ud*ud[2] + v(0,0.35,0))
        arm = [
            ell(sh + ud*3.2 + v(side*1.0,0,0), (6.6,8.0,6.6), "skin", base, B, 1.2),
            cone(sh, elbow, 4.9, 3.6, "skin", base+1, 1.8),
            ell(sh + ud*10.8 + front*1.7, (4.4,6.6,4.4), "skin", base+2, B, 0.9),
            ell(sh + ud*9.6 - front*2.0, (4.0,7.6,4.0), "skin", base+3, B, 0.9),
            cone(elbow, elbow + fd*7.5, 3.9, 5.0, "skin", base+4, 1.6),
            cone(elbow + fd*7.5, wrist, 5.0, 2.8, "skin", base+4, 1.6),
            cone(elbow + fd*8.5, wrist - fd*0.5, 5.25, 3.7, "leather", base+5, 0.3),
            ell(elbow + fd*9.0, (5.5,1.1,5.5), "metal", base+6, basis_along(fd), 0.1),
        ]
        FB = basis_along(fd)
        if "thumb_up" in P:           # arah jempol konsisten antar frame (pergelangan gak muntir)
            tz = v(*P.get("thumb_"+key, (-side*0.45, 1, 0))); tz = norm(tz - fd*np.dot(tz, fd))
            FB = np.stack([norm(np.cross(fd, tz)), fd, tz], 1).astype(np.float32)
        fist = wrist + fd*3.8
        arm += [ell(fist, (4.3,4.9,4.6), "skin", base+7, FB, 0.9),
                ell(fist + fd*2.3, (4.5,2.3,4.7), "skin", base+8, FB, 0.5),
                cone(wrist + fd*1.5 + FB[:,2]*3.2, fist + FB[:,2]*3.9 + fd*1.6, 1.9, 1.5, "skin", base+9, 0.6)]
        grp(arm)

    # kaki
    for side, key, base in ((1,"l",70), (-1,"r",80)):
        hip = pelvis + Rp @ v(side*6.6, -1.5, 0)
        foot = v(*P["foot_"+key]); fyaw = rot_y(P.get("fyaw_"+key, side*0.18))
        knee, ankle = ik(hip, foot + v(0,7.0,0), 27.0, 26.0, fyaw @ v(side*0.15, 0, 1))
        if P.get("straight_"+key): knee = hip + (ankle - hip)*(27.0/53.0)
        sd = norm(ankle - knee)
        leg = [
            cone(hip, knee, 8.0, 5.4, "pants", base, 2.2),
            ell(hip + (knee-hip)*0.38 + v(0,0,1.6), (6.0,11.5,5.6), "pants", base, basis_along(knee-hip), 2.0),
            cone(knee, knee + sd*9, 5.5, 6.0, "pants", base+1, 1.6),
            cone(knee + sd*9, ankle - sd*5, 6.0, 4.2, "pants", base+1, 1.6),
            cone(knee + sd*11, ankle, 6.0, 4.4, "boots", base+2, 0.4),
            ell(knee + sd*11.5, (6.8,2.0,6.8), "leather", base+3, basis_along(sd), 0.1),
            cone(ankle + fyaw @ rot_x(P.get("fpitch_"+key, 0.0)) @ v(0,-2.0,-1), ankle + fyaw @ rot_x(P.get("fpitch_"+key, 0.0)) @ v(0,-3.6,7.6), 4.8, 3.5, "boots", base+4, 1.2),
        ]
        grp(leg)

    # pinggul, sabuk, ikat pinggang merah
    Rm = rot_y((P["twist"] + P["hip_twist"])*0.5)
    sway = P.get("sash", 0.0)
    hips = [
        ell(pelvis + v(0,-1.0,0), (11.2,7.0,8.6), "pants", 90, Rp, 2.0),
        ell(pelvis + v(0,4.4,0), (10.6,3.5,8.6), "sash", 91, Rm, 0.4),
        ell(pelvis + v(0,1.6,0), (11.4,2.2,9.2), "leather", 92, Rp, 0.3),
        ell(pelvis + Rp @ v(0,1.7,9.0), (3.2,2.6,1.4), "metal", 93, Rp, 0.1),
    ]
    k0 = pelvis + Rp @ v(7.5,3.2,6.4); k1 = k0 + v(sway*0.5,-8.5,1.8); k2 = k1 + v(sway,-9.0,0.2)
    hips += [ell(k0, (3.0,2.6,2.4), "sash", 94, Rp, 0.4),
             cone(k0, k1, 2.0, 2.7, "sash", 95, 0.6), cone(k1, k2, 2.7, 1.3, "sash", 95, 0.6)]
    grp(hips)

    eyes = [(Hd(sx*3.0, 0.3, 7.35), sx) for sx in (1,-1)]
    brows = [(Hd(sx*3.0, 2.7, 7.5), sx) for sx in (1,-1)]
    mouth = Hd(0,-4.6,7.2)
    fwd = Rh @ v(0,0,1)
    return groups, eyes, brows, mouth, fwd

# ---------------- render ----------------
def render(pose, direction):
    groups, eyes, brows, mouth, fwd = build(pose)
    R = rot_x(PITCH) @ rot_y(math.radians(YAW[direction]))      # dunia -> kamera
    Ri = R.T
    bounds = []
    for g in groups:
        pts, rr = [], []
        for p in g:
            if p.kind == "c": pts += [p.a, p.b]; rr += [p.r1, p.r2]
            else: pts.append(p.a); rr.append(float(p.rad.max()))
        pts = np.array(pts); c = (pts.max(0)+pts.min(0))/2
        bounds.append((c.astype(np.float32), float((np.linalg.norm(pts-c,axis=1)+np.array(rr)).max())+1))

    def field(P, want=False):
        n = len(P); d = np.full(n, 1e4, np.float32)
        best = np.full(n, 1e4, np.float32) if want else None
        mat = np.zeros(n, np.int8) if want else None
        part = np.zeros(n, np.int16) if want else None
        for g, (c, r) in zip(groups, bounds):
            q = P - c; bd = np.sqrt((q*q).sum(1)) - r
            near = np.nonzero(bd < 4.0)[0]
            far = bd >= 4.0
            d[far] = np.minimum(d[far], bd[far])
            if not len(near): continue
            Q = P[near]; acc = d[near]
            for p in g:
                di = sdf(p, Q)
                h = np.clip(0.5 + 0.5*(acc - di)/p.k, 0, 1)
                acc = acc + (di - acc)*h - p.k*h*(1-h)
                if want:
                    # pakaian/aksesori menang tipis atas kulit supaya pinggirannya tegas
                    bias = 0.0 if p.mat == "skin" else 0.25
                    w = di - bias < best[near]
                    idx = near[w]
                    best[idx] = di[w] - bias; mat[idx] = MNAMES.index(p.mat); part[idx] = p.part
            d[near] = acc
        return (d, mat, part) if want else d

    # kamera ortografis: layar x = X kamera, layar y = -Y kamera; titik tumpu tanah di (FOOT_X, FOOT_Y)
    xs, ys = np.meshgrid(np.arange(W)+0.5, np.arange(H)+0.5)
    cx = (xs - FOOT_X).ravel().astype(np.float32); cy = (FOOT_Y - ys).ravel().astype(np.float32)
    N = W*H; z = np.full(N, 90.0, np.float32); hit = np.zeros(N, bool); alive = np.arange(N)
    for _ in range(110):
        if not len(alive): break
        k = persp(z[alive])
        Pc = np.stack([cx[alive]*k, EYE + (cy[alive]-EYE)*k, z[alive]], 1); Pw = Pc @ R   # = Ri * Pc
        d = field(Pw)
        h = d < 0.08; hit[alive[h]] = True
        z[alive] -= np.maximum(d*0.75, 0.06)
        alive = alive[(~h) & (z[alive] > -90)]
    idx = np.nonzero(hit)[0]
    k = persp(z[idx])
    Pc = np.stack([cx[idx]*k, EYE + (cy[idx]-EYE)*k, z[idx]], 1); Pw = Pc @ R
    _, mat, part = field(Pw, True)
    e = 0.35; nrm = np.zeros_like(Pw)
    for k in ((1,-1,-1), (-1,-1,1), (-1,1,-1), (1,1,1)):
        kv = v(*k); nrm += kv*field(Pw + kv*e)[:,None]
    nrm /= np.linalg.norm(nrm, axis=1)[:,None] + 1e-9
    nc = nrm @ Ri                              # normal di ruang kamera (cahaya tetap di layar)
    L = norm(v(-0.55, 0.68, 0.50)); Lw = L @ R
    dif = np.clip(nc @ L, -1, 1)
    ao = np.clip((field(Pw + nrm*2.5))/2.5, 0, 1)*0.5 + np.clip(field(Pw + nrm*6.0)/6.0, 0, 1)*0.5
    sh = np.ones(len(idx), np.float32); t = np.full(len(idx), 1.6, np.float32); act = np.arange(len(idx))
    for _ in range(26):
        if not len(act): break
        d = field(Pw[act] + Lw*t[act][:,None])
        blocked = d < 0.05; sh[act[blocked]] = 0
        t[act] += np.maximum(d, 0.7); act = act[(~blocked) & (t[act] < 55)]
    light = 0.20 + 0.66*np.clip(dif, 0, 1)*(0.45 + 0.55*sh) + 0.22*ao - 0.10*(1-ao)
    spec = np.clip(nc @ norm(L + v(0,0,1)), 0, 1)**18
    rim = ((nc[:,0] > 0.72) & (nc[:,2] < 0.55)).astype(np.float32)
    light += rim*0.14
    lvl = np.digitize(light, [0.25, 0.39, 0.54, 0.73]).astype(np.int8)          # 0..4
    lvl[(spec*sh > 0.95) & (lvl >= 4)] = 5
    metal = mat == MNAMES.index("metal"); lvl[metal & (spec > 0.35)] = 5

    M = np.full(N, -1, np.int8); Lv = np.zeros(N, np.int8); Pt = np.zeros(N, np.int16); Z = np.full(N, -1e4, np.float32)
    M[idx] = mat; Lv[idx] = lvl; Pt[idx] = part; Z[idx] = z[idx]
    M, Lv, Pt, Z = [a.reshape(H, W) for a in (M, Lv, Pt, Z)]

    # bersihin piksel nyasar: level yang sendirian ikut tetangganya
    L2 = Lv.copy()
    for y in range(1, H-1):
        for x in range(1, W-1):
            if M[y,x] < 0 or Lv[y,x] == 5: continue
            nb = [Lv[j,i] for j,i in ((y-1,x),(y+1,x),(y,x-1),(y,x+1)) if M[j,i] == M[y,x]]
            if len(nb) >= 3 and all(n != Lv[y,x] for n in nb): L2[y,x] = sorted(nb)[len(nb)//2]
    Lv = L2

    # garis dalam: beda kedalaman, batas bahan, dan batas otot
    line = np.zeros((H,W), np.int8)
    for dy, dx in ((0,1),(1,0),(0,-1),(-1,0)):
        Mn = np.roll(M,(dy,dx),(0,1)); Zn = np.roll(Z,(dy,dx),(0,1)); Pn = np.roll(Pt,(dy,dx),(0,1)); Ln = np.roll(Lv,(dy,dx),(0,1))
        both = (M >= 0) & (Mn >= 0)
        line[both & (Zn - Z > 4.5)] = 3                                    # bagian di depannya -> garis tegas
        line[both & (Mn != M) & (Zn >= Z) & (line < 2)] = 2
        crease = both & (Mn == M) & (Pn != Pt) & (Zn - Z > 0.05) & (dy + dx > 0) & (Lv <= Ln)
        line[crease & (line < 1)] = 1

    img = np.zeros((H,W,4), np.uint8)
    for i, name in enumerate(MNAMES):
        m = M == i
        lv = Lv.astype(int).copy()
        lv[line == 1] -= 1; lv[line == 2] -= 2
        img[m, :3] = MATS[name][np.clip(lv[m], 0, 5)]; img[m, 3] = 255
        img[m & (line == 3), :3] = MATS[name][0]
    # outline luar 1 px
    solid = M >= 0
    ring = np.zeros_like(solid)
    for dy, dx in ((0,1),(1,0),(0,-1),(-1,0)): ring |= np.roll(solid,(dy,dx),(0,1))
    ring &= ~solid
    img[ring, :3] = OUT; img[ring, 3] = 255

    # wajah: digambar per piksel, cuma kalau menghadap kamera & tidak ketutup
    fc = R @ fwd
    skin = MNAMES.index("skin")
    def proj(p):
        c = R @ p; k = persp(c[2])
        return int(math.floor(FOOT_X + c[0]/k)), int(math.floor(FOOT_Y - (EYE + (c[1]-EYE)/k))), float(c[2])
    def put(x, y, col, depth):
        if 0 <= x < W and 0 <= y < H and M[y,x] == skin and Z[y,x] < depth + 2.6: img[y,x,:3] = hx(col)
    if fc[2] > -0.15:
        side_view = abs(fc[2]) < 0.45
        for (ep, sx), (bp, _) in zip(eyes, brows):
            x, y, dpt = proj(ep)
            inward = -1 if (R @ (ep - (eyes[0][0]+eyes[1][0])/2))[0] > 0 else 1
            if side_view: inward = -1 if fc[0] > 0 else 1
            put(x, y, "181014", dpt); put(x+inward, y, "fff4e8", dpt); put(x-inward, y, "181014", dpt)
            put(x, y+1, "885848", dpt)
            bx, by, bd = proj(bp)
            for o, dy in ((-1,-0), (0,0), (1,1)):
                put(bx + o*inward, by + dy, "261c20", bd)
        x, y, dpt = proj(mouth)
        for o in ((-1,0,1) if not side_view else (0, 1 if fc[0] < 0 else -1)):
            put(x+o, y, "885848", dpt)
    if "swing" in pose:           # jejak ayunan: garis kecepatan dari posisi ancang-ancang ke kepalan
        body = img.copy()
        if len(pose["swing"]) == 2:
            start, power = pose["swing"]
            swing_fx(img, proj(v(*start))[:2], proj(v(*pose["fist_"+pose.get("arm","r")]))[:2], power)
        else:                     # lengkung (uppercut): awal, titik kendali, sampai t kepalan sekarang
            start, ctrl, t_now, power = pose["swing"]
            arc_fx(img, [proj(v(*bezier(start, ctrl, UP_END, t)))[:2]
                         for t in np.linspace(max(t_now - 0.85*power, 0), t_now - 0.10, 40)], power)
    if "swing" in pose and direction == "up":   # dari belakang jejaknya ada di depan badan, jadi ketutup punggung
        behind = body[...,3] > 0; img[behind] = body[behind]
    return Image.fromarray(img, "RGBA")

def swing_fx(img, tail, head, power):
    tail, head = np.array(tail, float), np.array(head, float)
    d = head - tail; n = float(np.linalg.norm(d))
    u = d/n if n > 1 else np.array((0.0, 1.0))
    length = max(n, 34.0)                      # tampak depan/belakang lintasannya pendek: ekornya dipanjangin
    side = np.array((-u[1], u[0]))
    #        geser, mulai, selesai (jarak di belakang kepalan), tebal
    for off, far, near, wid in ((-17, 0.70, 0.22, 2), (-13, 1.10, 0.05, 4), (-9, 1.35, 0.10, 5), (-5, 1.20, 0.28, 3),
                                (-1, 0.95, 0.45, 2), (4, 1.25, 0.20, 3), (8, 1.40, 0.08, 5), (13, 1.05, 0.14, 4),
                                (17, 0.65, 0.20, 2)):
        a, b = length*far*(0.45 + 0.55*power), length*near
        steps = int(max(a - b, 0)*2)
        for i in range(steps):
            t = i/max(steps-1, 1)             # 0 = ekor, 1 = ujung dekat kepalan
            c = head - u*(a + (b - a)*t) + side*off
            w = max(1, round(wid*t*power))
            col = "ffffff" if t > 0.35 else "dfe6f2"
            for k in range(w):
                px_dot(img, c + side*(k - (w-1)/2), col)
    # dua sabit "hentakan angin" melengkung di depan kepalan
    for radius, half, thick in ((13, 75, 5), (21, 55, 3)):
        for ang in np.linspace(-half, half, 160):
            r = math.radians(ang); fade = 1 - abs(ang)/half
            ray = u*math.cos(r) + side*math.sin(r)
            for k in range(max(1, round(thick*fade*power))):
                px_dot(img, head - u*3 + ray*(radius - k), "ffffff")

def px_dot(img, c, col):
    x, y = int(c[0]), int(c[1])
    if 1 <= x < W-1 and 1 <= y < H-1: img[y, x] = (*hx(col), 255)

def bezier(a, c, b, t):
    return tuple((1-t)*(1-t)*x + 2*(1-t)*t*y + t*t*z for x, y, z in zip(a, c, b))

def arc_fx(img, pts, power):
    pts = np.array(pts, float)
    ext = pts[0] - (pts[min(6, len(pts)-1)] - pts[0])*1.3          # ekor dipanjangin dikit
    pts = np.vstack([np.linspace(ext, pts[0], 9)[:-1], pts])
    for off, first, wid in ((-13, 0.40, 2), (-9, 0.30, 3), (-5, 0.05, 2), (7, 0.25, 3), (11, 0.45, 2), (15, 0.55, 2)):
        for i in range(int(first*len(pts)), len(pts)-1):
            d = pts[i+1] - pts[i]; n = float(np.linalg.norm(d))
            if n < 1e-6: continue
            side = np.array((-d[1], d[0]))/n; t = i/(len(pts)-1)
            w = max(1, round(wid*t*power))
            col = "ffffff" if t > 0.35 else "dfe6f2"
            for j in range(int(n*2)+1):
                c = pts[i] + d*(j/(int(n*2)+1)) + side*off
                for k in range(w):
                    px_dot(img, c + side*(k - (w-1)/2), col)

# ---------------- animasi ----------------
def base_pose():
    return dict(pelvis=(0,58.3,0), hip_twist=0.0, twist=0.0, lean=0.02,
                hand_l=(21,55,3), hand_r=(-21,55,3), elbow_l=(0.6,0,-1), elbow_r=(-0.6,0,-1),
                foot_l=(10,0,1), foot_r=(-10,0,-1))

def idle(n=8):
    out = []
    for i in range(n):
        t = i/n*2*math.pi; b = (1 - math.cos(t))/2
        p = base_pose(); p["breath"] = b*1.3; p["pelvis"] = (0, 58.6 - b*0.9, 0)
        p["hand_l"] = (21 + b*1.4, 55 + math.sin(t-0.7)*0.9, 3 + math.sin(t)*0.8)
        p["hand_r"] = (-21 - b*1.4, 55 + math.sin(t-0.7)*0.9, 3 + math.sin(t)*0.8)
        p["sh_l"] = p["sh_r"] = b*1.1
        p["head_pitch"] = math.sin(t-0.5)*0.035
        p["sash"] = math.sin(t-1.2)*1.0
        out.append(p)
    return out

def walk(n=8):
    out = []; stride = 13.0
    for i in range(n):
        u = i/n
        def foot(ph, side):
            ph %= 1.0
            if ph < 0.5:                      # menapak: mundur dengan kecepatan tetap (gak meluncur)
                return (side*7.5, 0.0, stride - 4*stride*ph)
            s = (ph-0.5)/0.5
            return (side*7.5, math.sin(math.pi*s)*9.0, -stride + 2*stride*(1-math.cos(math.pi*s))/2)
        p = base_pose(); c = math.cos(2*math.pi*u); s = math.sin(2*math.pi*u)
        p["foot_l"] = foot(u, 1); p["foot_r"] = foot(u+0.5, -1)
        p["pelvis"] = (math.sin(2*math.pi*u)*1.4, 57.9 + abs(s)*1.6, 0)
        p["hip_twist"] = -0.13*c; p["twist"] = 0.17*c; p["lean"] = 0.09
        p["hand_l"] = (19.5, 57 + max(0,-c)*6, -c*16 + 2); p["hand_r"] = (-19.5, 57 + max(0,c)*6, c*16 + 2)
        p["sh_l"] = max(0,-c)*1.2; p["sh_r"] = max(0,c)*1.2
        p["head_pitch"] = -0.04 + abs(s)*0.03
        p["sash"] = -s*2.4
        out.append(p)
    return out

def run(n=10):
    # sprint 10 frame. Kanan = i+5. (z kaki, tinggi kaki, ujung nunduk). Per langkah: mendarat, menekan, dorong, TERBANG, siap mendarat.
    # kaki depan: lutut naik waktu terbang, lalu menjulur (ujung sepatu naik) siap mendarat
    LEG = [(12,0,-0.1), (-3,0,0), (-25,2,0.6), (-28,13,0.7), (-20,18,0.6), (-11,19,0.4), (7,25,0.1), (18,24,0), (21,24,0), (25,8,-0.35)]
    HIP_Y = [55.0, 55.5, 57.5, 64.0, 61.0]     # terlontar naik lalu turun buat mendarat
    LEAN  = [0.48, 0.48, 0.50, 0.50, 0.48]
    HEAD  = [-0.13, -0.11, -0.13, -0.13, -0.12]
    SHO   = [-1.3, 0.5, 0.0, 0.0, 0.0]         # sentakan pas napak
    CHEST = [1.3, 0.1, 0.6, 0.8, 0.5]
    SASH  = [-2.5, 2.5, 1.5, 0.0, -1.0]
    UPPER, FORE = 19.5, 18.0
    out = []
    for i in range(n):
        c = math.cos(2*math.pi*(i-2.5)/n); fl = (1+c)/2      # tangan kiri paling depan waktu lutut kanan naik
        p = base_pose()
        for key, side, k in (("l",1,i), ("r",-1,(i+5) % n)):
            z, y, fp = LEG[k]; p["fpitch_"+key] = fp
            p["foot_"+key] = (side*6.5, y, z); p["fyaw_"+key] = side*0.05
        h = i % 5; st = 1 if i < 5 else -1          # st = sisi kaki tumpu
        p["pelvis"] = (0, HIP_Y[h], 0); p["head_drop"] = (0.4, 1.5, 0.0, 0.0, 0.0)[h]   # kepala telat 1 frame
        p["lean"] = LEAN[h]; p["hip_twist"] = -0.08*c; p["twist"] = 0.08*c
        p["head_yaw"] = -p["twist"]*0.35; p["head_pitch"] = HEAD[h]
        p["breath"] = CHEST[h]; p["thumb_up"] = True
        p["sash"] = SASH[h]*st
        Rc = rot_y(p["twist"]) @ rot_x(p["lean"])
        waist = v(*p["pelvis"]) + Rc @ v(0,10,0)
        for key, side, f in (("l",1,fl), ("r",-1,1-fl)):
            p["sh_"+key] = f*0.6 + SHO[h]
            sh = waist + Rc @ v(side*15.0, 23.5 + p["sh_"+key] + 0.25, -1.0)
            a = math.radians(-102 + 146*f); b = a + math.radians(48 + 42*f)   # belakang: siku agak buka biar tangan jauh ke belakang
            elbow = sh + norm(v(side*0.08, -math.cos(a), math.sin(a)))*UPPER
            wrist = elbow + norm(v(-side*0.05, -math.cos(b), math.sin(b)))*FORE
            p["hand_"+key] = tuple(float(q) for q in wrist)
            p["elbow_"+key] = tuple(float(q) for q in (elbow - sh))
            p["thumb_"+key] = (-side*0.2, math.sin(b), math.cos(b))   # pergelangan netral
        if h in (2, 3):      # dorong & lepas: kaki belakang LURUS, satu garis sama badan (tumit - pantat - kepala)
            key, side = ("l",1) if i < 5 else ("r",-1)
            Rh = rot_x(p["lean"]*0.35 + p["head_pitch"])
            kepala = waist + Rc @ v(0,29,0.5) + Rh @ v(0,10.6,1.2)
            u = kepala - v(*p["pelvis"]); u[0] = 0; u = norm(u)
            hip = v(*p["pelvis"]) + rot_y(p["hip_twist"]) @ v(side*6.6, -1.5, 0)
            foot = hip - u*52.9 - v(0,7.0,0)
            p["foot_"+key] = tuple(float(q) for q in foot)
            p["straight_"+key] = True; p["fpitch_"+key] = 0.8 if h == 2 else 0.5
        out.append(p)
    return out

# pukulan lurus berat tangan kanan; frame 4 = ayunan (smear), frame 5 = frame kena (hit).
# Dua animasi terpisah: pukul_kanan (pose asli) dan pukul (tangan kiri, hasil cermin).
# Kepalan digerakkan di satu garis lurus (X dan Y tetap, cuma Z yang maju), tangan kiri narik ke pinggang.
# Posisi kaki sama di semua frame (napak); kaki belakang cuma muter di tempat ikut pinggul.
PX, PY = -14.0, 68.0
CHEST_Y = 79.0                        # tinggi pukulan untuk arah kiri/kanan                  # garis pukulan: samping badan, setinggi rusuk bawah

def mirror(p):
    """Cerminkan pose kiri<->kanan (tangan, kaki, dan putaran badan ikut), jadi anatominya tetap utuh."""
    flip = lambda t: (-t[0], t[1], t[2])
    out = {}
    for k, val in p.items():
        nk = k[:-1] + {"l": "r", "r": "l"}[k[-1]] if k[-2:] in ("_l", "_r") else k
        if k.startswith(("pelvis", "hand", "fist", "elbow", "foot")): val = flip(val)
        elif k.startswith(("hip_twist", "twist", "head_yaw", "fyaw", "sash", "tilt")): val = -val
        elif k == "swing": val = (flip(val[0]), val[1])
        out[nk] = val
    out["arm"] = "l"
    return out

def punch_kanan(direction="down"):
    base = dict(foot_l=(11,0,11), foot_r=(-11,0,-11), fyaw_l=0.10, thumb_up=True,
                elbow_l=(0.5,-0.6,-1), elbow_r=(-0.5,-0.6,-1))
    def K(pz, py, hip, tw, lean, fr, fl, shz_r, shz_l, pivot, sash, breath=0.3, px=0.0):
        d = dict(base)
        d.update(pelvis=(px,py,pz), hip_twist=hip, twist=tw, lean=lean, fist_r=fr, fist_l=fl,
                 shz_r=shz_r, shz_l=shz_l, sh_r=0.4, sh_l=0.4, fyaw_r=pivot, sash=sash, breath=breath,
                 head_yaw=-0.35*tw, head_pitch=-0.3*lean)    # kepala tetap menghadap target
        return d
    guard = K( 0.0, 51.0, -0.22, -0.26, 0.10, (-11,77,19), ( 8,79,27),  0.0, 0.5, -0.55,  0.0)
    frames = [
        guard,
        K(-2.0, 49.0, -0.32, -0.45, 0.10, (PX,PY+3,8),  ( 9,79,30), -1.0, 1.5, -0.64, -0.8, 0.8),        # mulai tarik
        K(-4.5, 46.5, -0.44, -0.66, 0.11, (PX,PY,0),    (10,78,31), -2.5, 2.5, -0.74, -1.8, 1.3, -0.8),  # badan turun
        K(-5.5, 45.0, -0.50, -0.74, 0.12, (PX,PY,-3),   (10,78,31), -3.0, 2.5, -0.78, -2.4, 1.7, -1.0),  # ancang-ancang: beban di kaki belakang
        K(10.0, 45.5,  0.46,  0.66, 0.30, (PX,PY,65),   (19,66,8),   5.5,-1.5,  0.12, -5.0, 0.0,  1.0),  # KENA: beban pindah ke depan
        K(11.5, 44.5,  0.50,  0.72, 0.32, (PX,PY,67),   (19,65,8),   6.0,-2.0,  0.15,  0.5, 0.0,  1.2),  # badan ambles nahan benturan
        K( 8.5, 46.0,  0.34,  0.50, 0.26, (PX,PY,47),   (19,66,8),   3.0,-1.0, -0.05,  4.5, 0.2,  0.8),  # tarik balik, masih berat
        K( 5.5, 47.5,  0.15,  0.22, 0.20, (PX,PY,31),   (16,72,15),  1.0,-0.5, -0.25,  3.5),
        K( 2.5, 49.5, -0.07, -0.07, 0.13, (-13,73,22),  (11,77,21),  0.3, 0.2, -0.44,  1.5),
        K( 0.7, 50.6, -0.17, -0.20, 0.11, (-11.5,76,20),( 9,79,26),  0.0, 0.4, -0.52, -0.5),
    ]
    if direction in ("left", "right"):     # tampak samping: pukulan setinggi dada, lengan lurus mendatar
        for i, z in {1: 12, 2: 8, 3: 6, 4: 69, 5: 71, 6: 49, 7: 33}.items():
            frames[i]["fist_r"] = (PX, CHEST_Y, z)
        frames[8]["fist_r"] = (-13, CHEST_Y, 23)
    a, b = frames[3], frames[4]              # frame ayunan singkat sebelum kena: 70% jalan ke pose kena
    mix = lambda p, q: tuple(x + (y - x)*0.7 for x, y in zip(p, q)) if isinstance(p, tuple) else p + (q - p)*0.7
    smear = {k: (v0 if k.startswith(("foot", "fyaw_l", "elbow", "thumb")) else mix(v0, b[k])) for k, v0 in a.items()}
    frames.insert(4, smear)
    for i, power in ((4, 1.0), (5, 0.85), (6, 0.5)):    # ayunan, lalu memudar pas kena
        frames[i]["swing"] = (a["fist_r"], power)
    return frames[:7]                        # tanpa recovery: habis frame 6 langsung idle

# uppercut berat tangan kanan: 6 frame cepat; frame 4 = frame kena (hit), habis itu langsung idle
UP_LOW, UP_CTRL, UP_END = (-13.0, 61.0, 2.0), (-12.0, 60.0, 38.0), (-6.0, 102.0, 35.0)

def uppercut():
    base = dict(foot_l=(11,0,11), foot_r=(-11,0,-11), fyaw_l=0.10, thumb_up=True,
                elbow_l=(0.5,-0.6,-1), elbow_r=(-0.5,-0.8,-0.7))
    def K(pz, py, hip, tw, lean, fr, fl, shz_r, shz_l, pivot, sash, thumb, breath=0.3, sh_r=0.4):
        d = dict(base)
        d.update(pelvis=(0,py,pz), hip_twist=hip, twist=tw, lean=lean, fist_r=fr, fist_l=fl,
                 shz_r=shz_r, shz_l=shz_l, sh_r=sh_r, sh_l=0.4, fyaw_r=pivot, sash=sash, breath=breath,
                 thumb_r=thumb, head_yaw=-0.35*tw, head_pitch=-0.3*lean)
        return d
    neutral, supine = (0.45,1.0,0.0), (-0.6,0.3,-1.0)       # putaran lengan bawah: telapak pelan-pelan menghadap badan
    frames = [
        K( 0.0, 51.0, -0.22, -0.26, 0.10, (-11,77,19), ( 8,79,27),  0.0, 0.5, -0.55,  0.0, neutral),
        K(-1.0, 47.0, -0.30, -0.40, 0.17, (-13,68,9),  ( 9,79,30), -0.5, 1.5, -0.62, -0.8, (0.0,0.9,-0.4), 0.8),
        K(-2.0, 44.0, -0.38, -0.52, 0.23, UP_LOW,      (10,78,31), -1.5, 2.5, -0.70, -1.6, (-0.4,0.6,-0.8), 1.3),
        K(-2.0, 43.0, -0.42, -0.58, 0.25, (-13,59,1),  (10,77,31), -2.0, 2.5, -0.74, -2.0, supine, 1.7),
        K( 3.0, 49.0,  0.12,  0.08, 0.12, bezier(UP_LOW, UP_CTRL, UP_END, 0.62), (18,71,14), 1.5, 0.0, -0.25, 3.5, supine),
        K( 6.0, 52.5,  0.36,  0.48, 0.00, UP_END,      (19,68,5),   3.5,-1.5,  0.05,  4.0, supine, 0.0, 1.8),
        K( 6.5, 53.5,  0.42,  0.58,-0.04, (-8,110,32), (19,67,4),   4.0,-2.0,  0.08, -1.0, supine, 0.0, 2.4),
    ]
    dip, chamber, drive, hit = frames[1], frames[3], frames[4], frames[5]
    def mix(a, b, t):        # pose antara; kaki & arah siku tetap
        f = lambda p, q: tuple(x + (y - x)*t for x, y in zip(p, q)) if isinstance(p, tuple) else p + (q - p)*t
        return {k: (v0 if k.startswith(("foot", "fyaw_l", "elbow", "thumb_up")) else f(v0, b[k])) for k, v0 in a.items()}
    rise = mix(chamber, drive, 0.5); rise["fist_r"] = bezier(UP_LOW, UP_CTRL, UP_END, 0.32)
    settle = mix(hit, frames[6], 0.35); settle["fist_r"] = (-6.0, 103.5, 35.0)    # nahan benturan, lengan gak naik lagi
    out = [dip, chamber, rise, drive, hit, settle]
    for p in (hit, settle):                  # kepalan lebih tinggi: siku tetap di bawah, gak melebar ke samping
        p["elbow_r"] = (-0.15, -1.0, -0.5)
    for k, t, power in ((2, 0.32, 0.8), (3, 0.62, 1.0), (4, 1.0, 1.0), (5, 1.0, 0.4)):
        out[k]["swing"] = (UP_LOW, UP_CTRL, t, power)
    return out

def punch(direction="down"):          # straight kiri = straight kanan yang dicerminkan
    out = [mirror(p) for p in punch_kanan(direction)]
    for p in out:     # kuda-kuda gak ikut dicermin: kaki kiri tetap di depan, sama kayak straight kanan & uppercut
        p.update(foot_l=(11,0,11), foot_r=(-11,0,-11), fyaw_l=0.10, fyaw_r=-0.55)
    return out

ANIMS = {"idle": (idle, [160]*8), "jalan": (walk, [110]*8), "lari": (run, [70]*10),
         "uppercut": (uppercut, [45,80,30,30,70,90]),
         "pukul": (punch, [40,30,30,60,20,40,60]),
         "pukul_kanan": (punch_kanan, [40,30,30,60,20,40,60])}

if __name__ == "__main__":
    # bikin ulang semua sheet: baris = depan, belakang, kiri, kanan; frame 192x192
    out = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "src", "Aset", "Pendekar")
    os.makedirs(out, exist_ok=True)
    for name, (make, _) in ANIMS.items():
        frames = make()
        per_dir = {d: make(d) if name.startswith("pukul") else frames for d in ROWS}
        sheet = Image.new("RGBA", (W*len(frames), H*4))
        for r, d in enumerate(ROWS):
            for i, pose in enumerate(per_dir[d]):
                sheet.paste(render(pose, d), (i*W, r*H))
        sheet.save(os.path.join(out, name + ".png"))
        print(name, len(frames), "frame")
