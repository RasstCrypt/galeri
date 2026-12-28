package com.galeri.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Paint
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max

const val MAX_COLLAGE = 4

/** Dua sampai empat foto, atau tepat dua file kalau ada videonya. */
fun canCollage(items: List<MediaItem>): Boolean =
    if (items.any { it.isVideo }) items.size == 2 else items.size in 2..MAX_COLLAGE

/** Pembagian bingkai dalam pecahan 0..1. */
private fun layouts(n: Int): List<Pair<String, List<Rect>>> {
    val rows = List(n) { Rect(0f, it / n.toFloat(), 1f, (it + 1) / n.toFloat()) }
    val columns = List(n) { Rect(it / n.toFloat(), 0f, (it + 1) / n.toFloat(), 1f) }
    val m = n - 1
    val topBig = listOf(Rect(0f, 0f, 1f, 0.6f)) + List(m) { Rect(it / m.toFloat(), 0.6f, (it + 1) / m.toFloat(), 1f) }
    val leftBig = listOf(Rect(0f, 0f, 0.6f, 1f)) + List(m) { Rect(0.6f, it / m.toFloat(), 1f, (it + 1) / m.toFloat()) }
    val grid = listOf(Rect(0f, 0f, 0.5f, 0.5f), Rect(0.5f, 0f, 1f, 0.5f), Rect(0f, 0.5f, 0.5f, 1f), Rect(0.5f, 0.5f, 1f, 1f))
    return buildList {
        if (n == 4) add("Kotak" to grid)
        add("Atas bawah" to rows)
        add("Kiri kanan" to columns)
        if (n > 2) {
            add("Besar di atas" to topBig)
            add("Besar di kiri" to leftBig)
        }
    }
}

/** Kotak dalam piksel, dengan jarak yang sama di tepi dan di antara foto. */
private fun Rect.cell(w: Float, h: Float, gap: Float): Rect {
    val g = gap * max(w, h)
    return Rect(
        g / 2 + left * (w - g) + g / 2,
        g / 2 + top * (h - g) + g / 2,
        g / 2 + right * (w - g) - g / 2,
        g / 2 + bottom * (h - g) - g / 2,
    )
}

/** Menggambar foto sampai memenuhi kotak. [focus] 0..1 menentukan bagian mana yang terlihat. */
private fun drawCell(canvas: android.graphics.Canvas, photo: Bitmap, cell: Rect, focus: Offset) {
    val scale = max(cell.width / photo.width, cell.height / photo.height)
    val w = cell.width / scale
    val h = cell.height / scale
    val x = (photo.width - w) * focus.x
    val y = (photo.height - h) * focus.y
    canvas.save()
    canvas.clipRect(cell.left, cell.top, cell.right, cell.bottom)
    canvas.translate(cell.left - x * scale, cell.top - y * scale)
    canvas.scale(scale, scale)
    canvas.drawBitmap(photo, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG))
    canvas.restore()
}

/** Hasil akhir dibuat dua kali ukuran video, misalnya 2160 x 3840. */
private fun render(
    ctx: Context, items: List<MediaItem>, cells: List<Rect>, focus: Map<Long, Offset>, frame: Frame, gap: Float, back: Int,
): Long? = runCatching {
    val w = frame.w * 2
    val h = frame.h * 2
    val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(out)
    canvas.drawColor(back)
    items.forEachIndexed { i, m ->
        // Satu per satu, supaya hanya satu foto besar yang ada di memori
        val photo = decodeEditable(ctx, m.uri, max(w, h) * 2, 16_000_000L)
        drawCell(canvas, photo, cells[i].cell(w.toFloat(), h.toFloat(), gap), focus[m.id] ?: Offset(0.5f, 0.5f))
        photo.recycle()
    }
    MediaRepository.saveBitmap(ctx, out)
}.onFailure { Log.w("Galeri", "gagal membuat kolase foto", it) }.getOrNull()

@Composable
fun PhotoCollage(items: List<MediaItem>, onClose: () -> Unit, onSaved: (Long) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val options = remember { layouts(items.size) }
    var order by remember { mutableStateOf(items) }
    var layout by remember { mutableStateOf(options[0]) }
    var frame by remember { mutableStateOf(Frame.Potret) }
    var gap by remember { mutableFloatStateOf(0.012f) }
    var back by remember { mutableStateOf(Color.White) }
    var focus by remember { mutableStateOf<Map<Long, Offset>>(emptyMap()) }
    var photos by remember { mutableStateOf<Map<Long, Bitmap>>(emptyMap()) }
    var active by remember { mutableIntStateOf(-1) }
    var failed by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        items.forEach { m ->
            val b = withContext(Dispatchers.IO) { runCatching { decodeEditable(ctx, m.uri, 1280, Long.MAX_VALUE) }.getOrNull() }
            if (b == null) failed = true else photos = photos + (m.id to b)
        }
    }

    fun save() {
        busy = true
        scope.launch {
            val id = withContext(Dispatchers.Default) { render(ctx, order, layout.second, focus, frame, gap, back.toArgb()) }
            busy = false
            Toast.makeText(ctx, if (id != null) "Kolase disimpan di Pictures/Galeri" else "Gagal menyimpan", Toast.LENGTH_SHORT).show()
            if (id != null) onSaved(id)
        }
    }

    BackHandler { if (!busy) onClose() }
    Column(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .blockTouches()
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        EditBar("Kolase foto", photos.size == items.size && !busy, { if (!busy) onClose() }, ::save)
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(8.dp),
            contentAlignment = Alignment.Center,
        ) {
            val cells by rememberUpdatedState(layout.second)
            val primary = MaterialTheme.colorScheme.primary
            Canvas(
                Modifier
                    .aspectRatio(frame.w.toFloat() / frame.h, matchHeightConstraintsFirst = frame.h > frame.w)
                    .pointerInput(Unit) {
                        detectTapGestures { p ->
                            val hit = cells.indexOfFirst { it.contains(Offset(p.x / size.width, p.y / size.height)) }
                            if (active >= 0 && hit >= 0 && hit != active) {
                                order = order.toMutableList().also { l ->
                                    val t = l[active]
                                    l[active] = l[hit]
                                    l[hit] = t
                                }
                                active = -1
                            } else {
                                active = if (hit == active) -1 else hit
                            }
                        }
                    }
                    .pointerInput(Unit) {
                        var held = -1
                        detectDragGestures(
                            onDragStart = { p -> held = cells.indexOfFirst { it.contains(Offset(p.x / size.width, p.y / size.height)) } },
                            onDrag = { change, d ->
                                val m = order.getOrNull(held)
                                val b = m?.let { photos[it.id] }
                                if (m != null && b != null) {
                                    change.consume()
                                    val c = cells[held].cell(size.width.toFloat(), size.height.toFloat(), gap)
                                    val scale = max(c.width / b.width, c.height / b.height)
                                    val extraX = b.width * scale - c.width
                                    val extraY = b.height * scale - c.height
                                    val f = focus[m.id] ?: Offset(0.5f, 0.5f)
                                    focus = focus + (
                                        m.id to Offset(
                                            if (extraX > 1f) (f.x - d.x / extraX).coerceIn(0f, 1f) else f.x,
                                            if (extraY > 1f) (f.y - d.y / extraY).coerceIn(0f, 1f) else f.y,
                                        )
                                        )
                                }
                            },
                        )
                    },
            ) {
                drawRect(back)
                order.forEachIndexed { i, m ->
                    val c = layout.second[i].cell(size.width, size.height, gap)
                    val b = photos[m.id]
                    if (b != null) {
                        drawCell(drawContext.canvas.nativeCanvas, b, c, focus[m.id] ?: Offset(0.5f, 0.5f))
                    } else {
                        drawRect(Color(0xFF26262A), c.topLeft, c.size)
                    }
                    if (i == active) drawRect(primary, c.topLeft, c.size, style = Stroke(4.dp.toPx()))
                }
            }
            if (busy) CircularProgressIndicator()
        }
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
        ) {
            Chips(options.map { it.first }, layout.first) { l ->
                layout = options.first { it.first == l }
                active = -1
            }
            Chips(Frame.entries.map { it.label }, frame.label) { l -> frame = Frame.entries.first { it.label == l } }
            ColorRow(back) { back = it }
            Slider(value = gap, onValueChange = { gap = it }, valueRange = 0f..0.05f)
            Hint(
                when {
                    failed -> "Ada foto yang tidak bisa dibuka"
                    active >= 0 -> "Ketuk foto lain untuk menukar tempatnya"
                    else -> "Seret foto untuk menggeser isinya. Ketuk dua foto bergantian untuk menukar."
                },
            )
        }
    }
}
