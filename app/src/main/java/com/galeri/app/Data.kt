package com.galeri.app

import android.app.Application
import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.database.ContentObserver
import android.graphics.Bitmap
import android.media.ExifInterface
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.MediaStore.Files.FileColumns
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

const val MIN_COLUMNS = 2
const val MAX_COLUMNS = 6

data class MediaItem(
    val id: Long,
    val uri: Uri,
    val isVideo: Boolean,
    val name: String,
    val dateMs: Long,
    val bucketId: Long,
    val bucket: String,
    /** Kapan dihapus permanen oleh sistem; 0 kalau tidak di tempat sampah. */
    val expiresMs: Long = 0,
    val sizeBytes: Long = 0,
    val width: Int = 0,
    val height: Int = 0,
    val durationMs: Long = 0,
    val folder: String = "",
    val mime: String = "",
    /** Naik setiap kali filenya berubah. */
    val generation: Long = 0,
    val volume: String = MediaStore.VOLUME_EXTERNAL_PRIMARY,
) {
    val isScreenshot: Boolean
        get() = folder.contains("screenshot", ignoreCase = true) || name.startsWith("screenshot", ignoreCase = true)
}

object MediaRepository {

    private const val PREFS = "galeri"
    private const val KEY_FAV = "fav"
    private const val KEY_HIDDEN = "hidden"
    private const val KEY_COLUMNS = "columns"

    // ---------- Galeri (MediaStore) ----------

    /** Hasilnya null kalau penyimpanan sedang tidak tersedia. [trashed] = true hanya mengambil isi tempat sampah sistem. */
    fun load(ctx: Context, trashed: Boolean = false): List<MediaItem>? {
        val list = ArrayList<MediaItem>()
        val projection = arrayOf(
            FileColumns._ID,
            FileColumns.MEDIA_TYPE,
            FileColumns.DISPLAY_NAME,
            FileColumns.DATE_ADDED,
            FileColumns.DATE_TAKEN,
            FileColumns.BUCKET_ID,
            FileColumns.BUCKET_DISPLAY_NAME,
            FileColumns.DATE_EXPIRES,
            FileColumns.SIZE,
            FileColumns.WIDTH,
            FileColumns.HEIGHT,
            FileColumns.ORIENTATION,
            FileColumns.DURATION,
            FileColumns.RELATIVE_PATH,
            FileColumns.MIME_TYPE,
            FileColumns.GENERATION_MODIFIED,
            FileColumns.VOLUME_NAME,
            FileColumns.DATE_MODIFIED,
        )
        val selection =
            "${FileColumns.MEDIA_TYPE} IN (${FileColumns.MEDIA_TYPE_IMAGE},${FileColumns.MEDIA_TYPE_VIDEO})"
        val args = Bundle().apply {
            putString(ContentResolver.QUERY_ARG_SQL_SELECTION, selection)
            if (trashed) putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_ONLY)
        }
        try {
            ctx.contentResolver.query(
                MediaStore.Files.getContentUri("external"),
                projection, args, null,
            )?.use { c ->
                val iId = c.getColumnIndexOrThrow(FileColumns._ID)
                val iType = c.getColumnIndexOrThrow(FileColumns.MEDIA_TYPE)
                val iName = c.getColumnIndexOrThrow(FileColumns.DISPLAY_NAME)
                val iAdded = c.getColumnIndexOrThrow(FileColumns.DATE_ADDED)
                val iTaken = c.getColumnIndexOrThrow(FileColumns.DATE_TAKEN)
                val iBucketId = c.getColumnIndexOrThrow(FileColumns.BUCKET_ID)
                val iBucket = c.getColumnIndexOrThrow(FileColumns.BUCKET_DISPLAY_NAME)
                val iExpires = c.getColumnIndexOrThrow(FileColumns.DATE_EXPIRES)
                val iSize = c.getColumnIndexOrThrow(FileColumns.SIZE)
                val iWidth = c.getColumnIndexOrThrow(FileColumns.WIDTH)
                val iHeight = c.getColumnIndexOrThrow(FileColumns.HEIGHT)
                val iOrientation = c.getColumnIndexOrThrow(FileColumns.ORIENTATION)
                val iDuration = c.getColumnIndexOrThrow(FileColumns.DURATION)
                val iPath = c.getColumnIndexOrThrow(FileColumns.RELATIVE_PATH)
                val iMime = c.getColumnIndexOrThrow(FileColumns.MIME_TYPE)
                val iGeneration = c.getColumnIndexOrThrow(FileColumns.GENERATION_MODIFIED)
                val iVolume = c.getColumnIndexOrThrow(FileColumns.VOLUME_NAME)
                val iModified = c.getColumnIndexOrThrow(FileColumns.DATE_MODIFIED)
                while (c.moveToNext()) {
                    val id = c.getLong(iId)
                    val video = c.getInt(iType) == FileColumns.MEDIA_TYPE_VIDEO
                    val taken = c.getLong(iTaken)
                    // Tanpa tanggal pengambilan, pakai yang lebih lama antara tanggal masuk dan tanggal file
                    val added = c.getLong(iAdded)
                    val modified = c.getLong(iModified).takeIf { it > 0 } ?: added
                    val date = if (taken > 0) taken else minOf(added, modified) * 1000
                    val base = if (video) {
                        MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                    } else {
                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                    }
                    // Foto yang disimpan miring: lebar dan tinggi ditukar supaya sesuai tampilan
                    val sideways = c.getInt(iOrientation) % 180 != 0
                    list += MediaItem(
                        id = id,
                        uri = ContentUris.withAppendedId(base, id),
                        isVideo = video,
                        name = c.getString(iName) ?: "",
                        dateMs = date,
                        bucketId = c.getLong(iBucketId),
                        bucket = c.getString(iBucket) ?: "Lainnya",
                        expiresMs = if (trashed) c.getLong(iExpires) * 1000 else 0,
                        sizeBytes = c.getLong(iSize),
                        width = c.getInt(if (sideways) iHeight else iWidth),
                        height = c.getInt(if (sideways) iWidth else iHeight),
                        durationMs = c.getLong(iDuration),
                        folder = c.getString(iPath) ?: "",
                        mime = c.getString(iMime) ?: "",
                        generation = c.getLong(iGeneration),
                        volume = c.getString(iVolume) ?: MediaStore.VOLUME_EXTERNAL_PRIMARY,
                    )
                }
            }
        } catch (e: SecurityException) {
            // izin belum diberikan
        } catch (e: RuntimeException) {
            Log.w("Galeri", "Gagal membaca MediaStore", e)
            // penyimpanan sedang dilepas atau dipasang ulang: jangan crash, coba lagi nanti
            return null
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

    /** Jumlah kolom grid pada posisi HP tegak. */
    fun columns(ctx: Context): Int =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_COLUMNS, 3)

    fun saveColumns(ctx: Context, n: Int) =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(KEY_COLUMNS, n).apply()

    // ---------- Simpan hasil edit ----------

    /** Menyimpan sebagai file baru di Pictures/Galeri. Hasilnya id foto baru, atau null kalau gagal. */
    fun saveBitmap(ctx: Context, bmp: Bitmap): Long? {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "Galeri_$stamp.jpg")
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Galeri")
            // Baru terlihat aplikasi lain setelah selesai ditulis
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val cr = ctx.contentResolver
        val uri = runCatching { cr.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) }.getOrNull() ?: return null
        return runCatching {
            check(cr.openOutputStream(uri)!!.use { bmp.compress(Bitmap.CompressFormat.JPEG, 95, it) })
            cr.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            ContentUris.parseId(uri)
        }.onFailure {
            Log.w("Galeri", "gagal menyimpan", it)
            runCatching { cr.delete(uri, null, null) }
        }.getOrNull()
    }

    /** Tanggal dan data kamera. Orientasi sengaja tidak ikut, karena hasil edit sudah tegak. */
    private val EXIF_KEPT = listOf(
        ExifInterface.TAG_DATETIME_ORIGINAL,
        ExifInterface.TAG_DATETIME_DIGITIZED,
        ExifInterface.TAG_DATETIME,
        ExifInterface.TAG_OFFSET_TIME_ORIGINAL,
        ExifInterface.TAG_OFFSET_TIME,
        ExifInterface.TAG_MAKE,
        ExifInterface.TAG_MODEL,
        ExifInterface.TAG_EXPOSURE_TIME,
        ExifInterface.TAG_F_NUMBER,
        ExifInterface.TAG_FOCAL_LENGTH,
    )

    private fun readExif(ctx: Context, uri: Uri): Map<String, String> = runCatching {
        ctx.contentResolver.openInputStream(uri)!!.use { input ->
            val exif = ExifInterface(input)
            EXIF_KEPT.mapNotNull { tag -> exif.getAttribute(tag)?.let { tag to it } }.toMap()
        }
    }.getOrDefault(emptyMap())

    private fun writeExif(ctx: Context, uri: Uri, values: Map<String, String>) {
        runCatching {
            ctx.contentResolver.openFileDescriptor(uri, "rw")!!.use { fd ->
                val exif = ExifInterface(fd.fileDescriptor)
                values.forEach { (tag, value) -> exif.setAttribute(tag, value) }
                exif.saveAttributes()
            }
        }
    }

    /** Menimpa foto asli. Pemanggil harus sudah mendapat izin tulis dari createWriteRequest. */
    fun overwrite(ctx: Context, uri: Uri, bmp: Bitmap): Boolean = runCatching {
        val format: Bitmap.CompressFormat
        val quality: Int
        when (ctx.contentResolver.getType(uri)) {
            "image/png" -> { format = Bitmap.CompressFormat.PNG; quality = 100 }
            "image/webp" -> { format = Bitmap.CompressFormat.WEBP_LOSSLESS; quality = 100 }
            else -> { format = Bitmap.CompressFormat.JPEG; quality = 95 }
        }
        val old = if (format == Bitmap.CompressFormat.JPEG) readExif(ctx, uri) else emptyMap()
        val ok = ctx.contentResolver.openOutputStream(uri, "wt")!!.use { out ->
            bmp.compress(format, quality, out)
        }
        if (ok && old.isNotEmpty()) writeExif(ctx, uri, old)
        ok
    }.getOrDefault(false)
}

private const val OBSERVER_DELAY_MS = 600L
private const val RETRY_COUNT = 5
private const val RETRY_DELAY_MS = 2_000L

class GalleryViewModel(app: Application) : AndroidViewModel(app) {

    private val _items = MutableStateFlow<List<MediaItem>>(emptyList())
    val items: StateFlow<List<MediaItem>> = _items

    private val _trash = MutableStateFlow<List<MediaItem>>(emptyList())
    val trash: StateFlow<List<MediaItem>> = _trash

    private val _favs = MutableStateFlow<Set<Long>>(emptySet())
    val favs: StateFlow<Set<Long>> = _favs

    private val _hidden = MutableStateFlow<Set<Long>>(emptySet())
    val hidden: StateFlow<Set<Long>> = _hidden

    private val _vault = MutableStateFlow<List<MediaItem>>(emptyList())
    val vault: StateFlow<List<MediaItem>> = _vault

    private val _scan = MutableStateFlow<Scan?>(null)
    val scan: StateFlow<Scan?> = _scan
    private var scanJob: Job? = null

    fun findDuplicates(items: List<MediaItem>) {
        scanJob?.cancel()
        _scan.value = Scan(0, 0, true, emptyList())
        scanJob = viewModelScope.launch {
            val groups = withContext(Dispatchers.IO) {
                Cleaner.duplicates(getApplication<Application>(), items, { !isActive }) { done, total ->
                    if (isActive) _scan.value = Scan(done, total, true, emptyList())
                }
            }
            _scan.value = Scan(0, 0, false, groups)
        }
    }

    fun stopScan() {
        scanJob?.cancel()
        _scan.value = null
    }

    private val _columns = MutableStateFlow(MediaRepository.columns(app))
    val columns: StateFlow<Int> = _columns

    fun setColumns(n: Int) {
        val next = n.coerceIn(MIN_COLUMNS, MAX_COLUMNS)
        if (next == _columns.value) return
        _columns.value = next
        MediaRepository.saveColumns(getApplication<Application>(), next)
    }

    // ---------- pekerjaan panjang (tetap jalan saat layar diputar) ----------

    private val _work = MutableStateFlow<Work?>(null)
    val work: StateFlow<Work?> = _work

    @Volatile
    private var stopWork = false

    fun stopWork() {
        stopWork = true
    }

    /** Menjalankan [step] untuk setiap file di latar, lalu [finish] dengan jumlah yang berhasil. */
    fun runWork(
        title: String,
        targets: List<MediaItem>,
        step: (MediaItem, stopped: () -> Boolean) -> Boolean,
        finish: (ok: Int) -> Unit,
    ) {
        if (_work.value != null) return
        stopWork = false
        _work.value = Work(title, 0, targets.size)
        viewModelScope.launch {
            var ok = 0
            for ((i, item) in targets.withIndex()) {
                if (stopWork) break
                _work.value = Work(title, i, targets.size)
                if (withContext(Dispatchers.IO) { step(item) { stopWork } }) ok++
            }
            _work.value = null
            finish(ok)
            refresh()
        }
    }

    private var loading: Job? = null

    // Foto baru atau yang dihapus aplikasi lain langsung terlihat tanpa membuka ulang app
    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) = refresh(OBSERVER_DELAY_MS)
    }

    init {
        app.contentResolver.registerContentObserver(MediaStore.Files.getContentUri("external"), true, observer)
    }

    override fun onCleared() {
        getApplication<Application>().contentResolver.unregisterContentObserver(observer)
    }

    fun refresh(delayMs: Long = 0) {
        val ctx = getApplication<Application>()
        _favs.value = MediaRepository.favorites(ctx)
        _hidden.value = MediaRepository.hidden(ctx)
        loading?.cancel()
        loading = viewModelScope.launch {
            delay(delayMs)
            repeat(RETRY_COUNT) {
                val items = withContext(Dispatchers.IO) { MediaRepository.load(ctx) }
                val trash = withContext(Dispatchers.IO) { MediaRepository.load(ctx, trashed = true) }
                _vault.value = withContext(Dispatchers.IO) { Vault.load(ctx) }
                if (items != null) _items.value = items
                if (trash != null) _trash.value = trash
                if (items != null && trash != null) return@launch
                delay(RETRY_DELAY_MS)
            }
        }
    }

    fun setFavorite(ids: Set<Long>, on: Boolean) {
        val next = if (on) _favs.value + ids else _favs.value - ids
        _favs.value = next
        MediaRepository.saveFavorites(getApplication<Application>(), next)
    }

    fun setHidden(ids: Set<Long>, on: Boolean) {
        val next = if (on) _hidden.value + ids else _hidden.value - ids
        _hidden.value = next
        MediaRepository.saveHidden(getApplication<Application>(), next)
    }
}
