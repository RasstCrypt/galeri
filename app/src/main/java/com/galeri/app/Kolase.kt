package com.galeri.app

import android.media.MediaMetadataRetriever
import android.util.Log
import android.view.TextureView
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import coil.ImageLoader
import coil.compose.AsyncImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Frame(val label: String, val w: Int, val h: Int) {
    Story("9:16", 1080, 1920),
    Potret("4:5", 1080, 1350),
    Persegi("1:1", 1080, 1080),
    Lebar("16:9", 1920, 1080),
}

private enum class CollageTab { Susunan, Suara, Teks }

private const val STACKED = "Atas bawah"
private const val SIDE = "Kiri kanan"
private const val FILL = "Penuhi kotak"
private const val WHOLE = "Tampil utuh"
private const val SILENT = "Tanpa suara"
private const val REPEAT = "Ulangi yang pendek"
private const val FREEZE = "Tahan gambar terakhir"

/** Menggabungkan dua video, atau satu video dan satu foto, dalam satu bingkai dengan teks. */
@Composable
fun VideoCollage(items: List<MediaItem>, loader: ImageLoader, onClose: () -> Unit, onSaved: (Long) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var boxes by remember { mutableStateOf(items) }
    val players = remember {
        items.filter { it.isVideo }.associate { it.id to VideoController(ctx, it.uri, 0, loop = true, startMuted = true) }
    }
    var tab by remember { mutableStateOf(CollageTab.Susunan) }
    var frame by remember { mutableStateOf(Frame.Story) }
    var stacked by remember { mutableStateOf(true) }
    var fill by remember { mutableStateOf(true) }
    var soundId by remember { mutableStateOf(items.firstOrNull { it.isVideo }?.id) }
    var repeat by remember { mutableStateOf(true) }
    var labels by remember { mutableStateOf<List<EditOp.Label>>(emptyList()) }
    var active by remember { mutableIntStateOf(-1) }
    var typing by remember { mutableStateOf(false) }
    var asking by remember { mutableStateOf(false) }
    var percent by remember { mutableIntStateOf(0) }
    var job by remember { mutableStateOf<Job?>(null) }

    LaunchedEffect(soundId) { players.forEach { (id, p) -> p.mute(id != soundId) } }

    fun close() {
        if (labels.isEmpty()) onClose() else asking = true
    }

    fun change(update: (EditOp.Label) -> EditOp.Label) {
        labels = labels.mapIndexed { i, l -> if (i == active) update(l) else l }
    }

    fun save() {
        players.values.forEach { it.pause() }
        percent = 0
        job = scope.launch {
            try {
                val plan = withContext(Dispatchers.IO) {
                    CollagePlan(
                        boxes = boxes.map { CollageBox(it.uri, it.isVideo, if (it.isVideo) exactDuration(ctx, it) else 0) },
                        width = frame.w, height = frame.h, stacked = stacked, fill = fill,
                        sound = boxes.indexOfFirst { it.id == soundId }, repeat = repeat, labels = labels,
                    )
                }
                val id = VideoExport.collage(ctx, plan) { percent = it }
                Toast.makeText(ctx, if (id != null) "Kolase disimpan di Pictures/Galeri" else "Gagal menyimpan", Toast.LENGTH_SHORT).show()
                if (id != null) onSaved(id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("Galeri", "gagal membuat kolase", e)
                Toast.makeText(ctx, "HP ini tidak sanggup menggabungkan kedua video ini", Toast.LENGTH_LONG).show()
            } finally {
                job = null
            }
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
        EditBar("Kolase video", players.values.all { it.ready }, ::close, ::save)
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.aspectRatio(frame.w.toFloat() / frame.h, matchHeightConstraintsFirst = frame.h > frame.w).background(Color(0xFF161618))) {
                boxes.forEachIndexed { i, m ->
                    key(m.id) {
                        Box(
                            Modifier
                                .then(if (stacked) Modifier.fillMaxWidth().fillMaxHeight(0.5f) else Modifier.fillMaxHeight().fillMaxWidth(0.5f))
                                .align(if (i == 0) Alignment.TopStart else Alignment.BottomEnd),
                        ) { Cell(m, players[m.id], loader, fill) }
                    }
                }
                LabelLayer(
                    labels = labels,
                    active = if (tab == CollageTab.Teks) active else -1,
                    onTap = { hit ->
                        if (hit >= 0) {
                            tab = CollageTab.Teks
                            if (active == hit) typing = true else active = hit
                        } else {
                            active = -1
                            val play = players.values.none { it.playing }
                            players.values.forEach { if (play) it.play() else it.pause() }
                        }
                    },
                    onMove = { i, center ->
                        tab = CollageTab.Teks
                        active = i
                        change { it.copy(center = center) }
                    },
                )
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            CollageTab.entries.forEach { t ->
                TextButton(onClick = { tab = t }) {
                    Text(
                        t.name,
                        color = if (t == tab) MaterialTheme.colorScheme.primary else Color.White,
                        fontWeight = if (t == tab) FontWeight.Bold else FontWeight.Normal,
                    )
                }
            }
        }
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 156.dp)
                .padding(horizontal = 16.dp, vertical = 4.dp),
        ) {
            when (tab) {
                CollageTab.Susunan -> {
                    Chips(Frame.entries.map { it.label }, frame.label) { l -> frame = Frame.entries.first { it.label == l } }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) { Chips(listOf(STACKED, SIDE), if (stacked) STACKED else SIDE) { stacked = it == STACKED } }
                        TextButton(onClick = { boxes = boxes.reversed() }) { Text("Tukar") }
                    }
                    Chips(listOf(FILL, WHOLE), if (fill) FILL else WHOLE) { fill = it == FILL }
                }
                CollageTab.Suara -> {
                    val names = boxes.mapIndexedNotNull { i, m -> if (m.isVideo) "Suara kotak ${i + 1}" to m.id else null }
                    Chips(names.map { it.first } + SILENT, names.firstOrNull { it.second == soundId }?.first ?: SILENT) { l ->
                        soundId = names.firstOrNull { it.first == l }?.second
                    }
                    if (names.size > 1) {
                        Chips(listOf(REPEAT, FREEZE), if (repeat) REPEAT else FREEZE) { repeat = it == REPEAT }
                    }
                    Hint("Panjang hasil mengikuti video terpanjang.")
                }
                CollageTab.Teks -> {
                    val now = labels.getOrNull(active)
                    if (now != null) {
                        ColorRow(Color(now.color)) { c -> change { it.copy(color = c.toArgb()) } }
                        Slider(value = now.size, onValueChange = { s -> change { it.copy(size = s) } }, valueRange = 0.02f..0.16f)
                        TextStyleRow(now.font, now.boxed) { f, b -> change { it.copy(font = f, boxed = b) } }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = {
                            active = -1
                            typing = true
                        }) { Text("Tambah teks") }
                        if (now != null) {
                            TextButton(onClick = { typing = true }) { Text("Ubah") }
                            TextButton(onClick = {
                                labels = labels.filterIndexed { i, _ -> i != active }
                                active = -1
                            }) { Text("Hapus teks") }
                        }
                    }
                    Hint(if (now != null) "Seret teks untuk menggeser." else "Ketuk teks di pratinjau untuk mengubahnya.")
                }
            }
        }
    }

    if (typing) {
        TextDialog(labels.getOrNull(active)?.text.orEmpty(), onClose = { typing = false }) { text ->
            typing = false
            if (active in labels.indices) {
                if (text.isEmpty()) {
                    labels = labels.filterIndexed { i, _ -> i != active }
                    active = -1
                } else {
                    change { it.copy(text = text) }
                }
            } else if (text.isNotEmpty()) {
                labels = labels + EditOp.Label(text, Offset(0.5f, 0.5f), 0.05f, Color.White.toArgb())
                active = labels.lastIndex
            }
        }
    }
    if (asking) {
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text("Buang kolase ini?") },
            text = { Text("Kolase belum disimpan.") },
            confirmButton = { TextButton(onClick = onClose) { Text("Buang") } },
            dismissButton = { TextButton(onClick = { asking = false }) { Text("Lanjut edit") } },
        )
    }
    if (job != null) ExportDialog(percent) { job?.cancel() }
}

private fun exactDuration(ctx: android.content.Context, item: MediaItem): Long {
    val r = MediaMetadataRetriever()
    return try {
        r.setDataSource(ctx, item.uri)
        r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: item.durationMs
    } catch (e: Exception) {
        item.durationMs
    } finally {
        r.release()
    }
}

@Composable
private fun Cell(item: MediaItem, player: VideoController?, loader: ImageLoader, fill: Boolean) {
    if (player == null) {
        AsyncImage(
            model = imageOf(item),
            contentDescription = null,
            imageLoader = loader,
            contentScale = if (fill) ContentScale.Crop else ContentScale.Fit,
            modifier = Modifier.fillMaxSize(),
        )
        return
    }
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .clipToBounds(),
        contentAlignment = Alignment.Center,
    ) {
        val ratio = player.ratio.takeIf { it > 0f } ?: (maxWidth / maxHeight)
        val byWidth = (maxWidth / maxHeight > ratio) == fill
        val w = if (byWidth) maxWidth else maxHeight * ratio
        AndroidView(
            factory = { TextureView(it).apply { surfaceTextureListener = player } },
            modifier = Modifier.requiredSize(w, w / ratio),
        )
    }
}

/** Teks di atas pratinjau: bisa diketuk dan digeser. */
@Composable
fun LabelLayer(
    labels: List<EditOp.Label>,
    active: Int,
    onTap: (Int) -> Unit,
    onMove: (Int, Offset) -> Unit,
) {
    val now by androidx.compose.runtime.rememberUpdatedState(labels)
    val tap by androidx.compose.runtime.rememberUpdatedState(onTap)
    val move by androidx.compose.runtime.rememberUpdatedState(onMove)
    Canvas(
        Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures { p -> tap(now.indexOfLast { labelBounds(it, size.width.toFloat(), size.height.toFloat()).contains(p) }) }
            }
            .pointerInput(Unit) {
                var held = -1
                var center = Offset.Zero
                detectDragGestures(
                    onDragStart = { p ->
                        held = now.indexOfLast { labelBounds(it, size.width.toFloat(), size.height.toFloat()).inflate(24f).contains(p) }
                        if (held >= 0) center = now[held].center
                    },
                    onDrag = { change, d ->
                        if (held in now.indices) {
                            change.consume()
                            center = Offset(
                                (center.x + d.x / size.width).coerceIn(0f, 1f),
                                (center.y + d.y / size.height).coerceIn(0f, 1f),
                            )
                            move(held, center)
                        }
                    },
                )
            },
    ) {
        labels.forEachIndexed { i, l ->
            drawLabel(drawContext.canvas.nativeCanvas, l, size.width, size.height)
            if (i == active) {
                val r = labelBounds(l, size.width, size.height)
                drawRect(Color.White, r.topLeft, r.size, style = Stroke(2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f))))
            }
        }
    }
}
