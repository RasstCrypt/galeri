package com.galeri.app

import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import android.util.Log
import android.webkit.MimeTypeMap
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicLong

/** True untuk file di Brankas, yang disimpan di dalam aplikasi dan bukan di galeri HP. */
val MediaItem.inVault: Boolean get() = uri.scheme == "file"

fun InputStream.sha256(limit: Long = Long.MAX_VALUE): String {
    val digest = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(256 * 1024)
    var left = limit
    while (left > 0) {
        val n = read(buffer, 0, minOf(buffer.size.toLong(), left).toInt())
        if (n < 0) break
        digest.update(buffer, 0, n)
        left -= n
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}

/**
 * Menyimpan file di penyimpanan internal aplikasi. Aplikasi lain, File Manager, dan komputer
 * tidak bisa membukanya, dan Android sudah mengenkripsi penyimpanan ini. Tidak ada kunci
 * tambahan, karena file akan hilang selamanya kalau kunci itu rusak.
 */
object Vault {
    private val counter = AtomicLong()

    private fun dir(ctx: Context) = File(ctx.filesDir, "brankas").apply { mkdirs() }

    fun file(item: MediaItem) = File(checkNotNull(item.uri.path))

    fun load(ctx: Context): List<MediaItem> {
        val files = dir(ctx).listFiles().orEmpty()
        val notes = files.filter { it.extension == "json" }.associateBy { it.nameWithoutExtension }
        return files.filter { it.extension != "json" && it.extension != "tmp" }.mapNotNull { f ->
            val number = f.nameWithoutExtension.toLongOrNull() ?: return@mapNotNull null
            // Kalau catatannya rusak, filenya tetap ditampilkan
            val note = runCatching { JSONObject(notes[f.nameWithoutExtension]!!.readText()) }.getOrDefault(JSONObject())
            val mime = note.optString("mime").ifEmpty {
                MimeTypeMap.getSingleton().getMimeTypeFromExtension(f.extension.lowercase()) ?: "image/jpeg"
            }
            MediaItem(
                id = -number,
                uri = Uri.fromFile(f),
                isVideo = mime.startsWith("video"),
                name = note.optString("name").ifEmpty { f.name },
                dateMs = note.optLong("date", f.lastModified()),
                bucketId = 0,
                bucket = "Brankas",
                sizeBytes = f.length(),
                width = note.optInt("width"),
                height = note.optInt("height"),
                durationMs = note.optLong("duration"),
                folder = note.optString("folder"),
                mime = mime,
            )
        }.sortedByDescending { it.dateMs }
    }

    /** Menyalin ke Brankas lalu memeriksa hasilnya. File asli belum dihapus. Hasilnya id baru, atau null. */
    fun add(ctx: Context, item: MediaItem, stopped: () -> Boolean): Long? {
        val number = System.currentTimeMillis() * 1000 + counter.getAndIncrement() % 1000
        val ext = item.name.substringAfterLast('.', "").filter { it.isLetterOrDigit() }.take(8).lowercase()
            .takeIf { it.isNotEmpty() && it != "json" && it != "tmp" }
            ?: MimeTypeMap.getSingleton().getExtensionFromMimeType(item.mime) ?: "bin"
        val temp = File(dir(ctx), "$number.tmp")
        val data = File(dir(ctx), "$number.$ext")
        val note = File(dir(ctx), "$number.json")
        return runCatching {
            AlbumRepository.openOriginal(ctx, item).use { input ->
                temp.outputStream().use { out ->
                    val buffer = ByteArray(256 * 1024)
                    while (true) {
                        check(!stopped()) { "dibatalkan" }
                        val n = input.read(buffer)
                        if (n < 0) break
                        out.write(buffer, 0, n)
                    }
                    out.fd.sync()
                }
            }
            val source = AlbumRepository.openOriginal(ctx, item).use { it.sha256() }
            check(temp.length() > 0 && source == temp.inputStream().use { it.sha256() }) { "isi salinan berbeda" }
            note.writeText(
                JSONObject()
                    .put("name", item.name).put("mime", item.mime).put("date", item.dateMs)
                    .put("width", item.width).put("height", item.height).put("duration", item.durationMs)
                    .put("folder", item.folder).toString(),
            )
            check(temp.renameTo(data))
            -number
        }.onFailure {
            Log.w("Galeri", "gagal masuk Brankas", it)
            temp.delete()
            note.delete()
        }.getOrNull()
    }

    /** Mengembalikan ke galeri HP, lalu menghapus dari Brankas setelah isinya terbukti sama. Hasilnya id baru. */
    fun restore(ctx: Context, item: MediaItem, stopped: () -> Boolean): Long? {
        val f = file(item)
        val folder = item.folder.takeIf { AlbumRepository.accepts(it) } ?: "Pictures/Galeri/"
        val to = Target("", folder, MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val id = AlbumRepository.write(ctx, to, item.name, item.mime, item.isVideo, item.dateMs, stopped) { f.inputStream() }
            ?: return null
        val base = if (item.isVideo) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val uri = android.content.ContentUris.withAppendedId(base, id)
        val same = runCatching {
            AlbumRepository.openOriginal(ctx, item.copy(uri = uri)).use { it.sha256() } == f.inputStream().use { it.sha256() }
        }.getOrDefault(false)
        if (!same) {
            Log.w("Galeri", "hasil keluar Brankas berbeda, file di Brankas tetap disimpan")
            return null
        }
        delete(ctx, item.id)
        return id
    }

    fun delete(ctx: Context, id: Long) {
        dir(ctx).listFiles().orEmpty().filter { it.nameWithoutExtension == "${-id}" }.forEach { it.delete() }
    }
}
