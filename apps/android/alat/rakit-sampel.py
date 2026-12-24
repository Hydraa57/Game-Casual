"""Rakit sampel alat musik untuk `app/src/main/assets/suara/sampel.bin`.

Sumbernya Versilian Community Sample Library (CC0, domain publik):
https://github.com/sgossner/VCSL

    python3 alat/rakit-sampel.py /folder/VCSL

Tiap rekaman dipotong tepat di awal bunyinya, dijadikan mono, disetem ke nada
bulat, disamakan kerasnya, lalu diberi ekor yang turun halus.

Bentuk berkas: "PMS1", jumlah (u16), lalu per sampel: nama (16 byte), nada midi
x100 (i16), laju (u32), panjang (u32). Sesudahnya isi semua sampel berurutan:
selisih antar-sampel 16-bit, byte tinggi semua dulu baru byte rendah. Susunan itu
yang membuat APK bisa memampatkannya.
"""
import struct
import sys
from pathlib import Path

import numpy as np
import soundfile as sf

SUMBER = Path(sys.argv[1])
TUJUAN = Path(__file__).resolve().parent.parent / "app/src/main/assets/suara/sampel.bin"
LAJU = 44100

# nama, berkas, nada midi yang terdengar (None = bukan nada), detik, waktu luruh ekor
DAFTAR = [
    *[(f"marimba{m}", f"Marimba_hit_Outrigger_{n}_loud_01", m, d) for n, m, d in (
        ("B2", 59, 0.95), ("F3", 65, 0.9), ("C4", 72, 0.85), ("G4", 79, 0.7), ("B4", 83, 0.6), ("F5", 89, 0.5), ("C6", 96, 0.4))],
    *[(f"dawai{m}", f"Strumstick_Finger_{n}", m, d) for n, m, d in (
        ("Str1_Main_E2_vl2_rr1", 64, 0.75), ("Str1_Main_G2_vl2_rr1", 67, 0.75), ("Str2_Main_A2_vl2_rr1", 69, 0.75),
        ("Str3_Main_B3_vl2_rr1", 71, 0.7), ("Str2_Main_C#3_vl2_rr1", 73, 0.7), ("Str2_Main_D3_vl2_rr1", 74, 0.7),
        ("Str3_Main_E4_vl2_rr1", 76, 0.65), ("Str3_Main_F#4_vl2_rr1", 78, 0.6), ("Str3_Main_G4_vl2_rr2", 79, 0.55), ("Str3_Main_A4_vl2_rr1", 81, 0.5))],
    *[(f"lonceng{m}", f"glock_medium_{n}_01", m, d) for n, m, d in (("C5", 84, 0.9), ("G5", 91, 0.8), ("C6", 96, 0.7), ("G6", 103, 0.6))],
    *[(f"suling{m}", f"ocarina_{n}_sustain0", m, 1.0) for n, m in (("C5", 84), ("D5", 86), ("E5", 88), ("F5", 89), ("G5", 91), ("A5", 93), ("B5", 95))],
    ("tepuk1", "Clap_rr1", None, 0.26), ("tepuk2", "Clap_rr2", None, 0.26), ("tepuk3", "Clap_rr4", None, 0.26),
    ("kajon1", "Cajon_hit3_f_rr1", None, 0.3), ("kajon2", "Cajon_hit3_f_rr2", None, 0.3), ("kajonTepi", "Cajon_hit1_f_rr1", None, 0.22),
    ("bongoT1", "BongoH_Hit1_v3_rr1_Mid", None, 0.3), ("bongoT2", "BongoH_Hit1_v3_rr2_Mid", None, 0.3),
    ("bongoR1", "BongoL_Hit1_v3_rr1_Mid", None, 0.34), ("bongoR2", "BongoL_Hit1_v3_rr2_Mid", None, 0.34),
    ("kayu", "wood_click_f_rr1", None, 0.2),
]


def nada(x: np.ndarray, kira: float) -> float:
    """Nada dasar sebenarnya, dicari di sekitar nada yang diharapkan."""
    a = x[int(0.04 * LAJU):int(0.5 * LAJU)]
    n = 1 << 18
    s = np.abs(np.fft.rfft(a * np.hanning(len(a)), n))
    f = np.fft.rfftfreq(n, 1 / LAJU)
    pusat = 440 * 2 ** ((kira - 69) / 12)
    dekat = (f > pusat * 2 ** (-0.7 / 12)) & (f < pusat * 2 ** (0.7 / 12))
    return 69 + 12 * np.log2(f[dekat][s[dekat].argmax()] / 440)


def desis(x: np.ndarray, batas: float) -> np.ndarray:
    """Turunkan desis di atas [batas] Hz pelan-pelan, bukan dipotong."""
    s = np.fft.rfft(x)
    f = np.fft.rfftfreq(len(x), 1 / LAJU)
    return np.fft.irfft(s / np.sqrt(1 + (f / batas) ** 6), len(x))


hasil = []
for nama, berkas, midi, detik in DAFTAR:
    asal = next(p for p in SUMBER.rglob(f"{berkas}.wav"))
    x, r = sf.read(asal, always_2d=True)
    x = x.mean(1)
    if r != LAJU:
        n = int(len(x) * LAJU / r)
        x = np.interp(np.arange(n) * r / LAJU, np.arange(len(x)), x)
    puncak = np.abs(x).max()
    awal = max(0, int(np.argmax(np.abs(x) > puncak * 0.03)) - 20)
    if nama.startswith("suling"):
        # Tiupan butuh naiknya; mulai sedikit sebelum setengah kerasnya.
        awal = max(0, int(np.argmax(np.abs(x) > puncak * 0.12)) - int(0.01 * LAJU))
    x = x[awal:awal + int(detik * LAJU)]
    x = desis(x, {"tepuk": 7500, "kajon": 6000, "suling": 9000}.get(nama.rstrip("0123456789Tepi"), 11000))
    x[:24] *= np.linspace(0, 1, 24)
    ekor = int(min(0.35 * detik, 0.25) * LAJU)
    x[-ekor:] *= np.cos(np.linspace(0, np.pi / 2, ekor)) ** 2
    benar = nada(x, midi) if midi is not None else 60.0
    x = x / np.abs(x).max() * 0.92
    hasil.append((nama, benar, np.round(x * 32767).astype("<i2")))
    print(f"{nama:12s} midi {benar:6.2f}  {len(x) / LAJU:.2f} dtk")

TUJUAN.parent.mkdir(parents=True, exist_ok=True)
with TUJUAN.open("wb") as o:
    o.write(b"PMS1" + struct.pack("<H", len(hasil)))
    for nama, benar, x in hasil:
        o.write(nama.encode().ljust(16, b"\0") + struct.pack("<hII", round(benar * 100), LAJU, len(x)))
    selisih = np.concatenate([np.diff(x.astype(np.int32), prepend=0) for _, _, x in hasil]).astype("<i2").view(np.uint8)
    o.write(selisih[1::2].tobytes() + selisih[0::2].tobytes())
import zlib

isi = TUJUAN.read_bytes()
print(f"{len(isi) / 1024:.0f} KB, dimampatkan {len(zlib.compress(isi, 9)) / 1024:.0f} KB")
