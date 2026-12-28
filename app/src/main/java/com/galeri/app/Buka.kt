package com.galeri.app

import android.app.WallpaperManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.ImageLoader
import coil.decode.VideoFrameDecoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.roundToInt

/** Membuka satu foto atau video yang dikirim aplikasi lain, tanpa perlu izin galeri. */
class OpenActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bars = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(bars, bars)
        val uri = intent?.data
        if (uri == null) {
            finish()
            return
        }
        val item = describe(uri, intent.type)
        setContent { GaleriTheme { OpenedFile(item) { finish() } } }
    }

    private fun describe(uri: Uri, type: String?): MediaItem {
        val mime = runCatching { contentResolver.getType(uri) }.getOrNull() ?: type.orEmpty()
        var name = uri.lastPathSegment.orEmpty()
        var size = 0L
        runCatching {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    name = c.getString(0) ?: name
                    size = c.getLong(1)
                }
            }
        }
        return MediaItem(
            id = -1, uri = uri, isVideo = mime.startsWith("video"), name = name,
            dateMs = 0, bucketId = 0, bucket = "", sizeBytes = size, mime = mime,
        )
    }
}

@Composable
private fun OpenedFile(item: MediaItem, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val loader = remember { ImageLoader.Builder(ctx).components { add(VideoFrameDecoder.Factory()) }.build() }
    var editing by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf(false) }
    var wallpaper by remember { mutableStateOf(false) }

    Viewer(
        items = listOf(item),
        startIndex = 0,
        loader = loader,
        favs = emptySet(),
        onClose = onClose,
        onEdit = { editing = true },
        onShare = { Sharing.send(ctx, listOf(item), listOf(item.uri)) },
        onPlay = { playing = true },
        onWallpaper = { wallpaper = true },
    )
    if (wallpaper) WallpaperDialog(item) { wallpaper = false }
    if (playing) {
        VideoPlayer(
            item = item,
            onClose = { playing = false },
            onOpenExternal = {
                playing = false
                openVideoExternally(ctx, item)
            },
        )
    }
    if (editing && item.isVideo) {
        VideoEditor(item, onClose = { editing = false }, onSaved = { editing = false })
    } else if (editing) {
        Editor(item = item, onClose = { editing = false }, onSavedCopy = { editing = false }, onOverwrite = null)
    }
}

/** Memasang foto sebagai wallpaper, dipotong di tengah mengikuti bentuk layar. */
private fun setWallpaper(ctx: Context, uri: Uri, which: Int): Boolean = runCatching {
    val metrics = ctx.resources.displayMetrics
    val screen = ctx.getSystemService(android.view.WindowManager::class.java).maximumWindowMetrics.bounds
    val sw = minOf(screen.width(), screen.height()).coerceAtLeast(metrics.widthPixels.coerceAtMost(metrics.heightPixels))
    val sh = maxOf(screen.width(), screen.height())
    val src = decodeEditable(ctx, uri, sh * 3, 24_000_000L)
    val scale = max(sw.toFloat() / src.width, sh.toFloat() / src.height)
    val w = (sw / scale).roundToInt().coerceIn(1, src.width)
    val h = (sh / scale).roundToInt().coerceIn(1, src.height)
    val cut = Bitmap.createBitmap(src, (src.width - w) / 2, (src.height - h) / 2, w, h)
    val out = if (scale < 1f) Bitmap.createScaledBitmap(cut, sw, sh, true) else cut
    WallpaperManager.getInstance(ctx).setBitmap(out, null, true, which) != 0
}.onFailure { Log.w("Galeri", "gagal memasang wallpaper", it) }.getOrDefault(false)

@Composable
fun WallpaperDialog(item: MediaItem, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    val both = WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK
    AlertDialog(
        onDismissRequest = { if (!busy) onClose() },
        title = { Text("Jadikan wallpaper") },
        text = {
            Column {
                Text(if (busy) "Memasang…" else "Foto dipotong di tengah mengikuti bentuk layar.")
                if (!busy) {
                    listOf(
                        "Layar utama" to WallpaperManager.FLAG_SYSTEM,
                        "Layar kunci" to WallpaperManager.FLAG_LOCK,
                        "Keduanya" to both,
                    ).forEach { (label, which) ->
                        Text(
                            label,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    busy = true
                                    scope.launch {
                                        val ok = withContext(Dispatchers.IO) { setWallpaper(ctx, item.uri, which) }
                                        Toast.makeText(ctx, if (ok) "Wallpaper terpasang" else "Gagal memasang wallpaper", Toast.LENGTH_SHORT).show()
                                        onClose()
                                    }
                                }
                                .padding(vertical = 14.dp),
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(enabled = !busy, onClick = onClose) { Text("Batal") } },
    )
}
