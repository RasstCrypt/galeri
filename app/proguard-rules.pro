# Aturan R8 tambahan. Compose dan Coil sudah membawa aturan bawaan sendiri.

# Media3 memisahkan kode khusus Android baru ke kelas tersendiri. Kalau R8 menggabungkannya,
# aplikasi crash di Android 11 karena kelas sistemnya belum ada. Yang tidak dipakai tetap dibuang.
-keep,allowshrinking,allowobfuscation class androidx.media3.** { *; }
