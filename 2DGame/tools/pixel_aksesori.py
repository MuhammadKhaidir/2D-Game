#!/usr/bin/env python3
"""
Turunkan render aksesori jadi grafik pixel 64x64. Bentuknya TIDAK digambar ulang: tiap pixel = rata-rata
kotak dari render aslinya, tepi dibikin keras, warna dijadiin palet datar tanpa dithering.

    python3 tools/pixel_aksesori.py [nama ...]        -> timpa src/drop/<nama>.png
"""
import sys
from pathlib import Path

import numpy as np
from PIL import Image

GRID = 64
NAMA = ("RibRing", "FangNecklace", "SpineBracelet", "RedSkullAmulet")


def _palet(rgb, jumlah):
    if len(rgb) == 0:
        return rgb
    baris = Image.fromarray(rgb[None, :, :], "RGB")
    hasil = baris.quantize(jumlah, method=Image.Quantize.MEDIANCUT, dither=Image.Dither.NONE)
    return np.asarray(hasil.convert("RGB"))[0]


def jadi_pixel(src, grid=GRID):
    im = src.convert("RGBA")
    if im.width % grid:                                     # 512 -> 512, 768 -> 768 (kelipatan 64)
        sisi = grid * max(1, round(im.width / grid))
        im = im.resize((sisi, sisi), Image.LANCZOS)
    a = np.asarray(im, dtype=np.float64)
    k = a.shape[0] // grid
    a = a.reshape(grid, k, grid, k, 4)
    alfa = a[..., 3]
    tutup = alfa.mean(axis=(1, 3))
    rgb = (a[..., :3] * alfa[..., None]).sum(axis=(1, 3)) / np.maximum(alfa.sum(axis=(1, 3)), 1)[..., None]
    isi = tutup >= 0.40 * 255
    warna = rgb.clip(0, 255).astype(np.uint8)[isi]

    # permata & mata (merah / biru / ungu) dapet palet sendiri, biar gak ketelen warna tulang & perunggu
    hsv = np.asarray(Image.fromarray(warna[None, :, :], "RGB").convert("HSV"))[0].astype(int)
    hue = hsv[:, 0] * 360 / 255
    permata = (hsv[:, 1] > 140) & ((hue < 14) | (hue > 180))
    datar = warna.copy()
    datar[~permata] = _palet(warna[~permata], 28)
    datar[permata] = _palet(warna[permata], 10)

    keluar = np.zeros((grid, grid, 4), np.uint8)
    keluar[isi, :3] = datar
    keluar[isi, 3] = 255
    return Image.fromarray(keluar, "RGBA")


def ubah(path):
    jadi_pixel(Image.open(path)).save(path)


if __name__ == "__main__":
    drop = Path(__file__).resolve().parent.parent / "src" / "drop"
    for nama in sys.argv[1:] or NAMA:
        ubah(drop / (nama + ".png"))
        print(nama, "ok")
