# Galeri

Aplikasi galeri foto dan video untuk Android. Ringan (APK sekitar 4 MB), tema gelap minimalis, tanpa iklan, dan tidak pernah mengirim fotomu ke mana pun.

[![Build APK](https://github.com/RasstCrypt/galeri/actions/workflows/build-apk.yml/badge.svg)](https://github.com/RasstCrypt/galeri/actions/workflows/build-apk.yml)
[![Rilis terbaru](https://img.shields.io/github/v/release/RasstCrypt/galeri?label=rilis)](https://github.com/RasstCrypt/galeri/releases/latest)
![Android 11+](https://img.shields.io/badge/Android-11%2B-3DDC84)
![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF)

**[Download APK terbaru](https://github.com/RasstCrypt/galeri/releases/latest/download/galeri.apk)**

## Tampilan

| Foto | Album | Editor | Pribadi |
|:---:|:---:|:---:|:---:|
| <img src="docs/foto.png" width="200" alt="Grid foto dan video"> | <img src="docs/album.png" width="200" alt="Daftar album"> | <img src="docs/editor.png" width="200" alt="Editor foto dengan pena"> | <img src="docs/pribadi.png" width="200" alt="Tab Pribadi"> |

Sebagian foto di screenshot disamarkan demi privasi.

## Fitur

- **Foto dan video** dalam satu grid, dikelompokkan per tanggal. Cubit untuk mengubah ukuran grid.
- **Cari** berdasarkan nama file atau album, dengan filter foto, video, dan screenshot.
- **Album**: buat album baru, pindahkan atau salin foto dan video, tanpa menimpa file yang namanya sama.
- **Kolase foto**: gabungkan 2 sampai 4 foto dengan beberapa susunan, jarak, dan warna latar.
- **Edit video**: potong durasi, ubah kecepatan 0,5× sampai 4×, buang suara, atau ambil satu frame jadi foto.
- **Kolase video**: gabungkan 2 video, atau 1 video dan 1 foto, dalam satu bingkai 9:16, 4:5, 1:1, atau 16:9, lengkap dengan teks.
- **Cek versi baru**: Galeri memberi tahu kalau ada rilis baru, lengkap dengan tombol unduh.
- **Bersihkan**: cari file duplikat yang isinya persis sama, dan lihat file terbesar.
- **Bagikan tanpa lokasi**: kalau foto menyimpan GPS, kamu bisa menghapusnya sebelum dibagikan. File asli tidak berubah.
- **Brankas**: memindahkan foto dan video ke dalam aplikasi, sehingga tidak terlihat di aplikasi lain, File Manager, atau komputer.
- **Ganti nama** file dan **jadikan wallpaper** untuk layar utama atau layar kunci.
- **Buka dari aplikasi lain**: pilih Galeri saat membuka foto atau video dari File Manager.
- **Info foto**: tanggal, ukuran file, resolusi, dan lokasi file.
- **Album** otomatis berdasarkan folder.
- **Favorit** untuk menandai foto pilihan.
- **Pribadi** untuk menyembunyikan foto dari tab lain. Dikunci dengan sidik jari, wajah, atau PIN HP.
- **Pilih banyak foto** dengan tekan lama, lalu hapus, bagikan, sukai, atau sembunyikan sekaligus.
- **Sampah**: foto yang dihapus bisa dipulihkan selama 30 hari.
- **Viewer layar penuh**: geser antar foto, cubit atau ketuk dua kali untuk zoom.
- **Pemutar video** di dalam aplikasi: geser durasi, ketuk dua kali di kiri atau kanan untuk lompat 10 detik, bisukan, dan mode landscape.
- **Bagikan dan hapus** langsung dari viewer. Hapus selalu meminta konfirmasi Android.
- **Editor foto**: potong (bebas, 1:1, 4:5, 9:16, 16:9), putar, balik, dan luruskan, atur warna dengan filter, blur area, teks dengan 6 gaya huruf dan latar, stiker emoji, panah, kotak, lingkaran, serta pena. Ada tombol Urungkan dan Ulangi, dan hasilnya disimpan pada resolusi asli.

## Cara pasang

1. Unduh `galeri.apk` dari tautan di atas.
2. Buka filenya di HP. Kalau diminta, izinkan pemasangan dari sumber tidak dikenal.
3. Buka Galeri, lalu izinkan akses foto dan video.

Butuh Android 11 (API 30) atau lebih baru.

## Yang perlu diketahui

- Foto yang hanya **Disembunyikan** masih terlihat di aplikasi galeri lain. Pakai **Brankas** kalau mau benar-benar tidak terlihat.
- Kunci itu memakai kunci layar HP. Kalau HP belum punya PIN atau sidik jari, tab Pribadi tidak terkunci.
- **Timpa asli** mengganti foto aslinya dan tidak bisa dikembalikan. Pilih **Salinan baru** kalau ragu.
- Isi Brankas ikut hilang kalau aplikasi dihapus atau datanya dibersihkan. Keluarkan dulu sebelum itu.
- Foto yang sangat besar bisa disimpan sedikit lebih kecil kalau memori HP tidak cukup.
- Daftar favorit dan foto tersembunyi ikut hilang kalau aplikasi dihapus. File fotonya tetap ada.
- Format video yang didukung tergantung HP. Kalau tidak bisa diputar, tersedia tombol untuk membukanya di aplikasi lain.

## Izin dan privasi

Aplikasi meminta izin membaca foto dan video, serta izin biometrik untuk membuka tab Pribadi. Izin internet hanya dipakai untuk melihat nomor versi terbaru di halaman rilis GitHub, paling banyak sekali sehari, dan bisa dimatikan di **Tentang**. Foto dan video tidak pernah dikirim. Kodenya ada di `Pembaruan.kt`.

## Build sendiri

Dengan Android Studio: buka folder proyek, tunggu Gradle sync, lalu **Build > Build APK(s)**.

Lewat terminal (JDK 17 dan Android SDK 35):

```bash
git clone https://github.com/RasstCrypt/galeri.git
cd galeri
./gradlew assembleRelease
```

Hasilnya ada di `app/build/outputs/apk/release/app-release.apk`.

Setiap push ke `main` juga menjalankan GitHub Actions, yang membuat APK dan menerbitkannya di [Releases](https://github.com/RasstCrypt/galeri/releases). APK ditandatangani dengan kunci dari GitHub Secrets (`KEYSTORE_BASE64` dan `KEYSTORE_PASSWORD`). Kalau secret itu tidak ada, dipakai kunci debug.

## Teknologi

Kotlin, Jetpack Compose, Material 3, MediaStore, Coil, dan Media3 Transformer.

| File | Isi |
|---|---|
| `MainActivity.kt` | Izin, navigasi tab, pilih banyak, sampah, dan timpa foto |
| `Data.kt` | Baca MediaStore, favorit, item tersembunyi, simpan hasil edit |
| `Screens.kt` | Grid foto, daftar album, tampilan kosong dan izin |
| `Ekspor.kt` | Memproses video dengan Media3 Transformer |
| `Kolase.kt` | Layar kolase video |
| `KolaseFoto.kt` | Layar kolase foto |
| `Pembaruan.kt` | Cek versi baru dan dialog Tentang |
| `VideoEdit.kt` | Layar potong video |
| `Kunci.kt` | Kunci tab Pribadi |
| `Cari.kt` | Pencarian, filter, dan info foto |
| `Viewer.kt` | Viewer layar penuh dan zoom |
| `VideoPlayer.kt` | Pemutar video dengan MediaPlayer |
| `Editor.kt` | Tampilan editor foto |
| `Album.kt` | Pindah, salin, ganti nama, dan dialog album |
| `Bagikan.kt` | Berbagi file dan menghapus data lokasi |
| `Bersih.kt` | Pencari duplikat dan file terbesar |
| `Brankas.kt` | Penyimpanan file di dalam aplikasi |
| `Buka.kt` | Membuka file dari aplikasi lain dan wallpaper |
| `EditOps.kt` | Langkah edit dan render resolusi penuh |

Dibuat oleh [RasstCrypt](https://github.com/RasstCrypt).
