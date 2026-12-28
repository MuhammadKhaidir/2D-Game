# Sprite "Death Manifestation": Red Skull dirender ulang TANPA KAKI (badan, panggul, tangan, kapak utuh).
# Cuma ujung bawah panggul yang dikaburin tipis. Jalankan dari folder 2DGame:  python3 tools/potong_spirit.py
import os, sys
from PIL import Image, ImageFilter
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import generate_juggernaut as G
import juggernaut_tengkorak as T

S, OUT = 192, 'src/Aset/RedSkullSpirit/'
tebasan_biasa = G.poses          # pose asli Juggernaut, sebelum diganti versi tengkorak
T.pasang(G)
pose_tengkorak = G.poses
G.poses = lambda anim: tebasan_biasa(anim) if anim == 'attack' else pose_tengkorak(anim)   # serang = basic attack Juggernaut
G.EYE = (255, 45, 30)
G.leg = lambda *a, **k: None
FRAMES = {'idle': [0], 'attack': list(range(8))}

def sheet(anim):
    return G.sheet(anim, True).convert('RGBA')

full = {a: sheet(a) for a in FRAMES}
# render kedua cuma badan, buat tahu letak panggul (tangan & kapak gak ikut dikaburin)
arm, axe, head = G.arm, G.axe, G.head
G.arm = lambda pts, side, target: target
G.axe = G.head = lambda *a, **k: None
badan = {a: sheet(a) for a in FRAMES}
# render ketiga cuma lengan, supaya tangan yang menggantung di depan panggul tetap tajam
G.arm, G.torso = arm, lambda *a, **k: None
lengan = {a: sheet(a) for a in FRAMES}

for anim, frames in FRAMES.items():
    out = Image.new('RGBA', (S * len(frames), S * 4))
    for d in range(4):
        for i, f in enumerate(frames):
            box = (f * S, d * S, (f + 1) * S, (d + 1) * S)
            img, mask = full[anim].crop(box), badan[anim].crop(box)
            bawah = mask.getbbox()[3]
            tangan = lengan[anim].crop(box)
            blur = img.filter(ImageFilter.GaussianBlur(1.2))
            for y in range(bawah - 9, min(S, bawah + 3)):
                t = max(0.0, min(1.0, (y - (bawah - 9)) / 10.0))
                for x in range(S):
                    if mask.getpixel((x, y))[3] and not tangan.getpixel((x, y))[3]:
                        r, g, b, a = blur.getpixel((x, y))
                        img.putpixel((x, y), (r, g, b, int(a * (1 - 0.65 * t))))
            out.paste(img, (i * S, d * S))
    out.save(OUT + anim + '.png')
    print(anim, 'ok')
