"""Rakit suara emot untuk `app/src/main/assets/suara/emot.bin`.

    python3 alat/rakit-suara-emot.py    (butuh ffmpeg, numpy)

Sumbernya di `alat/suara-emot`: suara cowok dan cewek untuk Emot Wajah, dan suara
Piko, semuanya dibuat dengan ElevenLabs. Di sini tiap rekaman dipotong pas di
bunyinya, jedanya dirapatkan, desisnya diturunkan, dan kerasnya disamakan.

Bentuk berkas: "PMA1", jumlah (u16), laju (u32), lalu per suara: nama (16 byte),
jumlah sampel (u32), jumlah titik keras (u16), titik kerasnya (30 per detik, 0-255).
Sesudahnya isi semua suara berurutan, IMA ADPCM 4 bit. Titik keras dipakai mulut
emotnya supaya geraknya pas dengan suaranya.
"""
import struct
import subprocess
from pathlib import Path

import numpy as np

SINI = Path(__file__).resolve().parent
TUJUAN = SINI.parent / "app/src/main/assets/suara/emot.bin"
LAJU = 24000
TITIK = 30
TERPANJANG = 2.15

# nama: potongan (mulai, selesai) dalam detik; antar potongan diberi jeda pendek.
DAFTAR = {
    "cowok-haha": [(0.20, 2.2)], "cewek-haha": [(0.20, 1.12), (1.62, 2.85)],
    "cowok-ledek": [(0.06, 2.21)], "cewek-ledek": [(0.16, 2.31)],
    "cowok-nangis": [(0.10, 2.25)], "cewek-nangis": [(0.24, 2.39)],
    "cowok-ngamuk": [(0.08, 1.16)], "cewek-ngamuk": [(0.10, 0.78), (1.10, 1.95)],
    "cowok-kaget": [(0.09, 0.36), (0.68, 1.36)], "cewek-kaget": [(0.09, 0.36), (0.74, 1.42)],
    "cowok-santai": [(1.24, 2.02), (2.42, 3.62)], "cewek-santai": [(1.28, 2.10), (2.44, 3.52)],
    "piko-haha": [(0.10, 2.2)], "piko-ledek": [(0.04, 1.70)], "piko-kaget": [(0.03, 0.74)],
    "piko-nangis": [(0.00, 2.15)], "piko-ngamuk": [(0.68, 2.80)],
    "piko-ngantuk": [(0.22, 1.10), (1.84, 2.86)], "piko-ayam": [(1.62, 3.60)],
    "piko-badut": [(0.77, 1.00), (1.17, 1.38), (0.77, 1.00), (1.17, 1.38)],
}
JEDA = {"piko-ngantuk": 0.12, "piko-badut": 0.17}

LANGKAH = [7, 8, 9, 10, 11, 12, 13, 14, 16, 17, 19, 21, 23, 25, 28, 31, 34, 37, 41, 45, 50, 55, 60, 66, 73, 80, 88, 97, 107, 118, 130, 143, 157, 173, 190, 209, 230, 253, 279, 307, 337, 371, 408, 449, 494, 544, 598, 658, 724, 796, 876, 963, 1060, 1166, 1282, 1411, 1552, 1707, 1878, 2066, 2272, 2499, 2749, 3024, 3327, 3660, 4026, 4428, 4871, 5358, 5894, 6484, 7132, 7845, 8630, 9493, 10442, 11487, 12635, 13899, 15289, 16818, 18500, 20350, 22385, 24623, 27086, 29794, 32767]
GESER = [-1, -1, -1, -1, 2, 4, 6, 8]


def baca(nama: str) -> np.ndarray:
    isi = subprocess.run(["ffmpeg", "-v", "error", "-i", str(SINI / "suara-emot" / f"{nama}.mp3"), "-ac", "1", "-ar", str(LAJU), "-f", "f32le", "-"], capture_output=True, check=True).stdout
    return np.frombuffer(isi, "<f4").astype(float)


def halus(x: np.ndarray) -> np.ndarray:
    """Buang gemuruh di bawah 90 Hz dan turunkan desis di atas 7 kHz."""
    s = np.fft.rfft(x)
    f = np.fft.rfftfreq(len(x), 1 / LAJU)
    return np.fft.irfft(s / np.sqrt(1 + (f / 7000) ** 6) * np.sqrt(1 - 1 / (1 + (f / 90) ** 4)), len(x))


def adpcm(x: np.ndarray) -> bytes:
    hasil = bytearray()
    kira, indeks, simpan = 0, 0, None
    for v in x:
        langkah = LANGKAH[indeks]
        beda = int(v) - kira
        kode = 8 if beda < 0 else 0
        beda = abs(beda)
        naik = langkah >> 3
        for bit, bagi in ((4, 0), (2, 1), (1, 2)):
            if beda >= langkah >> bagi:
                kode |= bit
                beda -= langkah >> bagi
                naik += langkah >> bagi
        kira = max(-32768, min(32767, kira - naik if kode & 8 else kira + naik))
        indeks = max(0, min(88, indeks + GESER[kode & 7]))
        if simpan is None:
            simpan = kode
        else:
            hasil.append(simpan << 4 | kode)
            simpan = None
    if simpan is not None:
        hasil.append(simpan << 4)
    return bytes(hasil)


def main() -> None:
    kepala, badan = b"", b""
    for nama, potongan in DAFTAR.items():
        x = halus(baca(nama))
        bagian = []
        for a, b in potongan:
            p = x[int(a * LAJU):int(b * LAJU)].copy()
            m, k = int(0.004 * LAJU), min(len(p) // 3, int((0.16 if (a, b) == potongan[-1] else 0.03) * LAJU))
            p[:m] *= np.linspace(0, 1, m)
            p[-k:] *= np.cos(np.linspace(0, np.pi / 2, k)) ** 2
            bagian += [p, np.zeros(int(JEDA.get(nama, 0.03) * LAJU))]
        x = np.concatenate(bagian[:-1])[:int(TERPANJANG * LAJU)]
        x[-240:] *= np.linspace(1, 0, 240)
        # Kerasnya disamakan menurut bagian yang berbunyi, lalu puncaknya dibulatkan.
        n = LAJU // 50
        rms = np.sqrt(np.array([np.mean(x[i:i + n] ** 2) for i in range(0, len(x) - n, n)]) + 1e-12)
        keras = np.sqrt(np.mean(rms[rms > rms.max() * 0.25] ** 2))
        x = np.tanh(x * 0.2 / keras * 1.05) * 0.92
        lebar = LAJU // TITIK
        titik = np.sqrt(np.array([np.mean(x[i:i + lebar] ** 2) for i in range(0, len(x), lebar)]))
        titik = np.clip(titik / np.percentile(titik, 92), 0, 1)
        kepala += nama.encode().ljust(16, b"\0") + struct.pack("<IH", len(x), len(titik)) + (titik * 255).astype("u1").tobytes()
        badan += adpcm(np.round(x * 32767))
        print(f"{nama:14s} {len(x) / LAJU:.2f} dtk, puncak {np.abs(x).max():.2f}")
    TUJUAN.write_bytes(b"PMA1" + struct.pack("<HI", len(DAFTAR), LAJU) + kepala + badan)
    print(f"{TUJUAN.stat().st_size / 1024:.0f} KB")


if __name__ == "__main__":
    main()
