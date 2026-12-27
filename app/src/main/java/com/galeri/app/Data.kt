package com.galeri.app

import android.app.Application
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.provider.MediaStore.Files.FileColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class MediaItem(
    val id: Long,
    val uri: Uri,
    val isVideo: Boolean,
    val name: String,
    val dateMs: Long,
    val bucketId: Long,
    val bucket: String,
)

object MediaRepository {

    private const val PREFS = "galeri"
    private const val KEY_FAV = "fav"
    private const val KEY_HIDDEN = "hidden"

    // ---------- Galeri (MediaStore) ----------

    fun load(ctx: Context): List<MediaItem> {
        val list = ArrayList<MediaItem>()
        val projection = arrayOf(
            FileColumns._ID,
            FileColumns.MEDIA_TYPE,
            FileColumns.DISPLAY_NAME,
            FileColumns.DATE_ADDED,
            FileColumns.DATE_TAKEN,
            FileColumns.BUCKET_ID,
            FileColumns.BUCKET_DISPLAY_NAME,
        )
        val selection =
            "${FileColumns.MEDIA_TYPE}=${FileColumns.MEDIA_TYPE_IMAGE} OR " +
                "${FileColumns.MEDIA_TYPE}=${FileColumns.MEDIA_TYPE_VIDEO}"
        try {
            ctx.contentResolver.query(
                MediaStore.Files.getContentUri("external"),
                projection, selection, null, null,
            )?.use { c ->
                val iId = c.getColumnIndexOrThrow(FileColumns._ID)
                val iType = c.getColumnIndexOrThrow(FileColumns.MEDIA_TYPE)
                val iName = c.getColumnIndexOrThrow(FileColumns.DISPLAY_NAME)
                val iAdded = c.getColumnIndexOrThrow(FileColumns.DATE_ADDED)
                val iTaken = c.getColumnIndexOrThrow(FileColumns.DATE_TAKEN)
                val iBucketId = c.getColumnIndexOrThrow(FileColumns.BUCKET_ID)
                val iBucket = c.getColumnIndexOrThrow(FileColumns.BUCKET_DISPLAY_NAME)
                while (c.moveToNext()) {
                    val id = c.getLong(iId)
                    val video = c.getInt(iType) == FileColumns.MEDIA_TYPE_VIDEO
                    val taken = c.getLong(iTaken)
                    val date = if (taken > 0) taken else c.getLong(iAdded) * 1000
                    val base = if (video) {
                        MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                    } else {
                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                    }
                    list += MediaItem(
                        id = id,
                        uri = ContentUris.withAppendedId(base, id),
                        isVideo = video,
                        name = c.getString(iName) ?: "",
                        dateMs = date,
                        bucketId = c.getLong(iBucketId),
                        bucket = c.getString(iBucket) ?: "Lainnya",
                    )
                }
            }
        } catch (e: SecurityException) {
            // izin belum diberikan
        }
        return list.sortedByDescending { it.dateMs }
    }

    // ---------- Favorit dan item tersembunyi (disimpan di dalam app) ----------

    private fun readIds(ctx: Context, key: String): Set<Long> =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getStringSet(key, emptySet())
            .orEmpty()
            .mapNotNull { it.toLongOrNull() }
            .toSet()

    private fun writeIds(ctx: Context, key: String, ids: Set<Long>) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putStringSet(key, ids.map { it.toString() }.toSet())
            .apply()
    }

    fun favorites(ctx: Context): Set<Long> = readIds(ctx, KEY_FAV)
    fun saveFavorites(ctx: Context, ids: Set<Long>) = writeIds(ctx, KEY_FAV, ids)

    fun hidden(ctx: Context): Set<Long> = readIds(ctx, KEY_HIDDEN)
    fun saveHidden(ctx: Context, ids: Set<Long>) = writeIds(ctx, KEY_HIDDEN, ids)

    // ---------- Simpan hasil edit ----------

    /** Menyimpan sebagai file baru di Pictures/Galeri. */
    fun saveBitmap(ctx: Context, bmp: Bitmap): Boolean = runCatching {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "Galeri_$stamp.jpg")
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Galeri")
        }
        val uri = ctx.contentResolver.insert(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values,
        )!!
        ctx.contentResolver.openOutputStream(uri)!!.use { out ->
            bmp.compress(Bitmap.CompressFormat.JPEG, 95, out)
        }
        true
    }.getOrDefault(false)

    /** Menimpa foto asli. Pemanggil harus sudah mendapat izin tulis dari createWriteRequest. */
    fun overwrite(ctx: Context, uri: Uri, bmp: Bitmap): Boolean = runCatching {
        val format: Bitmap.CompressFormat
        val quality: Int
        when (ctx.contentResolver.getType(uri)) {
            "image/png" -> { format = Bitmap.CompressFormat.PNG; quality = 100 }
            "image/webp" -> { format = Bitmap.CompressFormat.WEBP_LOSSLESS; quality = 100 }
            else -> { format = Bitmap.CompressFormat.JPEG; quality = 95 }
        }
        ctx.contentResolver.openOutputStream(uri, "wt")!!.use { out ->
            bmp.compress(format, quality, out)
        }
    }.getOrDefault(false)
}

class GalleryViewModel(app: Application) : AndroidViewModel(app) {

    private val _items = MutableStateFlow<List<MediaItem>>(emptyList())
    val items: StateFlow<List<MediaItem>> = _items

    private val _favs = MutableStateFlow<Set<Long>>(emptySet())
    val favs: StateFlow<Set<Long>> = _favs

    private val _hidden = MutableStateFlow<Set<Long>>(emptySet())
    val hidden: StateFlow<Set<Long>> = _hidden

    fun refresh() {
        val ctx = getApplication<Application>()
        _favs.value = MediaRepository.favorites(ctx)
        _hidden.value = MediaRepository.hidden(ctx)
        viewModelScope.launch {
            _items.value = withContext(Dispatchers.IO) { MediaRepository.load(ctx) }
        }
    }

    fun toggleFavorite(id: Long) {
        val now = _favs.value
        val next = if (id in now) now - id else now + id
        _favs.value = next
        MediaRepository.saveFavorites(getApplication<Application>(), next)
    }

    fun toggleHidden(id: Long) {
        val now = _hidden.value
        val next = if (id in now) now - id else now + id
        _hidden.value = next
        MediaRepository.saveHidden(getApplication<Application>(), next)
    }
}
