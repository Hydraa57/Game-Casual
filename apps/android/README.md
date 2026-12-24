# Pixel Matrix untuk Android (`apps/android`)

Aplikasi Android 100% Kotlin + Jetpack Compose. Tidak ada WebView, tidak ada
JavaScript. Menggantikan `apps/mobile` (React Native) sebagai versi yang
disiapkan untuk Play Store; `apps/mobile` belum dihapus.

| | `apps/android` (Kotlin) | `apps/mobile` (React Native) |
|---|---|---|
| Ukuran APK | ±3 MB | 26,7 MB |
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

Tempo mode Klasik sengaja sama dengan web. Mode yang hanya ada di sini (Harian,
Kilat, Duel) memakai `spawnCrowdFactor` sendiri di `SesiSolo.kt` dan `Duel.kt`.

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
pnpm --filter @pixelmatrix/game-server dev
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

## Menaikkan versi

`pmVersionCode` di `gradle.properties` wajib naik tiap unggahan ke Play Console,
`pmVersionName` yang dilihat pemain.
