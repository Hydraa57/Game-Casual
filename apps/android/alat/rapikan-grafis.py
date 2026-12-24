"""Rapikan gambar toko sesudah digambar: buang kanal alfa (syarat Play) dan cek ukurannya."""
import sys
from pathlib import Path

from PIL import Image

AKAR = Path(__file__).resolve().parent.parent / "toko" / "grafis"
UKURAN = {"fitur-1024x500": (1024, 500), "hp": (1080, 1920), "tablet": (1600, 2560)}

salah = 0
for berkas in sorted(AKAR.rglob("*.png")):
    if berkas.stem == "ikon-512":
        continue
    gambar = Image.open(berkas)
    harap = UKURAN[berkas.stem if berkas.stem in UKURAN else berkas.stem.split("-")[0]]
    if gambar.size != harap:
        print(f"SALAH UKURAN {berkas.relative_to(AKAR)}: {gambar.size}, harusnya {harap}")
        salah += 1
    gambar.convert("RGB").save(berkas)
    if berkas.stat().st_size > 8_000_000:
        print(f"KEBESARAN {berkas.relative_to(AKAR)}")
        salah += 1
print("beres" if salah == 0 else f"{salah} masalah")
sys.exit(salah > 0)
