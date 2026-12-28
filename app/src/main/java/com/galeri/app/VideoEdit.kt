package com.galeri.app

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.util.Log
import android.view.TextureView
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

private const val STRIP_FRAMES = 8
private val Speeds = listOf("0,5×" to 0.5f, "1×" to 1f, "1,5×" to 1.5f, "2×" to 2f, "4×" to 4f)

private fun precise(ms: Int) = String.format(INDONESIA, "%d:%04.1f", ms / 60_000, ms % 60_000 / 1000f)

private inline fun <T> withRetriever(ctx: android.content.Context, uri: android.net.Uri, use: (MediaMetadataRetriever) -> T): T? =
    runCatching {
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(ctx, uri)
            use(r)
        } finally {
            r.release()
        }
    }.onFailure { Log.w("Galeri", "gagal membaca video", it) }.getOrNull()

@Composable
fun VideoEditor(item: MediaItem, onClose: () -> Unit, onSaved: (Long) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val video = remember(item.id) { VideoController(ctx, item.uri, 0) }
    var start by remember { mutableIntStateOf(0) }
    var end by remember { mutableIntStateOf(0) }
    var speed by remember { mutableFloatStateOf(1f) }
    var mute by remember { mutableStateOf(false) }
    var hasAudio by remember { mutableStateOf(true) }
    var strip by remember { mutableStateOf<List<Bitmap>>(emptyList()) }
    var percent by remember { mutableIntStateOf(0) }
    var job by remember { mutableStateOf<Job?>(null) }

    val length = video.duration
    LaunchedEffect(length) { if (length > 0 && end == 0) end = length }
    LaunchedEffect(item.id) {
        withContext(Dispatchers.IO) {
            withRetriever(ctx, item.uri) { r ->
                hasAudio = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes"
                val us = (r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0) * 1000
                strip = (0 until STRIP_FRAMES).mapNotNull { i ->
                    r.getScaledFrameAtTime(us * i / STRIP_FRAMES, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 160, 160)
                }
            }
        }
    }
    // Pratinjau berulang di dalam potongan yang dipilih
    LaunchedEffect(video.playing, start, end) {
        while (video.playing) {
            video.tick()
            if (end in 1..video.position) video.seekTo(start)
            delay(50)
        }
        if (video.ended && end > 0) video.seekTo(start)
    }
    LaunchedEffect(speed, video.playing) { video.setSpeed(speed) }
    LaunchedEffect(mute) { video.mute(mute) }

    fun close() {
        if (job == null) onClose()
    }

    fun save() {
        video.pause()
        percent = 0
        job = scope.launch {
            try {
                val id = VideoExport.trim(ctx, item.uri, start.toLong(), end.toLong(), speed, hasAudio, mute) { percent = it }
                Toast.makeText(ctx, if (id != null) "Disimpan di Pictures/Galeri" else "Gagal menyimpan", Toast.LENGTH_SHORT).show()
                if (id != null) onSaved(id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("Galeri", "gagal mengekspor video", e)
                Toast.makeText(ctx, "HP ini tidak bisa memproses video ini", Toast.LENGTH_LONG).show()
            } finally {
                job = null
            }
        }
    }

    fun grab() {
        video.pause()
        val at = video.position
        scope.launch {
            val id = withContext(Dispatchers.IO) {
                withRetriever(ctx, item.uri) { it.getFrameAtTime(at * 1000L, MediaMetadataRetriever.OPTION_CLOSEST) }
                    ?.let { MediaRepository.saveBitmap(ctx, it) }
            }
            Toast.makeText(ctx, if (id != null) "Frame disimpan di Pictures/Galeri" else "Gagal mengambil frame", Toast.LENGTH_SHORT).show()
        }
    }

    BackHandler { close() }
    Column(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .blockTouches()
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        EditBar("Edit video", video.ready && end - start >= 100, ::close, ::save)
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .clickable { video.toggle() },
            contentAlignment = Alignment.Center,
        ) {
            if (video.failed) {
                Text("Video ini tidak bisa dibuka", color = Color.White)
            } else {
                AndroidView(
                    factory = { TextureView(it).apply { surfaceTextureListener = video } },
                    modifier = if (video.ratio > 0f) Modifier.aspectRatio(video.ratio) else Modifier.fillMaxSize(),
                )
                if (video.ready && !video.playing) PlayBadge()
            }
        }
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            // Menunggu batas akhir terisi, karena penggeser menyimpan posisi awalnya sendiri
            if (end > 0) {
                Row(Modifier.fillMaxWidth().height(44.dp)) {
                    strip.forEach {
                        Image(it.asImageBitmap(), null, Modifier.weight(1f).fillMaxSize(), contentScale = ContentScale.Crop)
                    }
                }
                RangeSlider(
                    value = start.toFloat()..end.toFloat().coerceAtLeast(start.toFloat()),
                    onValueChange = { r ->
                        video.pause()
                        val s = r.start.toInt()
                        val e = r.endInclusive.toInt()
                        video.seekTo(if (s != start) s else e)
                        start = s
                        end = e
                    },
                    valueRange = 0f..length.toFloat(),
                    modifier = Modifier.semantics { contentDescription = "Potongan" },
                )
                Hint("${precise(start)} sampai ${precise(end)}, hasil ${precise(((end - start) / speed).toInt())}")
            }
            Chips(Speeds.map { it.first }, Speeds.first { it.second == speed }.first) { l -> speed = Speeds.first { it.first == l }.second }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                FilterChip(selected = mute, onClick = { mute = !mute }, label = { Text("Tanpa suara") })
                TextButton(enabled = video.ready, onClick = { grab() }) { Text("Ambil frame jadi foto") }
            }
        }
    }
    if (job != null) ExportDialog(percent) { job?.cancel() }
}

/** Bilah atas layar edit: kembali, judul, dan Simpan. */
@Composable
fun EditBar(title: String, canSave: Boolean, onClose: () -> Unit, onSave: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onClose) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali", tint = Color.White)
        }
        Text(title, color = Color.White, modifier = Modifier.weight(1f))
        Button(onClick = onSave, enabled = canSave, modifier = Modifier.padding(end = 8.dp)) { Text("Simpan") }
    }
}

@Composable
fun PlayBadge() = Icon(
    Icons.Filled.PlayArrow,
    contentDescription = "Dijeda",
    tint = Color.White,
    modifier = Modifier
        .size(64.dp)
        .background(Color(0x99000000), CircleShape)
        .padding(12.dp),
)
