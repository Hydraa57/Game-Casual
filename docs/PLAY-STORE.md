# Rilis ke Google Play Store

Untuk aplikasi Kotlin di `apps/android`. Teks dan gambar yang tinggal disalin ada
di `apps/android/toko/`. Syarat Google di dokumen ini dicek 24 Desember 2026.

## Yang sudah beres

- [x] `targetSdk` 36. Aplikasi baru wajib API 36 sejak 31 Agustus 2026.
- [x] `minSdk` 24 (Android 7).
- [x] Izin cuma `INTERNET` dan `VIBRATE`.
- [x] Library native selaras halaman memori 16 KB.
- [x] Ikon adaptif, ikon monokrom, dan ikon toko 512×512.
- [x] Spanduk 1024×500, 8 screenshot HP dan 4 screenshot tablet, id + en.
- [x] Teks listing id + en.
- [x] Kebijakan privasi di `/privacy`, cocok dengan formulir Data safety di bawah.

## Yang harus pemilik sendiri

1. **Akun Play Console**, bayar $25 sekali. Akun pribadi baru juga wajib
   memverifikasi HP Android fisik (Android 10 ke atas, tidak di-root) lewat
   aplikasi Play Console.
2. **Email kontak.** Wajib di listing. Isi juga `SUPPORT_EMAIL` di
   `packages/shared/src/constants/game.ts` supaya tampil di halaman privasi.
   Repo ini publik, jadi pakai alamat yang memang boleh dilihat orang.
3. **Kunci unggah** (lihat di bawah).
4. **12 penguji selama 14 hari.** Akun pribadi yang dibuat setelah
   13 November 2023 wajib menjalankan tes tertutup dengan minimal 12 penguji yang
   ikut 14 hari berturut-turut sebelum boleh mengajukan akses produksi.

`com.pixelmatrix.game` tidak bisa diganti setelah unggahan pertama.

## Kunci unggah

Dibuat sekali:

```bash
keytool -genkeypair -v -storetype PKCS12 -keystore pixelmatrix-unggah.jks \
  -alias pixelmatrix -keyalg RSA -keysize 4096 -validity 10000
```

Lalu buat `apps/android/keystore.properties` (sudah di-gitignore):

```properties
storeFile=/path/mutlak/ke/pixelmatrix-unggah.jks
storePassword=...
keyAlias=pixelmatrix
keyPassword=...
```

`./gradlew :app:bundleRelease` menghasilkan
`app/build/outputs/bundle/release/app-release.aab`. Tanpa kunci, AAB-nya tetap
jadi tapi tidak bertanda tangan dan ditolak Play Console.

> **Kunci tidak pernah masuk repo ini**, karena repo ini publik. Simpan berkas
> `.jks` dan sandinya di dua tempat. Dengan Play App Signing, kunci yang
> menandatangani aplikasi di HP pemain dipegang Google, dan kunci unggah yang
> hilang atau bocor bisa diganti lewat **Request upload key reset** di Play
> Console. Versi lama dokumen ini menulis bahwa kehilangan kunci berarti
> selamanya; itu berlaku untuk aplikasi tanpa Play App Signing.

### Lewat GitHub Actions (pilihan)

Workflow **Android Kotlin** menandatangani AAB kalau empat secret ini diisi di
Settings → Secrets and variables → Actions. Tanpa itu, AAB-nya tidak bertanda
tangan.

| Secret | Isi |
|---|---|
| `PM_KEYSTORE_BASE64` | `base64 -w0 pixelmatrix-unggah.jks` |
| `PM_KEYSTORE_PASSWORD` | sandi keystore |
| `PM_KEY_ALIAS` | `pixelmatrix` |
| `PM_KEY_PASSWORD` | sandi kunci |

## Urutan di Play Console

1. **Create app**: nama `Pixel Matrix`, bahasa bawaan Indonesia, Game, Free.
2. **App content**: isi formulir di bawah.
3. **Store listing**: salin `toko/listing-id.md`, unggah gambar dari
   `toko/grafis/`, lalu tambah terjemahan Inggris dari `toko/listing-en.md`.
   Kategori: **Arcade**.
4. **Closed testing**: unggah AAB, tambahkan daftar email penguji, kirim untuk
   ditinjau, lalu bagikan tautan ikut tesnya.
5. Setelah 14 hari, **Apply for production**.

## Formulir App content

| Bagian | Jawaban |
|---|---|
| Privacy policy | `https://game-casual-web.vercel.app/id/privacy` |
| Ads | Tidak ada iklan |
| App access | Semua fitur bisa dibuka tanpa akses khusus |
| Target audience | 13–15, 16–17, 18 ke atas |
| News app, Government app, Financial features, Health | Tidak |

Memilih umur di bawah 13 membuat aplikasi ikut aturan Families yang lebih ketat.

### Data safety

Harus cocok dengan halaman privasi. Kalau salah satu berubah, ubah keduanya di
rilis yang sama.

| Pertanyaan | Jawaban |
|---|---|
| Mengumpulkan atau membagikan data? | **Ya**, mengumpulkan. Hanya saat main bareng |
| Dienkripsi saat dikirim? | **Ya** (WSS) |
| Cara membuat akun | Aplikasi tidak punya akun |
| Pemain bisa minta datanya dihapus? | **Ya**, lewat kontak di halaman privasi |
| Personal info → Name | Dikumpulkan, opsional, untuk App functionality (nickname) |
| App activity → Other actions | Dikumpulkan, opsional, untuk App functionality (ketukan, skor, hasil match) |
| Diproses sementara saja (ephemeral)? | **Tidak**, hasil match bisa disimpan server |
| Dibagikan ke pihak ketiga? | **Tidak** |

Nickname dihitung sebagai "Name" karena pemain bisa mengetik nama aslinya.

### Content rating

Kategori **Game**. Semua pertanyaan soal kekerasan, seks, judi, narkoba, dan
bahasa kasar: tidak. Yang harus dijawab **ya**: pemain bisa berinteraksi, karena
nickname terlihat pemain lain. Aplikasi ini tidak punya chat, dan nickname kasar
ditolak di layar main bareng.

## Sebelum menekan kirim

- [ ] Dicoba di HP Android sungguhan, termasuk satu match online lewat internet
- [ ] Halaman privasi versi baru sudah tayang di situsnya
- [ ] Email kontak terisi
- [ ] Server main bareng menyala. Render gratis tertidur kalau sepi dan butuh
      waktu untuk bangun; peninjau Google bisa kena layar "menyambung" yang lama
