package com.galeri.app

import android.content.Context
import android.content.Intent
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.File
import java.io.InputStream

object Sharing {
    private val GPS_TAGS = listOf(
        ExifInterface.TAG_GPS_VERSION_ID, ExifInterface.TAG_GPS_LATITUDE_REF, ExifInterface.TAG_GPS_LATITUDE,
        ExifInterface.TAG_GPS_LONGITUDE_REF, ExifInterface.TAG_GPS_LONGITUDE, ExifInterface.TAG_GPS_ALTITUDE_REF,
        ExifInterface.TAG_GPS_ALTITUDE, ExifInterface.TAG_GPS_TIMESTAMP, ExifInterface.TAG_GPS_DATESTAMP,
        ExifInterface.TAG_GPS_SATELLITES, ExifInterface.TAG_GPS_STATUS, ExifInterface.TAG_GPS_MEASURE_MODE,
        ExifInterface.TAG_GPS_DOP, ExifInterface.TAG_GPS_SPEED_REF, ExifInterface.TAG_GPS_SPEED,
        ExifInterface.TAG_GPS_TRACK_REF, ExifInterface.TAG_GPS_TRACK, ExifInterface.TAG_GPS_IMG_DIRECTION_REF,
        ExifInterface.TAG_GPS_IMG_DIRECTION, ExifInterface.TAG_GPS_MAP_DATUM, ExifInterface.TAG_GPS_DEST_LATITUDE_REF,
        ExifInterface.TAG_GPS_DEST_LATITUDE, ExifInterface.TAG_GPS_DEST_LONGITUDE_REF, ExifInterface.TAG_GPS_DEST_LONGITUDE,
        ExifInterface.TAG_GPS_DEST_BEARING_REF, ExifInterface.TAG_GPS_DEST_BEARING, ExifInterface.TAG_GPS_DEST_DISTANCE_REF,
        ExifInterface.TAG_GPS_DEST_DISTANCE, ExifInterface.TAG_GPS_PROCESSING_METHOD, ExifInterface.TAG_GPS_AREA_INFORMATION,
        ExifInterface.TAG_GPS_DIFFERENTIAL,
    )

    private fun photoHasLocation(open: () -> InputStream): Boolean =
        runCatching { open().use { ExifInterface(it).getLatLong(FloatArray(2)) } }.getOrDefault(false)

    fun hasLocation(ctx: Context, item: MediaItem): Boolean {
        if (!item.isVideo) return photoHasLocation { AlbumRepository.openOriginal(ctx, item) }
        return runCatching {
            val r = MediaMetadataRetriever()
            try {
                if (item.inVault) r.setDataSource(Vault.file(item).path) else r.setDataSource(ctx, MediaStore.setRequireOriginal(item.uri))
                r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_LOCATION) != null
            } finally {
                r.release()
            }
        }.getOrDefault(false)
    }

    private fun authority(ctx: Context) = ctx.packageName + ".berkas"

    private fun plainUri(ctx: Context, item: MediaItem): Uri =
        if (item.inVault) FileProvider.getUriForFile(ctx, authority(ctx), Vault.file(item), item.name) else item.uri

    /** Salinan sementara tanpa lokasi. Null kalau lokasinya tidak bisa dihapus. */
    private fun cleanUri(ctx: Context, item: MediaItem, index: Int): Uri? {
        if (!item.isVideo) {
            val copy = File(File(ctx.cacheDir, "bagikan/$index").apply { mkdirs() }, item.name.replace('/', '_'))
            val done = runCatching {
                AlbumRepository.openOriginal(ctx, item).use { input -> copy.outputStream().use { input.copyTo(it) } }
                val exif = ExifInterface(copy.path)
                GPS_TAGS.forEach { exif.setAttribute(it, null) }
                exif.saveAttributes()
                !photoHasLocation { copy.inputStream() }
            }.onFailure { Log.w("Galeri", "gagal menghapus lokasi", it) }.getOrDefault(false)
            if (done) return FileProvider.getUriForFile(ctx, authority(ctx), copy)
            copy.delete()
        }
        // HEIC dan video: Android 12 ke atas bisa memberi versi tanpa lokasi
        if (Build.VERSION.SDK_INT >= 31 && !item.inVault) {
            return runCatching { MediaStore.getRedactedUri(ctx.contentResolver, item.uri) }.getOrNull()
        }
        return null
    }

    /** Menyiapkan alamat file yang akan dibagikan. Null kalau ada yang lokasinya tidak bisa dihapus. */
    fun prepare(ctx: Context, items: List<MediaItem>, withLocation: Boolean): List<Uri>? {
        File(ctx.cacheDir, "bagikan").deleteRecursively()
        return items.mapIndexed { i, m ->
            if (withLocation || !hasLocation(ctx, m)) plainUri(ctx, m) else cleanUri(ctx, m, i) ?: return null
        }
    }

    fun send(ctx: Context, items: List<MediaItem>, uris: List<Uri>) {
        val type = when {
            items.all { it.isVideo } -> "video/*"
            items.none { it.isVideo } -> "image/*"
            else -> "*/*"
        }
        val intent = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
        }
        intent.setType(type).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        // File dari aplikasi lain kadang tidak boleh diteruskan
        runCatching { ctx.startActivity(Intent.createChooser(intent, null)) }
            .onFailure { Toast.makeText(ctx, "File ini tidak bisa dibagikan", Toast.LENGTH_SHORT).show() }
    }
}
