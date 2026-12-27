# Galeri

Aplikasi galeri foto dan video untuk Android. Ringan (APK sekitar 2,4 MB), tema gelap minimalis, tanpa iklan, dan tanpa izin internet.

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

- **Foto dan video** dalam satu grid, urut dari yang terbaru.
- **Album** otomatis berdasarkan folder.
- **Favorit** untuk menandai foto pilihan.
- **Pribadi** untuk menyembunyikan foto dari tab lain di dalam aplikasi.
- **Viewer layar penuh**: geser antar foto, cubit atau ketuk dua kali untuk zoom.
- **Bagikan dan hapus** langsung dari viewer. Hapus selalu meminta konfirmasi Android.
- **Editor foto**: potong, blur area, tambah teks, dan pena, dengan tombol Urungkan.

## Cara pasang

1. Unduh `galeri.apk` dari tautan di atas.
2. Buka filenya di HP. Kalau diminta, izinkan pemasangan dari sumber tidak dikenal.
3. Buka Galeri, lalu izinkan akses foto dan video.

Butuh Android 11 (API 30) atau lebih baru.

## Yang perlu diketahui

- Tab **Pribadi** hanya menyembunyikan foto di dalam aplikasi ini. Filenya tidak dikunci dan tetap terlihat di aplikasi galeri lain.
- **Timpa asli** mengganti foto aslinya dan tidak bisa dikembalikan. Pilih **Salinan baru** kalau ragu.
- Hasil edit maksimal 2048 piksel pada sisi terpanjang.
- Daftar favorit dan foto tersembunyi ikut hilang kalau aplikasi dihapus. File fotonya tetap ada.
- Video diputar lewat aplikasi pemutar yang ada di HP.

## Izin dan privasi

Aplikasi hanya meminta izin membaca foto dan video. Tidak ada izin internet, jadi aplikasi ini tidak bisa mengirim foto ke mana pun sendiri.

## Build sendiri

Dengan Android Studio: buka folder proyek, tunggu Gradle sync, lalu **Build > Build APK(s)**.

Lewat terminal (JDK 17 dan Android SDK 35):

```bash
git clone https://github.com/RasstCrypt/galeri.git
cd galeri
./gradlew assembleRelease
```

Hasilnya ada di `app/build/outputs/apk/release/app-release.apk`.

Setiap push ke `main` juga menjalankan GitHub Actions, yang membuat APK dan menerbitkannya di [Releases](https://github.com/RasstCrypt/galeri/releases). APK ditandatangani dengan kunci debug, jadi versi lama mungkin harus dihapus dulu sebelum memasang versi baru.

## Teknologi

Kotlin, Jetpack Compose, Material 3, MediaStore, dan Coil.

| File | Isi |
|---|---|
| `MainActivity.kt` | Izin, navigasi tab, hapus, dan timpa foto |
| `Data.kt` | Baca MediaStore, favorit, item tersembunyi, simpan hasil edit |
| `Screens.kt` | Grid foto, daftar album, tampilan kosong dan izin |
| `Viewer.kt` | Viewer layar penuh dan zoom |
| `Editor.kt` | Editor foto |

Dibuat oleh [RasstCrypt](https://github.com/RasstCrypt).
