#!/usr/bin/env python3
"""Foto profil dan banner YouTube HFDZ Dev, dari bentuk logo di buat-logo.py.

Jalankan: python3 alat/buat-youtube.py   (butuh cairosvg)
"""
import importlib.util
from pathlib import Path

import cairosvg

SINI = Path(__file__).resolve().parent
spek = importlib.util.spec_from_file_location("logo", SINI / "buat-logo.py")
L = importlib.util.module_from_spec(spek)
spek.loader.exec_module(L)
KELUAR = L.LOGO / "youtube"


def simpan(nama, svg, lebar):
    cairosvg.svg2png(svg.encode(), write_to=str(KELUAR / f"{nama}.png"), output_width=lebar)


def persegi(lebar_isi, tinggi_isi, isi, sisi):
    """Isi di tengah persegi; `sisi` cukup besar supaya sudutnya tetap di dalam lingkaran."""
    return L.svg((lebar_isi / 2 - sisi / 2, tinggi_isi / 2 - sisi / 2, sisi, sisi), isi, L.GELAP)


# Tinggi batang di kiri dan kanan logo, dari dalam ke luar (px). Seperti
# gelombang suara di penyunting video; batangnya tiang huruf H.
BATANG = [92, 168, 116, 236, 188, 132, 252, 172, 104, 216, 332, 208, 140, 96, 196, 284, 164, 120, 224, 136]
# Di HP hanya 1546 px di tengah yang terlihat; yang oranye jangan jatuh di tepinya.
SOROT = {3, 10, 15}


def banner():
    w, h, tengah = 2560, 1440, 720
    skala = 1.72
    lw, lt = L.LEBAR * skala, (L.Y_DEV + 22) * skala
    isi = ""
    for i, t in enumerate(BATANG):
        jarak = lw / 2 + 86 + i * 46
        warna = L.ORANYE if i in SOROT else "#242833"
        for x in (w / 2 - jarak - 24, w / 2 + jarak):
            isi += f'<rect x="{x:.1f}" y="{tengah - t / 2}" width="24" height="{t}" rx="4" fill="{warna}"/>'
    isi += f'<g transform="translate({w / 2 - lw / 2:.1f} {tengah - lt / 2:.1f}) scale({skala})">{L.lengkap(L.PUTIH, L.ORANYE, L.ABU)}</g>'
    return L.svg((0, 0, w, h), isi, L.GELAP)


KELUAR.mkdir(parents=True, exist_ok=True)
simpan("foto-profil-youtube", persegi(90, 100, L.tanda(L.PUTIH, L.ORANYE), 172), 1600)
simpan("foto-profil-youtube-tulisan", persegi(L.LEBAR, L.Y_DEV + 22, L.lengkap(L.PUTIH, L.ORANYE, L.ABU), 450), 1600)
simpan("banner-youtube", banner(), 2560)
