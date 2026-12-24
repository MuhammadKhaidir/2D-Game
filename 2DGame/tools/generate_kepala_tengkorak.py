#!/usr/bin/env python3
"""
Kepala tengkorak mata merah untuk player yang pakai Red Skull Amulet.

Bentuk, ukuran, dan gerakannya = kepala player sendiri di tiap frame (bukan tempelan sprite lain):
pixel kulit kepala diganti warna tulang dengan arsiran yang sama, lalu dikasih muka tengkorak.

    python3 tools/generate_kepala_tengkorak.py
Output: src/Aset/RedSkullHead/head_<state>_<arah>_<nomor>.png  (64x64, sejajar sama sprite body player)
"""
import os
import sys
from pathlib import Path

import numpy as np
from PIL import Image

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import generate_dread_armor as A            # noqa: E402  daftar frame player + pendeteksi kepala

OUT = Path(__file__).resolve().parent.parent / "src" / "Aset" / "RedSkullHead"

TERANG, SEDANG, BAYANG = (236, 228, 204, 255), (192, 178, 146, 255), (124, 108, 86, 255)
GARIS = (24, 24, 24, 255)                   # sama dengan garis tepi sprite player
LUBANG = (30, 18, 16, 255)
MERAH, MERAH_TUA = (255, 40, 28, 255), (165, 18, 14, 255)
TULANG = {(0xf8, 0xd8, 0xb8): TERANG, (0xd8, 0x98, 0x78): SEDANG, (0x88, 0x58, 0x48): BAYANG}
PUTIH_MATA = (0xf8, 0xf8, 0xf8)

# frame rebah (mata merem, gak bisa dideteksi): posisi rongga mata relatif pojok kiri-atas kepala
MATI = {1: [(2, 4), (7, 3)], 2: [(1, 4), (6, 4)]}


def geser_cocok(mask, body, cloth, cetak):
    """Cari posisi kepala di frame ini dengan cocokin pixel kepala diam (tahan frame yang ketutup lengan)."""
    bentuk, warna = cetak
    ys, xs = np.where(mask)
    ch, cw = bentuk.shape
    terbaik, hasil = -1, mask
    for y in range(max(ys.min() - 3, 0), min(ys.min() + 5, 64 - ch)):
        for x in range(max(xs.min() - 3, 0), min(xs.min() + 4, 64 - cw)):
            sama = bentuk & (body[y:y + ch, x:x + cw, :3] == warna).all(-1) & (cloth[y:y + ch, x:x + cw, 3] == 0)
            nilai = sama.sum() - 0.01 * (abs(y - ys.min()) + abs(x - xs.min()))
            if nilai > terbaik:
                m = np.zeros_like(mask)
                m[y:y + ch, x:x + cw] = bentuk
                terbaik, hasil = nilai, m & (body[..., 3] > 0) & (cloth[..., 3] == 0)
    return hasil


def lengkapi(mask, body, cloth, rebah):
    """Tutup bolong (putih mata) dan ikutin dagu/leher di bawah kepala biar gak ada kulit yang nongol."""
    out = mask.copy()
    for y in range(64):
        xs = np.where(mask[y])[0]
        if len(xs):
            out[y, xs.min():xs.max() + 1] = True
    # sisa kulit kepala yang nempel di pinggir siluet (pose miring) ikut jadi tulang
    kulit_body = np.zeros_like(mask)
    for k in TULANG:
        kulit_body |= (body[..., :3] == k).all(-1)
    kulit_body &= (body[..., 3] > 0) & (cloth[..., 3] == 0)
    batas = np.where(mask)[0].max()
    for _ in range(2):
        lebar = out | np.roll(out, 1, 0) | np.roll(out, -1, 0) | np.roll(out, 1, 1) | np.roll(out, -1, 1)
        if not rebah:
            lebar[batas + 1:] = False
        out |= lebar & kulit_body
    if rebah:
        return out
    ys, xs = np.where(mask)
    x0, x1, bawah = xs.min(), xs.max(), ys.max()
    for y in range(bawah + 1, min(bawah + 3, 64)):
        for x in range(x0 + 1, x1):
            kulit = tuple(int(v) for v in body[y, x, :3]) in TULANG
            if kulit and body[y, x, 3] > 0 and cloth[y, x, 3] == 0 and out[y - 1, max(x - 1, 0):x + 2].any():
                out[y, x] = True
    return out


def titik(out, mask, x, y, warna):
    if 0 <= x < 64 and 0 <= y < 64 and mask[y, x]:
        out[y, x] = warna


def rongga(out, mask, x0, y0, mata_x, mata_y, hidup=True):
    """Rongga mata 3x3 dengan bara merah 1x2 (ukuran sama dengan mata player)."""
    for y in range(y0, y0 + 3):
        for x in range(x0, x0 + 3):
            titik(out, mask, x, y, LUBANG)
    titik(out, mask, mata_x, mata_y, MERAH if hidup else MERAH_TUA)
    titik(out, mask, mata_x, mata_y + 1, MERAH_TUA if hidup else LUBANG)


def kepala(body, mask, state, arah, idx):
    out = np.zeros((64, 64, 4), np.uint8)
    for kulit, tulang in TULANG.items():
        out[mask & (body[..., :3] == kulit).all(-1)] = tulang
    out[mask & (out[..., 3] == 0)] = GARIS                      # garis dalam / sisa detail muka
    ys, xs = np.where(mask)
    x0, x1, y0 = xs.min(), xs.max(), ys.min()

    if arah != "up":
        # tengkorak gak punya telinga: ratain sisa bayangan telinga/alis di bagian dalam kepala
        dalam = mask & np.roll(mask, 1, 0) & np.roll(mask, -1, 0) & np.roll(mask, 1, 1) & np.roll(mask, -1, 1)
        for warna in (BAYANG, GARIS):
            out[dalam & (out == warna).all(-1)] = SEDANG

    rebah = state == "dead" and idx in MATI and arah != "up"
    if rebah:
        for ex, ey in MATI[idx]:
            if arah == "right":
                ex = (x1 - x0) - ex - 1
            rongga(out, mask, x0 + ex - 1, y0 + ey - 1, x0 + ex, y0 + ey, hidup=False)
        return out

    putih = mask & (body[..., :3] == PUTIH_MATA).all(-1)
    wy, wx = np.where(putih)

    if arah in ("down", "up"):
        # tengkorak gak punya daun telinga: kolom paling pinggir dijadiin garis tepi
        for y in range(y0 + 5, ys.max() + 1):
            for x in (x0, x1):
                titik(out, mask, x, y, GARIS)

    if arah == "up":
        tengah = (x0 + x1) // 2
        for dx, dy in ((1, 1), (1, 2), (2, 3), (1, 4)):          # retakan sambungan tempurung
            titik(out, mask, tengah + dx, y0 + dy, SEDANG)
        for x in range(tengah - 2, tengah + 4):                   # dasar tengkorak
            titik(out, mask, x, ys.max() - 1, BAYANG)
        return out

    if len(wx) == 0:
        return out
    ey = wy.min()

    if arah == "down":
        kiri, kanan = wx.min(), wx.max()                          # putih mata kiri & kanan
        rongga(out, mask, kiri - 1, ey - 1, kiri + 1, ey)
        rongga(out, mask, kanan - 1, ey - 1, kanan - 1, ey)
        for y in range(ey + 2, ys.max() + 1):                     # pipi masuk ke rahang yang lebih sempit
            baris = np.where(mask[y])[0]
            if len(baris) > 4:
                for x in (baris.min() + 1, baris.max() - 1):
                    if x < kiri or x > kanan:
                        titik(out, mask, x, y, GARIS)
        tengah = (kiri + kanan) // 2
        for x in (tengah, tengah + 1):
            titik(out, mask, x, ey + 2, LUBANG)                    # hidung
        for i, x in enumerate(range(kiri, kanan + 1)):            # gigi
            jarak = min(i, kanan - kiri - i)
            titik(out, mask, x, ey + 3, TERANG if jarak % 2 == 0 else LUBANG)
        return out

    hadap = -1 if arah == "left" else 1                           # arah muka
    ex = wx[0]
    rongga(out, mask, ex - 1, ey - 1, ex, ey)
    baris = xs[ys == min(ey + 1, ys.max())]
    ujung = baris.min() if hadap < 0 else baris.max()
    titik(out, mask, ujung - hadap, ey + 1, LUBANG)               # lubang hidung
    for i in range(5):                                            # deretan gigi
        titik(out, mask, ex + hadap * (1 - i), ey + 2, TERANG if i % 2 == 0 else LUBANG)
    for i in range(3):                                            # garis rahang naik ke belakang
        titik(out, mask, ex - hadap * (3 + i), ey + 1 - i, BAYANG)
    return out


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    frames = []
    for state, arah, idx, body, cloth in A.states():
        mask, _ = A.head_mask(A.load(body), A.load(cloth))
        b = np.array(A.load(body).convert("RGBA"))
        c = np.array(A.load(cloth).convert("RGBA"))
        frames.append((state, arah, idx, mask, b, c))
    cetak = {}
    for state, arah, idx, mask, b, c in frames:
        if state == "idle":
            ys, xs = np.where(mask)
            kotak = np.s_[ys.min():ys.max() + 1, xs.min():xs.max() + 1]
            cetak[arah] = (mask[kotak], b[kotak][..., :3])
    for state, arah, idx, mask, b, c in frames:
        rebah = state == "dead" and idx > 0
        if not rebah:
            mask = geser_cocok(mask, b, c, cetak[arah])
        out = kepala(b, lengkapi(mask, b, c, rebah), state, arah, idx)
        Image.fromarray(out, "RGBA").save(OUT / f"head_{state}_{arah}_{idx + 1}.png", optimize=True)
    print("ok", len(list(OUT.glob("*.png"))))


if __name__ == "__main__":
    main()
