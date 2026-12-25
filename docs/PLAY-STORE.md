# Rilis ke Google Play Store

Untuk aplikasi Kotlin di `apps/android`. Teks dan gambar yang tinggal disalin ada
di `apps/android/toko/`. Syarat Google di dokumen ini dicek 24 Desember 2026.

## Yang sudah beres

- [x] `targetSdk` 36. Aplikasi baru wajib API 36 sejak 31 Agustus 2026.
- [x] `minSdk` 24 (Android 7).
- [x] 1.1.0 hanya memakai izin `INTERNET` dan `VIBRATE`. 1.2.0 menambah izin dari
      Play Billing dan pustaka AdMob.
- [x] Library native selaras halaman memori 16 KB.
- [x] Ikon adaptif, ikon monokrom, dan ikon toko 512×512.
- [x] Spanduk 1024×500, 8 screenshot HP dan 4 screenshot tablet, id + en.
- [x] Teks listing id + en.
- [x] Kebijakan privasi di `/privacy`, cocok dengan formulir Data safety di bawah.

## Yang harus pemilik sendiri

1. **Akun Play Console**, bayar $25 sekali. Akun pribadi baru juga wajib
   memverifikasi HP Android fisik (Android 10 ke atas, tidak di-root) lewat
   aplikasi Play Console.
2. **Email kontak.** Wajib di listing. Yang tampil di halaman privasi diambil
   dari `SUPPORT_EMAIL` di `packages/shared/src/constants/game.ts`.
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
bahasa kasar: tidak. Pemain bisa berinteraksi: **ya** sejak 1.3.0 (chat lobby).
Sampai 1.2.0 jawabannya tidak, karena yang terlihat pemain lain hanya nickname.

## Yang berubah di 1.2.0 (akun dan papan peringkat)

Dikirim bersama AAB-nya, dalam satu pengiriman. Versi ini tanpa iklan dan tanpa
barang yang dijual: selama `pmAdmobApp` kosong, izin ID iklannya ikut dicabut.

| Bagian | Jawaban |
|---|---|
| Ads, Advertising ID | Tidak |
| Content rating | Tetap. Pemain dipertemukan dengan orang asing, tapi tidak bisa saling berkirim teks, suara, atau gambar; yang ada cuma lima emoji tetap di layar hasil |
| Data safety → Cara membuat akun | **Nama pengguna dan sandi** |
| Data safety → URL hapus akun | `https://game-casual-web.vercel.app/id/delete-account` |
| Data safety → Name, User IDs | Dikumpulkan, opsional: App functionality, Account management |
| Data safety → App activity (Other actions) | Dikumpulkan, opsional: App functionality, Fraud prevention (catatan ketukan untuk menghitung ulang skor) |
| Data safety → Diproses sementara? | Tidak. Skor disimpan sampai akunnya dihapus |
| Listing | Salin ulang dari `toko/listing-id.md` dan `listing-en.md`, dan ganti screenshot nomor 3 |

### Akun dan papan peringkat

Layanannya di `apps/accounts` (Supabase, Singapura). Yang diminta Google untuk
aplikasi berakun, dan tempat jawabannya:

- Hapus akun dari dalam aplikasi: Pengaturan → Akun → Hapus akun.
- Hapus akun dari luar aplikasi: halaman `/delete-account`.
- Nama yang terlihat orang lain disaring saat dibuat, dan bisa dilaporkan dengan
  mengetuk barisnya di papan peringkat. Laporannya di tabel `game.name_reports`.

## Yang berubah di 1.3.0 (chat lobby dan iklan)

Dikirim bersama AAB-nya. Teks dan halaman privasinya sudah harus tayang sebelum
ditinjau.

| Bagian | Jawaban |
|---|---|
| Content rating | Isi ulang: pemain bisa saling berkirim teks. Hanya di room yang dimasuki lewat kode, ada saringan kata, bisukan, dan laporkan |
| Data safety → Messages → Other in-app messages | Dikumpulkan, opsional, App functionality. Tidak ephemeral: hidup selama room-nya ada, dan yang dilaporkan disimpan 90 hari |
| Ads, Advertising ID, dan data yang dikumpulkan AdMob | Lihat tabel iklan di bawah |
| Listing | Salin ulang dari `toko/listing-id.md` dan `listing-en.md` |

Hasil kuesioner 25 Desember 2026: karena ada chat, rating Indonesia (IGRS) naik
dari 3+ ke 13+. Negara lain tetap untuk semua umur. Target umurnya memang sudah
13 ke atas.

Aturan konten buatan pengguna, dan tempat jawabannya:

- Laporkan dan bisukan: ketuk pesan orang lain di lobby.
- Laporannya di tabel `game.chat_reports`. Isinya dari catatan server, bukan
  dari HP pelapornya, dan terhapus sendiri setelah 90 hari.
- Orang asing dari "Cari lawan" tidak bisa saling berkirim teks; servernya yang
  menolak, bukan cuma tombolnya yang tidak ada.

## Iklan dan toko (sejak 1.3.0)

`app-ads.txt` ada di https://hfdz.my.id/app-ads.txt (repo `portofolio`, folder
`public`), karena AdMob mencarinya di situs developer yang tertulis di listing.

Jawaban iklan dikirim bersama AAB 1.3.0. Produk toko, teks listing, dan rating
soal pembelian menyusul di hari yang sama, 25 Desember 2026.

| Bagian | Jawaban baru |
|---|---|
| Ads | **Ya** |
| Advertising ID | **Ya**: Advertising or marketing, Analytics, Fraud prevention |
| Content rating | Isi ulang: ada pembelian barang digital. Tidak ada barang acak, tukar-menukar antar pemain, hadiah uang, atau NFT |
| Data safety → Approximate location | Dikumpulkan dan dibagikan (perkiraan dari alamat IP) |
| Data safety → App interactions | Dikumpulkan dan dibagikan |
| Data safety → Crash logs, Diagnostics | Dikumpulkan dan dibagikan |
| Data safety → Device or other IDs | Dikumpulkan dan dibagikan |
| Listing | Kalimat soal banner iklan, skin spesial (Donat, Batik, Planet), dan paket hapus iklan |
| Privacy policy | Ubah "Kalau nanti ada iklan" menjadi berlaku sekarang |

Empat jenis data itu dikumpulkan pustaka AdMob dengan sendirinya, untuk iklan,
analitik, dan pencegahan penipuan
([daftarnya](https://developers.google.com/admob/android/next-gen/privacy/play-data-disclosure)).

Hasil kuesioner dengan pembelian: Brasil naik dari semua umur ke 14+. Indonesia
tetap 13+, negara lain tetap untuk semua umur.

### Produk sekali beli

Dibuat dan aktif sejak 25 Desember 2026 di 174 negara, masing-masing dengan satu
opsi pembelian `beli`. Harga negara lain dihitung Google dari harga rupiahnya.

| ID produk | Nama | Harga | Isi |
|---|---|---|---|
| `dukung_developer` | Dukung developer | Rp25.000 | Hapus iklan + skin Sultan |
| `skin_donat` | Skin Donat | Rp10.000 | Skin |
| `skin_batik` | Skin Batik | Rp10.000 | Skin |
| `skin_planet` | Skin Planet | Rp10.000 | Skin |

Tombol toko dan bagian skin spesial muncul sendiri begitu Google mengirim
harganya, tanpa pembaruan aplikasi. Harga bisa diubah kapan saja di Play Console;
ID produknya tidak.

### AdMob

1. Tambah aplikasi Android `com.pixelmatrix.game` dan satu unit banner, lalu isi
   `pmAdmobApp` dan `pmAdmobBanner`.
2. **Privacy & messaging**: buat dan terbitkan pesan untuk Eropa. Tanpa pesan
   ini, pertanyaan izin di aplikasi gagal dan iklannya tidak dimuat.
3. Pasang `app-ads.txt` di `https://hfdz.my.id/app-ads.txt`, situs yang tertulis
   di listing.
4. AdMob baru meninjau aplikasi yang sudah terbit untuk umum, jadi selama uji
   tertutup iklannya terbatas atau kosong.

Jangan mengetuk iklan sungguhan di HP sendiri. Untuk mencoba, pakai versi `uji`.

## Yang berubah di 1.4.0 (tempo baru dan babak bonus)

**Layanan akun harus tayang lebih dulu** (`pnpm --filter @pixelmatrix/accounts bundle`,
lalu pasang `dist/` sebagai Edge Function `game`). Layanan yang lama menghitung
ulang ronde 1.4.0 dengan aturan 1.3.0 dan menolaknya. Yang baru tetap menerima
ronde 1.3.0. Server main bareng dan situsnya tidak berubah.

Papan Klasik di 1.4.0 mulai dari nol. Papan lamanya tidak dihapus, dan masih
dipakai aplikasi yang belum diperbarui.

| Bagian | Jawaban |
|---|---|
| Content rating, Data safety, Ads | Tetap |
| Listing | Salin ulang deskripsi lengkap dari `toko/listing-id.md` dan `listing-en.md` |

## Yang berubah di 1.5.0 (emot dan Emot Wajah)

Urutan tayangnya: layanan akun (Edge Function `game`, supaya laporan muka muat),
lalu server main bareng dan situs, baru AAB-nya. Aplikasi 1.4.0 ke bawah tetap
jalan di server yang baru, dan tetap memakai lima emoji lamanya.

| Bagian | Jawaban |
|---|---|
| Content rating | Tetap. Kuesioner 25 Desember 2026 sudah menjawab konten dibagikan dengan orang lain, bisa diblokir, bisa dilaporkan, dan hanya untuk teman undangan; muka pixel cuma ada di room yang dimasuki lewat kode |
| Data safety → Photos and videos → Photos | Dikumpulkan, opsional, App functionality. Yang sampai ke server cuma muka pixel 96×96, bukan fotonya. Tidak ephemeral, karena yang dilaporkan disimpan 90 hari |
| Data safety → Dibagikan | Tidak. Terlihat oleh teman seroom karena pemainnya sendiri yang memasangnya |
| Privacy policy | Bagian Emot Wajah di `/privacy` |
| Listing | Salin ulang dari `toko/listing-id.md` dan `listing-en.md` |

Produk sekali beli yang baru, aktif sejak 26 Desember 2026 di 174 negara, masing-masing
dengan satu opsi pembelian `beli`:

| ID produk | Nama | Harga | Isi |
|---|---|---|---|
| `emot_heboh` | Paket Heboh | Rp10.000 | Enam emot: Penakut, Lemot, Badut, Joget, Tepuk, Dadah |
| `emot_wajah` | Emot Wajah | Rp15.000 | Enam raut dengan muka sendiri |

Aturan konten buatan pengguna untuk muka pixel, dan tempat jawabannya:

- Aturannya disetujui tiap kali memilih foto (`layar/Wajah.kt`).
- Laporkan dan bisukan: ketuk muka teman di lobby atau di layar hasil.
- Laporannya di tabel `game.chat_reports`, isinya diawali `wajah:`. Isinya dari
  catatan server, dan terhapus sendiri setelah 90 hari.
- Lawan acak tidak pernah menerima muka siapa pun; servernya yang menolak.

## Sebelum menekan kirim

- [ ] Dicoba di HP Android sungguhan, termasuk satu match online lewat internet
- [ ] Halaman privasi versi baru sudah tayang di situsnya
- [x] Email kontak terisi
- [ ] Server main bareng menyala. Render gratis tertidur kalau sepi dan butuh
      waktu untuk bangun; peninjau Google bisa kena layar "menyambung" yang lama
