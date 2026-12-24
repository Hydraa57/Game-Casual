#!/usr/bin/env python3
"""Membuat semua ikon dari satu gambar: Piko, pixel kuning yang jadi maskot.

Keluarannya: lapisan ikon adaptif (VectorDrawable), ikon tema monokrom, ikon
splash, PNG lama untuk Android 7, dan ikon 512 px untuk Play Store.

Ikon lama (empat kotak merah/biru/kuning/hijau) sengaja tidak dipakai lagi:
susunannya nyaris sama dengan logo Microsoft, dan itu alasan penolakan Play
yang sangat mudah dihindari.

Jalankan: python3 alat/buat-ikon.py   (butuh cairosvg)
"""
from pathlib import Path

import cairosvg

AKAR = Path(__file__).resolve().parent.parent
RES = AKAR / "app/src/main/res"
TOKO = AKAR / "toko/grafis"

# Kanvas ikon adaptif 108x108; yang dijamin terlihat cuma lingkaran 66 di tengah.
KECIL = [  # x, y, sisi, warna
    (23.5, 60.5, 10.5, "#E43B44"),
    (74.5, 24.5, 10.5, "#4D9BE6"),
    (24.5, 27.5, 7.5, "#63C74D"),
    (77.0, 71.5, 7.5, "#F77622"),
    (39.0, 81.0, 6.0, "#FF6B9D"),
]
BX, BY, BS = 34.0, 33.0, 40.0  # badan Piko


def rr(x, y, w, h, r):
    """Path persegi sudut membulat, sah untuk SVG maupun VectorDrawable."""
    return (
        f"M{x + r:.2f},{y:.2f}h{w - 2 * r:.2f}a{r},{r} 0 0 1 {r},{r}v{h - 2 * r:.2f}"
        f"a{r},{r} 0 0 1 {-r},{r}h{-(w - 2 * r):.2f}a{r},{r} 0 0 1 {-r},{-r}v{-(h - 2 * r):.2f}"
        f"a{r},{r} 0 0 1 {r},{-r}z"
    )


def gelapkan(hex_, f):
    r, g, b = (int(hex_[i : i + 2], 16) for i in (1, 3, 5))
    if f < 0:
        return "#%02X%02X%02X" % tuple(int(c * (1 + f)) for c in (r, g, b))
    return "#%02X%02X%02X" % tuple(int(c + (255 - c) * f) for c in (r, g, b))


def senyum():
    x, y, u = BX + 12.0, BY + 23.0, 3.2
    return [(x, y, u, u), (x + u, y + u, u * 3, u), (x + u * 4, y, u, u)]


def lapisan_depan():
    """Daftar (path, isi) — isi: warna, atau (atas, bawah, y0, y1) untuk gradien."""
    out = []
    for x, y, s, c in KECIL:
        out.append((rr(x, y + s * 0.10, s, s, s * 0.26), gelapkan(c, -0.38)))
        out.append((rr(x, y, s, s * 0.94, s * 0.26), (gelapkan(c, 0.28), c, y, y + s)))
        out.append((rr(x + s * 0.18, y + s * 0.13, s * 0.42, s * 0.15, s * 0.07), "#B3FFFFFF"))
    out.append((rr(BX, BY + 4.2, BS, BS, 10.5), "#B4741A"))
    out.append((rr(BX, BY, BS, BS, 10.5), ("#FFF3A6", "#FFC02E", BY, BY + BS)))
    out.append((rr(BX + 2.6, BY + 2.4, BS - 5.2, BS - 5.6, 8.6), ("#FFEE86", "#FFCB3C", BY, BY + BS)))
    out.append((rr(BX + 6.5, BY + 4.6, 15.5, 4.2, 2.1), "#D9FFFFFF"))
    out.append((rr(BX + 24.8, BY + 4.6, 4.2, 4.2, 2.1), "#D9FFFFFF"))
    # Mata: dua pixel tinggi dengan kilau.
    for ex in (BX + 9.6, BX + 24.0):
        out.append((rr(ex, BY + 13.0, 6.4, 9.0, 1.2), "#2A174F"))
        out.append((rr(ex + 1.0, BY + 14.0, 2.4, 2.4, 0.5), "#FFFFFF"))
    for x, y, w, h in senyum():
        out.append((rr(x, y, w, h, 0.4), "#2A174F"))
    for px in (BX + 4.4, BX + 30.8):
        out.append((rr(px, BY + 23.4, 4.8, 3.2, 1.2), "#8CFF7A59"))
    return out


def lapisan_latar():
    out = [("M0,0h108v108h-108z", ("#4A2BA0", "#170B3A", 0, 108))]
    sisi, jarak = 11.0, 13.5
    for r in range(8):
        for k in range(8):
            a = 0.16 if (r * 3 + k * 5) % 7 else 0.34
            out.append((rr(0.25 + k * jarak + 1.0, 0.25 + r * jarak + 1.0, sisi, sisi, 2.6), f"#{int(a * 255):02X}7A5BE0"))
    return out


def ke_svg(lapisan, vb="0 0 108 108", px=512, bulat=None):
    defs, isi = [], []
    for i, (d, f) in enumerate(lapisan):
        if isinstance(f, tuple):
            atas, bawah, y0, y1 = f
            defs.append(
                f'<linearGradient id="g{i}" gradientUnits="userSpaceOnUse" x1="0" x2="0" y1="{y0}" y2="{y1}">'
                f'<stop offset="0" stop-color="{atas}"/><stop offset="1" stop-color="{bawah}"/></linearGradient>'
            )
            isi.append(f'<path d="{d}" fill="url(#g{i})"/>')
        elif len(f) == 9:
            isi.append(f'<path d="{d}" fill="#{f[3:]}" fill-opacity="{int(f[1:3], 16) / 255:.3f}"/>')
        else:
            isi.append(f'<path d="{d}" fill="{f}"/>')
    klip = ""
    buka, tutup = "", ""
    if bulat:
        klip = f'<clipPath id="k">{bulat}</clipPath>'
        buka, tutup = '<g clip-path="url(#k)">', "</g>"
    return f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="{vb}" width="{px}" height="{px}"><defs>{"".join(defs)}{klip}</defs>{buka}{"".join(isi)}{tutup}</svg>'


def ke_vector(lapisan, dp=108, tint=None):
    baris = [
        '<?xml version="1.0" encoding="utf-8"?>',
        "<!-- Dibuat oleh alat/buat-ikon.py. Jangan diubah langsung. -->",
        '<vector xmlns:android="http://schemas.android.com/apk/res/android"',
        '    xmlns:aapt="http://schemas.android.com/aapt"',
        f'    android:width="{dp}dp" android:height="{dp}dp"',
        '    android:viewportWidth="108" android:viewportHeight="108">',
    ]
    for d, f in lapisan:
        if isinstance(f, tuple):
            atas, bawah, y0, y1 = f
            baris += [
                f'    <path android:pathData="{d}">',
                '        <aapt:attr name="android:fillColor">',
                f'            <gradient android:type="linear" android:startX="0" android:endX="0" android:startY="{y0}" android:endY="{y1}"',
                f'                android:startColor="{atas}" android:endColor="{bawah}" />',
                "        </aapt:attr>",
                "    </path>",
            ]
        else:
            baris.append(f'    <path android:pathData="{d}" android:fillColor="{f}" />')
    baris.append("</vector>\n")
    return "\n".join(baris)


def mono():
    """Ikon bertema Android 13: siluet, wajahnya jadi lubang (evenOdd)."""
    lubang = "".join(rr(ex, BY + 13.0, 6.4, 9.0, 1.2) for ex in (BX + 9.6, BX + 24.0))
    lubang += "".join(rr(x, y, w, h, 0.4) for x, y, w, h in senyum())
    d = rr(BX, BY, BS, BS, 10.5) + lubang + "".join(rr(x, y, s, s, s * 0.26) for x, y, s, _ in KECIL)
    return (
        '<?xml version="1.0" encoding="utf-8"?>\n<!-- Dibuat oleh alat/buat-ikon.py. -->\n'
        '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
        '    android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">\n'
        f'    <path android:pathData="{d}" android:fillColor="#FFFFFFFF" android:fillType="evenOdd" />\n</vector>\n'
    )


def tulis(path, isi):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(isi)


def main():
    depan, latar = lapisan_depan(), lapisan_latar()
    tulis(RES / "drawable/ic_launcher_depan.xml", ke_vector(depan))
    tulis(RES / "drawable/ic_launcher_latar.xml", ke_vector(latar))
    tulis(RES / "drawable/ic_launcher_mono.xml", mono())
    tulis(RES / "drawable/splash_ikon.xml", ke_vector(depan, 192))
    adaptif = (
        '<?xml version="1.0" encoding="utf-8"?>\n'
        '<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n'
        '    <background android:drawable="@drawable/ic_launcher_latar" />\n'
        '    <foreground android:drawable="@drawable/ic_launcher_depan" />\n'
        '    <monochrome android:drawable="@drawable/ic_launcher_mono" />\n'
        "</adaptive-icon>\n"
    )
    tulis(RES / "mipmap-anydpi-v26/ic_launcher.xml", adaptif)

    semua = latar + depan
    for nama, px in dict(mdpi=48, hdpi=72, xhdpi=96, xxhdpi=144, xxxhdpi=192).items():
        t = RES / f"mipmap-{nama}/ic_launcher.png"
        t.parent.mkdir(parents=True, exist_ok=True)
        svg = ke_svg(semua, "18 18 72 72", px, '<rect x="19.5" y="19.5" width="69" height="69" rx="16"/>')
        cairosvg.svg2png(svg.encode(), write_to=str(t))
    TOKO.mkdir(parents=True, exist_ok=True)
    cairosvg.svg2png(ke_svg(semua, "18 18 72 72", 512).encode(), write_to=str(TOKO / "ikon-512.png"))


if __name__ == "__main__":
    main()
