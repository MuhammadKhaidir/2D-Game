#!/usr/bin/env python3
"""
Zombie berotot: ukuran & siluet sama dengan zombie biasa, tanpa baju (celana doang), otot digambar rapi
pakai stempel pixel (terang = tonjolan, gelap = lekukan), cuma menimpa kulit.
Jalankan dari folder 2DGame: python3 tools/generate_zombie_berotot.py
"""
import numpy as np
from PIL import Image

from generate_zombie import SKIN, build

HEAD_H = 12                                 # tinggi kepala di frame player
TONE = {"H": (192, 214, 150), "M": SKIN[3], "S": (60, 84, 54)}
ART = {
    "Front": ["MHHSSHHM",                   # dada
              "HHHSSHHH",
              "SSSMMSSS",                   # garis bawah dada
              ".MHSSHM.",                   # perut kotak-kotak
              ".MSSSSM.",
              ".MHSSHM."],
    "Back":  ["HHMSSMHH",                   # pundak
              "MHHSSHHM",                   # belikat
              ".SMSSMS.",
              "..MSSM..",
              "...SS..."],
    "Right": ["..HHM",
              "..MHH",
              "..SSS",
              "...HM",
              "...SS",
              "...HM"],
}
ART["Left"] = [row[::-1] for row in ART["Right"]]


def muscle(img, direction, dead):
    if dead:
        return img
    a = np.array(img)
    ys, xs = np.where(a[:, :, 3] > 0)
    top = ys.min()
    cx = int(round(np.median(xs[ys < top + 6]) + 0.5))       # sumbu badan = sumbu kepala
    skin = set(SKIN[1:])
    rows = ART[direction]
    for dy, row in enumerate(rows):
        y = top + HEAD_H + dy
        for dx, c in enumerate(row):
            x = cx - len(row) // 2 + dx
            if c in TONE and y < 64 and 0 <= x < 64 and tuple(int(v) for v in a[y, x, :3]) in skin and a[y, x, 3]:
                a[y, x, :3] = TONE[c]
    return Image.fromarray(a)


if __name__ == "__main__":
    build("zombie_berotot_sheet.png", post=muscle, pants_only=True)
