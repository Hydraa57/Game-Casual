# Pixel Matrix untuk Android (`apps/android`)

Aplikasi Android 100% Kotlin + Jetpack Compose. Tidak ada WebView, tidak ada
JavaScript. Menggantikan `apps/mobile` (React Native) sebagai versi yang
disiapkan untuk Play Store; `apps/mobile` belum dihapus.

| | `apps/android` (Kotlin) | `apps/mobile` (React Native) |
|---|---|---|
| Ukuran APK | ±3,5 MB, ±5 MB dengan iklan | 26,7 MB |
| Aturan main | port Kotlin, diuji silang | `@pixelmatrix/shared` langsung |
| Mode | Klasik, Harian, Kilat, Duel, Main bareng | Solo, Main bareng |

## Isi

- `engine/`: aturan main, port dari `packages/shared/src/engine`. Kotlin murni.
- `app/`: layar, papan, suara, data, dan klien Socket.IO.
- `alat/`: pembuat ikon dan perapi gambar toko.
- `toko/`: semua yang disalin ke Play Console.

## Menjaga aturan main tetap sama dengan server

Ada dua salinan aturan main, jadi keduanya diuji silang. `rekam-emas.mts`
memainkan 18 ronde di engine TypeScript dan merekam 54.000 langkah;
`GoldenParityTest` memutar ulang di Kotlin dan menuntut hasil yang identik.

**Setiap kali `packages/shared/src/engine` berubah**, rekam ulang lalu jalankan tesnya:

```bash
pnpm --filter @pixelmatrix/game-server exec tsx ../android/engine/scripts/rekam-emas.mts
cd apps/android && ./gradlew :engine:test
```

Mode Klasik memakai tempo 2 sejak 1.4.0, lebih rapat dari versi web dan dengan
babak bonus (`Pace.kt`, `Bonus.kt`; alasannya di `docs/GAME-DESIGN.md` 4.4). Mode
yang hanya ada di sini (Harian, Kilat, Duel) memakai tempo 1 dengan
`spawnCrowdFactor` sendiri di `SesiSolo.kt` dan `Duel.kt`.

## Perintah

```bash
./gradlew :app:assembleUji                 # APK untuk dicoba di HP, terpasang berdampingan dengan versi Play
./gradlew :engine:test :app:testDebugUnitTest
./gradlew :app:lintRelease
./gradlew :app:bundleRelease               # AAB; bertanda tangan kalau kuncinya ada
```

Tes juga menggambar tiap layar ke `app/build/potret/`. Tes main bareng butuh
game-server yang jalan, kalau tidak ia dilewati:

```bash
ACCOUNT_API_URL= pnpm --filter @pixelmatrix/game-server dev    # kosong: jangan menyentuh akun sungguhan
./gradlew :app:testDebugUnitTest --tests '*OnlineTest*' -Dpm.server=http://localhost:3001
```

Gambar Play Store digambar dari layar aplikasi yang sebenarnya:

```bash
./gradlew :app:testDebugUnitTest --tests '*Gambar*' -Dpm.toko=ya -Dpm.server=http://localhost:3001 -Proborazzi.test.record=true
python3 alat/rapikan-grafis.py
```

## Musik

Lagunya ditulis sebagai not di `Lagu.kt` dan dimainkan langsung oleh `Pencampur`,
jadi tempo dan ramainya bisa ikut combo. Alat musiknya rekaman sungguhan dari
[VCSL](https://github.com/sgossner/VCSL) (CC0), dirakit sekali lewat
`python3 alat/rakit-sampel.py /folder/VCSL`. Bas, ketukan rendah, dan semua efek
dihitung di HP.

`SuaraTest` merender semua suasana ke `app/build/suara/*.wav` dan menjaga
kerasnya: sekitar -17 LUFS di volume bawaan, tanpa puncak yang pecah.

Suara emot yang bermulut (ketawa, nangis, meledek; cowok, cewek, dan Piko) dibuat
dengan ElevenLabs. Sumbernya di `alat/suara-emot/`, dirakit jadi
`assets/suara/emot.bin` lewat `python3 alat/rakit-suara-emot.py`. Berkas itu juga
menyimpan keras-pelannya, yang dipakai mulut emotnya. Bunyi emot lainnya dirakit di
HP (`SuaraEmot.kt`).

## Emot Wajah

Satu foto pilihan pemain dibaca `emot/Foto.kt`, lalu semuanya terjadi di HP:

1. `PembacaMuka` mencari mukanya, menandai 468 titiknya, dan memisahkan orangnya
   dari latar.
2. `PengubahMuka` memotong kepalanya (muka, telinga, rambut atau hijab, tanpa leher
   dan baju) dan meringkasnya jadi 96×96 kotak dengan 255 warna.
3. `TopengMuka` menggerakkannya dengan menarik kelopak, alis, bibir, pipi, dan
   rahang orangnya sendiri. Letak 36 titik yang dipakainya ikut tersimpan.

Bentuk byte-nya harus sama dengan `FACE_*` di `packages/shared/src/constants/game.ts`.

Ketiga model di `assets/model` berasal dari MediaPipe (Google, Apache-2.0, lihat
`assets/lisensi/Apache-MediaPipe.txt`), diubah bentuknya oleh `alat/model-muka.py`.
Yang menjalankannya `Jaringan.kt`, tanpa pustaka tambahan. Semuanya 1,6 MB.

Untuk menilai kemiripannya dengan foto sungguhan (jangan dimasukkan ke repo):

    ./gradlew :app:testDebugUnitTest --tests '*EmotTest.lembarFoto' -Dpm.foto=<map foto>

Hasilnya di `app/build/potret/foto-*.png`.

Potret untuk tes dan muka contoh di toko adalah karangan (`alat/potret-uji.py`),
bukan foto orang.

## Toko dan iklan

- **Barang** ada di `toko/Toko.kt` (`Produk`). ID-nya harus sama persis dengan
  produk di Play Console. Harga tidak ditulis di kode, selalu dari Google.
- **Kepemilikan** dipegang Google Play. Catatan di HP hanya supaya tetap berlaku
  tanpa internet, dan tidak ikut cadangan.
- **Versi `uji` dan debug memakai toko bohongan** (`TokoUji`): barangnya langsung
  didapat tanpa uang. Versi rilis tidak memuat kode itu.
- **Iklan** hanya banner 320x50 di beranda dan layar hasil, tidak pernah saat
  bermain: AdMob melarang banner di layar yang terus diketuk. Versi `uji` memakai
  ID contoh Google. Versi rilis memakai `pmAdmobApp` dan `pmAdmobBanner` di
  `gradle.properties`; selama kosong, iklannya tidak ada sama sekali.
- Skin baru: tambah di `Kulit`, lukis di `PelukisPixel`, daftarkan di `Produk`.
  `BelanjaTest` menggambar semuanya ke `app/build/potret/skin.png` dan menolak
  skin yang mengaburkan warna pixelnya.

## Menaikkan versi

`pmVersionCode` di `gradle.properties` wajib naik tiap unggahan ke Play Console,
`pmVersionName` yang dilihat pemain.
