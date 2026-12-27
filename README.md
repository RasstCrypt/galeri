# Galeri

Aplikasi galeri Android (Kotlin + Jetpack Compose), tema gelap minimalis.

## Fitur

- **Foto**: grid semua foto dan video, urut dari yang terbaru.
- **Album**: dikelompokkan per folder.
- **Favorit**: tandai foto dengan tombol Suka di viewer.
- **Pribadi**: sembunyikan foto dari tab Foto, Album, dan Favorit. Hanya disembunyikan di dalam app: file tetap di tempat asalnya, tidak terkunci, dan tetap terlihat di aplikasi galeri lain.
- **Viewer**: layar penuh, geser antar foto, cubit untuk zoom, ketuk dua kali untuk zoom cepat, putar video lewat aplikasi pemutar di HP.
- **Bagikan dan hapus**: hapus meminta konfirmasi dari sistem Android.
- **Editor foto**: potong, blur (area), teks, dan pena. Ada Urungkan (maksimal 5 langkah).
  - Saat Simpan, kamu memilih: **Salinan baru** (file baru di Pictures/Galeri, foto asli tetap) atau **Timpa asli** (diganti, tidak bisa dikembalikan).
  - Resolusi hasil edit dibatasi maksimal 2048 piksel pada sisi terpanjang.

## Cara membuat APK (Android Studio)

1. Ekstrak zip, lalu di Android Studio pilih **File > Open** dan pilih folder `galeri`.
2. Tunggu Gradle sync selesai (butuh internet untuk mengunduh dependensi).
3. Untuk mencoba cepat: sambungkan HP, lalu tekan **Run**.
4. Untuk file APK:
   - **APK kecil (release)**: menu **Build > Select Build Variant**, pilih `release`, lalu **Build > Build Bundle(s) / APK(s) > Build APK(s)**. Hasil: `app/build/outputs/apk/release/app-release.apk`.
   - **APK debug** (lebih besar): pilih variant `debug`. Hasil: `app/build/outputs/apk/debug/app-debug.apk`.
5. Salin APK ke HP dan pasang. Android akan meminta izin "pasang dari sumber tidak dikenal".

APK release di proyek ini ditandatangani dengan kunci debug supaya langsung bisa dipasang. Untuk dipublikasikan ke Play Store, buat kunci rilismu sendiri.

Alternatif lewat terminal (perlu Android SDK terpasang): `./gradlew assembleRelease`.

## Membuat APK lewat GitHub (tanpa Android Studio)

Setiap push ke branch `main` menjalankan **Actions > Build APK**. Kalau berhasil, buka hasil run itu dan unduh `galeri-apk` di bagian Artifacts.

## Catatan

- Minimal Android 11 (API 30), karena hapus dan timpa foto memakai konfirmasi sistem.
- Kode ini ditulis tanpa dikompilasi (lingkungan penulisnya tidak punya Android SDK). Kalau build pertama menampilkan error, kirim teks error-nya untuk diperbaiki.
- Ukuran APK release belum diukur.

## Struktur

- `Data.kt`: baca MediaStore, favorit, item tersembunyi, simpan hasil edit.
- `MainActivity.kt`: izin, navigasi tab, hapus, timpa foto.
- `Screens.kt`: grid foto, daftar album, tampilan kosong dan izin.
- `Viewer.kt`: viewer layar penuh dan zoom.
- `Editor.kt`: editor foto.
