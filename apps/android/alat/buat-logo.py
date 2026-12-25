#!/usr/bin/env python3
"""Logo HFDZ Dev, satu sumber untuk semuanya.

Huruf H-nya tombol jeda (dua tiang) dan tombol putar (segitiga). Dari bentuk di
sini dibuat: ikon layar awal Android, jalur huruf untuk animasi pembuka
(LogoHfdz.kt), dan berkas logo siap pakai di toko/logo.

Jalankan: python3 alat/buat-logo.py   (butuh cairosvg)
"""
import math
from pathlib import Path

import cairosvg

AKAR = Path(__file__).resolve().parent.parent
RES = AKAR / "app/src/main/res"
KOTLIN = AKAR / "app/src/main/kotlin/com/pixelmatrix/game/pembuka/LogoHfdz.kt"
LOGO = AKAR / "toko/logo"

ORANYE, PUTIH, GELAP, ABU = "#FF8A1F", "#FFFFFF", "#0E1014", "#A5AAB8"


def jalur(titik, r=3.0):
    """Poligon dengan sudut dibulatkan sedikit."""
    d = []
    for i, (x, y) in enumerate(titik):
        a, b = titik[i - 1], titik[(i + 1) % len(titik)]
        la, lb = math.hypot(a[0] - x, a[1] - y), math.hypot(b[0] - x, b[1] - y)
        k = min(r, la / 2, lb / 2)
        d.append(f"{'L' if i else 'M'}{x + (a[0] - x) / la * k:.2f},{y + (a[1] - y) / la * k:.2f}")
        d.append(f"Q{x:.2f},{y:.2f} {x + (b[0] - x) / lb * k:.2f},{y + (b[1] - y) / lb * k:.2f}")
    return "".join(d) + "Z"


def geser(titik, dx, dy=0.0):
    return [(x + dx, y + dy) for x, y in titik]


def kotak(x0, y0, x1, y1):
    return [(x0, y0), (x1, y0), (x1, y1), (x0, y1)]


# Kisi setinggi 100. Kemiringan segitiga dipakai lagi di potongan F, D, dan Z.
TIANG_KIRI, TIANG_KANAN = kotak(0, 0, 24, 100), kotak(66, 0, 90, 100)
PUTAR = [(24, 20), (67.5, 50), (24, 80)]
F = [(0, 0), (68, 0), (58.5, 23), (24, 23), (24, 40), (56, 40), (47, 62), (24, 62), (24, 100), (0, 100)]
D = [(0, 0), (47, 0), (80, 23.5), (80, 76.5), (47, 100), (0, 100)]
D_DALAM = [(24, 23), (24, 77), (40, 77), (56, 65.5), (56, 34.5), (40, 23)]
Z = [(9, 0), (76, 0), (76, 21), (32, 77), (76, 77), (66.5, 100), (0, 100), (0, 79), (44, 23), (0, 23)]
X_F, X_D, X_Z, LEBAR = 107, 184, 272, 348

# DEV kecil, tinggi 22, di bawah tengah.
KD = [(0, 0), (11.3, 0), (20, 6.2), (20, 15.8), (11.3, 22), (0, 22)]
KD_DALAM = [(4.6, 4.6), (4.6, 17.4), (9.8, 17.4), (15.4, 13.4), (15.4, 8.6), (9.8, 4.6)]
KE = [(0, 0), (17, 0), (17, 4.6), (4.6, 4.6), (4.6, 8.7), (14.5, 8.7), (14.5, 13.3), (4.6, 13.3), (4.6, 17.4), (17, 17.4), (17, 22), (0, 22)]
KV = [(0, 0), (5.3, 0), (10.5, 14.2), (15.7, 0), (21, 0), (13, 22), (8, 22)]
X_KD, X_KE, X_KV, Y_DEV = 119.0, 165.0, 208.0, 126.0

HURUF = {
    "TIANG_KIRI": jalur(TIANG_KIRI),
    "TIANG_KANAN": jalur(TIANG_KANAN),
    "PUTAR": jalur(PUTAR),
    "F": jalur(geser(F, X_F)),
    "D": jalur(geser(D, X_D)) + jalur(geser(D_DALAM, X_D), 1.8),
    "Z": jalur(geser(Z, X_Z)),
    "KECIL_D": jalur(geser(KD, X_KD, Y_DEV), 0.6) + jalur(geser(KD_DALAM, X_KD, Y_DEV), 0.4),
    "KECIL_E": jalur(geser(KE, X_KE, Y_DEV), 0.6),
    "KECIL_V": jalur(geser(KV, X_KV, Y_DEV), 0.6),
}


def tulis(p, isi):
    p.parent.mkdir(parents=True, exist_ok=True)
    p.write_text(isi)


def bagian(nama, warna):
    return f'<path d="{HURUF[nama]}" fill="{warna}" fill-rule="evenodd"/>'


def tanda(tiang, putar):
    return bagian("TIANG_KIRI", tiang) + bagian("TIANG_KANAN", tiang) + bagian("PUTAR", putar)


def lengkap(tiang, putar, kecil):
    return tanda(tiang, putar) + "".join(bagian(n, tiang) for n in "FDZ") + "".join(bagian(f"KECIL_{n}", kecil) for n in "DEV")


def svg(kotak_lihat, isi, latar=None):
    x, y, w, h = kotak_lihat
    dasar = f'<rect x="{x}" y="{y}" width="{w}" height="{h}" fill="{latar}"/>' if latar else ""
    return f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="{x} {y} {w} {h}">{dasar}{isi}</svg>\n'


def main():
    # Layar awal Android: tanda jeda saja. Animasi pembuka melanjutkan dari sini,
    # jadi ukurannya harus sama dengan BESAR di Pembuka.kt (1,12 dp per satuan).
    s = 1.12
    tiang = "\n".join(f'        <path android:fillColor="{PUTIH}" android:pathData="{HURUF[n]}" />' for n in ("TIANG_KIRI", "TIANG_KANAN"))
    tulis(
        RES / "drawable/splash_ikon.xml",
        f"""<?xml version="1.0" encoding="utf-8"?>
<!-- Dibuat oleh alat/buat-logo.py. Jangan diubah langsung. -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="288dp" android:height="288dp"
    android:viewportWidth="288" android:viewportHeight="288">
    <group android:scaleX="{s}" android:scaleY="{s}" android:translateX="{144 - 45 * s:.2f}" android:translateY="{144 - 50 * s:.2f}">
{tiang}
    </group>
</vector>
""",
    )
    baris = "\n".join(f'    const val {n} = "{d}"' for n, d in HURUF.items())
    tulis(
        KOTLIN,
        f"""package com.pixelmatrix.game.pembuka

/** Jalur huruf logo HFDZ Dev. Dibuat oleh alat/buat-logo.py, jangan diubah langsung. */
internal object LogoHfdz {{
    const val LEBAR = {LEBAR}f
    const val TINGGI = {Y_DEV + 22}f

{baris}
}}
""",
    )

    penuh = (0, 0, LEBAR, Y_DEV + 22)
    LOGO.mkdir(parents=True, exist_ok=True)
    for nama, isi in {
        "hfdz-dev-terang": lengkap(PUTIH, ORANYE, ABU),
        "hfdz-dev-gelap": lengkap(GELAP, ORANYE, "#5B6070"),
    }.items():
        tulis(LOGO / f"{nama}.svg", svg(penuh, isi))
        cairosvg.svg2png(svg(penuh, isi).encode(), write_to=str(LOGO / f"{nama}.png"), output_width=2088)
    # Tanda H di tengah kotak persegi, cukup longgar untuk dipotong jadi lingkaran.
    for nama, isi, latar in (
        ("ikon-gelap", tanda(PUTIH, ORANYE), GELAP),
        ("ikon-oranye", tanda(PUTIH, GELAP), ORANYE),
    ):
        k = svg((45 - 100, 50 - 100, 200, 200), isi, latar)
        tulis(LOGO / f"{nama}.svg", k)
        cairosvg.svg2png(k.encode(), write_to=str(LOGO / f"{nama}.png"), output_width=1024)


if __name__ == "__main__":
    main()
