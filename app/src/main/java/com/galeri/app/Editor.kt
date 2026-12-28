package com.galeri.app

import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class EditMode { Potong, Putar, Warna, Blur, Teks, Stiker, Bentuk, Pena }

private const val MAX_TILT = 15f

private val Emojis = listOf("😀", "😂", "😍", "😎", "🥳", "😭", "😡", "👍", "🙏", "🔥", "❤️", "⭐", "✅", "❌", "❓", "📍", "🎉", "💯")

private enum class Ratio(val label: String, val value: Float?) {
    Bebas("Bebas", null),
    Persegi("1:1", 1f),
    Potret("4:5", 4f / 5f),
    Story("9:16", 9f / 16f),
    Lebar("16:9", 16f / 9f),
}

private val Presets = listOf(
    "Asli" to EditOp.Adjust(),
    "Cerah" to EditOp.Adjust(brightness = 0.2f, contrast = 0.1f, saturation = 0.15f),
    "Hitam putih" to EditOp.Adjust(contrast = 0.15f, saturation = -1f),
    "Hangat" to EditOp.Adjust(warmth = 0.6f, saturation = 0.1f),
    "Dingin" to EditOp.Adjust(warmth = -0.6f),
    "Tajam" to EditOp.Adjust(contrast = 0.5f, saturation = 0.1f),
)

private const val PREVIEW_SIDE = 2048
private const val MIN_CROP = 0.03f

private val Palette = listOf(
    Color.White,
    Color.Black,
    Color(0xFFFF3B30),
    Color(0xFFFFD60A),
    Color(0xFF34C759),
    Color(0xFF0A84FF),
    Color(0xFFFF2D92),
)

private val Full = Rect(0f, 0f, 1f, 1f)

/** Area terbesar dengan rasio [ratio] (lebar/tinggi) di tengah foto, dalam pecahan. */
private fun centered(ratio: Float, w: Int, h: Int): Rect {
    val k = ratio * h / w
    val cw = min(1f, k)
    val ch = min(1f, 1f / k)
    return Rect((1 - cw) / 2, (1 - ch) / 2, (1 + cw) / 2, (1 + ch) / 2)
}

/** Kotak dari sudut tetap [a] ke jari [p]; [k] adalah lebar/tinggi dalam pecahan kalau rasio dikunci. */
private fun boxFrom(a: Offset, p: Offset, k: Float?): Rect {
    val right = p.x >= a.x
    val down = p.y >= a.y
    var w = abs(p.x - a.x)
    var h = abs(p.y - a.y)
    if (k != null) {
        w = max(w, h * k).coerceIn(MIN_CROP, 1f)
        val maxW = if (right) 1f - a.x else a.x
        val maxH = if (down) 1f - a.y else a.y
        w = min(w, min(maxW, maxH * k))
        h = w / k
    }
    return Rect(
        if (right) a.x else a.x - w,
        if (down) a.y else a.y - h,
        if (right) a.x + w else a.x,
        if (down) a.y + h else a.y,
    )
}

@Composable
fun Editor(
    item: MediaItem,
    onClose: () -> Unit,
    onSavedCopy: (Long) -> Unit,
    /** Null kalau file asli tidak boleh ditimpa, misalnya dari aplikasi lain. */
    onOverwrite: ((Bitmap) -> Unit)?,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    var base by remember { mutableStateOf<Bitmap?>(null) }
    var bmp by remember { mutableStateOf<Bitmap?>(null) }
    var ops by remember { mutableStateOf<List<EditOp>>(emptyList()) }
    // Langkah yang sudah terlihat di bmp; sisanya masih dirender di latar
    var drawn by remember { mutableStateOf<List<EditOp>>(emptyList()) }
    val past = remember { mutableStateListOf<List<EditOp>>() }
    val future = remember { mutableStateListOf<List<EditOp>>() }
    var job by remember { mutableStateOf<Job?>(null) }

    var mode by remember { mutableStateOf(EditMode.Potong) }
    var penColor by remember { mutableStateOf(Color(0xFFFF3B30)) }
    var strokeFrac by remember { mutableFloatStateOf(0.012f) }
    var textFrac by remember { mutableFloatStateOf(0.06f) }
    var selection by remember { mutableStateOf<Rect?>(null) }
    var ratio by remember { mutableStateOf(Ratio.Bebas) }
    val pen = remember { mutableStateListOf<Offset>() }
    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    // Belum menjadi langkah: masih bisa digeser atau diubah
    var draft by remember { mutableStateOf<EditOp.Label?>(null) }
    var adjust by remember { mutableStateOf(EditOp.Adjust()) }
    var tilt by remember { mutableFloatStateOf(0f) }
    var shape by remember { mutableStateOf<EditOp.Shape?>(null) }
    var shapeKind by remember { mutableStateOf(ShapeKind.Panah) }
    var font by remember { mutableStateOf(TextFont.Tebal) }
    var boxed by remember { mutableStateOf(false) }

    var typing by remember { mutableStateOf(false) }
    var showSave by remember { mutableStateOf(false) }
    var showDiscard by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(item.id) {
        val b = withContext(Dispatchers.IO) {
            runCatching { decodeEditable(ctx, item.uri, PREVIEW_SIDE, Long.MAX_VALUE) }.getOrNull()
        }
        base = b
        bmp = b
        failed = b == null
    }

    // ---------- langkah edit ----------

    fun show(next: List<EditOp>) {
        val b = base ?: return
        val shown = bmp ?: return
        // Kalau hanya menambah langkah, cukup lanjutkan dari gambar yang sekarang
        val extends = next.size >= drawn.size && next.subList(0, drawn.size) == drawn
        val from = if (extends) shown else b
        val todo = if (extends) next.drop(drawn.size) else next
        ops = next
        job?.cancel()
        job = scope.launch {
            val out = withContext(Dispatchers.Default) {
                if (todo.isEmpty()) from else renderOps(from.copy(Bitmap.Config.ARGB_8888, true), todo)
            }
            bmp = out
            drawn = next
        }
    }

    fun commit(next: List<EditOp>) {
        past.add(ops)
        future.clear()
        show(next)
    }

    /** Teks dan warna yang masih dalam pengaturan dijadikan langkah tetap. */
    fun settle(): List<EditOp> {
        val d = draft
        val a = adjust
        val next = ops + listOfNotNull(d, a.takeIf { !it.isNeutral }, EditOp.Straighten(tilt).takeIf { it.degrees != 0f })
        if (next.size != ops.size) commit(next)
        draft = null
        adjust = EditOp.Adjust()
        tilt = 0f
        return next
    }

    fun undoLast() {
        when {
            draft != null -> draft = null
            !adjust.isNeutral -> adjust = EditOp.Adjust()
            tilt != 0f -> tilt = 0f
            past.isNotEmpty() -> {
                future.add(ops)
                show(past.removeAt(past.lastIndex))
            }
        }
        selection = null
    }

    fun redoLast() {
        if (future.isEmpty()) return
        past.add(ops)
        show(future.removeAt(future.lastIndex))
        selection = null
    }

    val changed = ops.isNotEmpty() || draft != null || !adjust.isNeutral || tilt != 0f

    fun requestClose() {
        if (changed) showDiscard = true else onClose()
    }

    fun openMode(m: EditMode) {
        settle()
        mode = m
        selection = null
        ratio = Ratio.Bebas
        pen.clear()
        shape = null
    }

    fun applySelection() {
        val r = selection ?: return
        if (r.width < MIN_CROP / 2 || r.height < MIN_CROP / 2) return
        commit(ops + if (mode == EditMode.Potong) EditOp.Crop(r, ratio.value) else EditOp.Blur(r))
        selection = null
        ratio = Ratio.Bebas
    }

    /** Merender foto asli dengan semua langkah, lalu menyerahkannya ke [use]. */
    fun export(use: suspend (Bitmap) -> Unit) {
        val all = settle()
        busy = true
        scope.launch {
            val out = withContext(Dispatchers.Default) { renderFull(ctx, item.uri, all) }
            if (out == null) {
                Toast.makeText(ctx, "Gagal menyimpan", Toast.LENGTH_SHORT).show()
            } else {
                use(out)
            }
            busy = false
        }
    }

    fun saveCopy() = export { out ->
        val id = withContext(Dispatchers.IO) { MediaRepository.saveBitmap(ctx, out) }
        Toast.makeText(
            ctx,
            if (id != null) "Disimpan di Pictures/Galeri (${out.width} × ${out.height})" else "Gagal menyimpan",
            Toast.LENGTH_SHORT,
        ).show()
        if (id != null) onSavedCopy(id)
    }

    // ---------- koordinat layar <-> foto (pecahan 0..1) ----------

    fun toImage(pos: Offset): Offset {
        val b = bmp ?: return Offset.Zero
        val s = min(boxSize.width.toFloat() / b.width, boxSize.height.toFloat() / b.height)
        val w = b.width * s
        val h = b.height * s
        return Offset(
            ((pos.x - (boxSize.width - w) / 2f) / w).coerceIn(0f, 1f),
            ((pos.y - (boxSize.height - h) / 2f) / h).coerceIn(0f, 1f),
        )
    }

    fun fractionOf(px: Offset): Offset {
        val b = bmp ?: return Offset.Zero
        val s = min(boxSize.width.toFloat() / b.width, boxSize.height.toFloat() / b.height)
        return Offset(px.x / (b.width * s), px.y / (b.height * s))
    }

    fun tapText(pos: Offset) {
        val b = bmp ?: return
        val p = toImage(pos)
        fun hit(l: EditOp.Label) = labelBounds(l, b.width.toFloat(), b.height.toFloat())
            .contains(Offset(p.x * b.width, p.y * b.height))
        val d = draft
        if (d != null) {
            if (hit(d) && mode == EditMode.Teks) typing = true else if (!hit(d)) settle()
            return
        }
        // Teks yang sudah ditaruh bisa diambil lagi selama foto belum dipotong atau diputar sesudahnya
        val from = ops.indexOfLast { it.changesShape } + 1
        val i = (ops.lastIndex downTo from).firstOrNull { n -> (ops[n] as? EditOp.Label)?.let { hit(it) } == true }
        if (i != null) {
            val label = ops[i] as EditOp.Label
            commit(ops.filterIndexed { n, _ -> n != i })
            draft = label
            textFrac = label.size
            penColor = Color(label.color)
            font = label.font
            boxed = label.boxed
        } else if (mode == EditMode.Teks) {
            draft = EditOp.Label("", p, textFrac, penColor.toArgb(), font, boxed)
            typing = true
        }
    }

    BackHandler { requestClose() }

    Column(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .blockTouches()
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Bilah atas
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { requestClose() }) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Kembali",
                    tint = Color.White,
                )
            }
            Box(Modifier.weight(1f))
            val canUndo = !busy && (past.isNotEmpty() || draft != null || !adjust.isNeutral || tilt != 0f)
            val canRedo = !busy && future.isNotEmpty()
            IconButton(onClick = { undoLast() }, enabled = canUndo) {
                Icon(painterResource(R.drawable.ic_undo), "Urungkan", tint = if (canUndo) Color.White else Color.DarkGray)
            }
            IconButton(onClick = { redoLast() }, enabled = canRedo) {
                Icon(painterResource(R.drawable.ic_redo), "Ulangi", tint = if (canRedo) Color.White else Color.DarkGray)
            }
            Button(
                onClick = { showSave = true },
                enabled = bmp != null && !busy,
                modifier = Modifier.padding(start = 4.dp, end = 8.dp),
            ) { Text("Simpan") }
        }

        // Area foto
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .onSizeChanged { boxSize = it }
                .pointerInput(Unit) {
                    detectTapGestures { pos -> if ((mode == EditMode.Teks || mode == EditMode.Stiker) && bmp != null) tapText(pos) }
                }
                .pointerInput(Unit) {
                    val reach = 32.dp.toPx()
                    var anchor = Offset.Zero
                    var moving = false
                    detectDragGestures(
                        onDragStart = { pos ->
                            val b = bmp
                            val p = toImage(pos)
                            if (b != null) when (mode) {
                                EditMode.Pena -> {
                                    pen.clear()
                                    pen.add(p)
                                }
                                EditMode.Potong, EditMode.Blur -> {
                                    val near = fractionOf(Offset(reach, reach))
                                    val r = selection
                                    val corner = r?.let {
                                        listOf(
                                            it.topLeft to it.bottomRight, it.bottomRight to it.topLeft,
                                            it.topRight to it.bottomLeft, it.bottomLeft to it.topRight,
                                        ).firstOrNull { (c, _) -> abs(c.x - p.x) < near.x && abs(c.y - p.y) < near.y }
                                    }
                                    moving = false
                                    if (corner != null) {
                                        anchor = corner.second
                                    } else if (r != null && r.contains(p) && r != Full) {
                                        moving = true
                                    } else {
                                        anchor = p
                                        selection = Rect(p, p)
                                    }
                                }
                                EditMode.Bentuk -> shape = EditOp.Shape(shapeKind, p, p, strokeFrac, penColor.toArgb())
                                else -> {}
                            }
                        },
                        onDrag = { change, amount ->
                            val b = bmp
                            val p = toImage(change.position)
                            if (b != null) when (mode) {
                                EditMode.Pena -> {
                                    change.consume()
                                    pen.add(p)
                                }
                                EditMode.Potong, EditMode.Blur -> {
                                    change.consume()
                                    val r = selection
                                    if (moving && r != null) {
                                        val d = fractionOf(amount)
                                        selection = r.translate(
                                            d.x.coerceIn(-r.left, max(-r.left, 1f - r.right)),
                                            d.y.coerceIn(-r.top, max(-r.top, 1f - r.bottom)),
                                        )
                                    } else {
                                        val k = ratio.value?.takeIf { mode == EditMode.Potong }?.let { it * b.height / b.width }
                                        selection = boxFrom(anchor, p, k)
                                    }
                                }
                                EditMode.Bentuk -> {
                                    change.consume()
                                    shape = shape?.copy(to = p)
                                }
                                EditMode.Teks, EditMode.Stiker -> draft?.let {
                                    change.consume()
                                    val d = fractionOf(amount)
                                    draft = it.copy(
                                        center = Offset(
                                            (it.center.x + d.x).coerceIn(0f, 1f),
                                            (it.center.y + d.y).coerceIn(0f, 1f),
                                        ),
                                    )
                                }
                                else -> {}
                            }
                        },
                        onDragEnd = {
                            if (mode == EditMode.Pena && pen.isNotEmpty()) {
                                commit(ops + EditOp.Stroke(pen.toList(), strokeFrac, penColor.toArgb()))
                                pen.clear()
                            }
                            shape?.let { if (it.from != it.to) commit(ops + it) }
                            shape = null
                        },
                        onDragCancel = {
                            pen.clear()
                            shape = null
                        },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val b = bmp
                if (b != null) {
                    val s = min(size.width / b.width, size.height / b.height)
                    val dw = (b.width * s).roundToInt()
                    val dh = (b.height * s).roundToInt()
                    val ox = ((size.width - dw) / 2f).roundToInt()
                    val oy = ((size.height - dh) / 2f).roundToInt()
                    // Langkah yang belum selesai dirender tetap digambar, supaya tidak berkedip
                    val waiting = if (ops.size > drawn.size && ops.subList(0, drawn.size) == drawn) {
                        ops.drop(drawn.size).takeWhile { !it.changesShape }
                    } else {
                        emptyList()
                    }
                    val tone = waiting.filterIsInstance<EditOp.Adjust>().firstOrNull() ?: adjust
                    val degrees = (ops.getOrNull(drawn.size) as? EditOp.Straighten)?.degrees ?: tilt
                    clipRect(ox.toFloat(), oy.toFloat(), (ox + dw).toFloat(), (oy + dh).toFloat()) {
                        withTransform({
                            if (degrees != 0f) {
                                val middle = Offset(ox + dw / 2f, oy + dh / 2f)
                                val zoom = straightenZoom(degrees, dw.toFloat(), dh.toFloat())
                                rotate(degrees, middle)
                                scale(zoom, zoom, middle)
                            }
                        }) {
                            drawImage(
                                b.asImageBitmap(),
                                dstOffset = IntOffset(ox, oy),
                                dstSize = IntSize(dw, dh),
                                colorFilter = if (tone.isNeutral) null else ColorFilter.colorMatrix(ColorMatrix(tone.matrix())),
                            )
                        }
                        if (tilt != 0f) {
                            for (i in 1..5) {
                                val x = ox + dw * i / 6f
                                val y = oy + dh * i / 6f
                                drawLine(Color(0x55FFFFFF), Offset(x, oy.toFloat()), Offset(x, (oy + dh).toFloat()), 1.5f)
                                drawLine(Color(0x55FFFFFF), Offset(ox.toFloat(), y), Offset((ox + dw).toFloat(), y), 1.5f)
                            }
                        }
                    }
                    fun line(points: List<Offset>, width: Float, color: Color) {
                        val path = Path()
                        points.forEachIndexed { i, p ->
                            val x = ox + p.x * dw
                            val y = oy + p.y * dh
                            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        }
                        drawPath(
                            path,
                            color,
                            style = Stroke(width * max(dw, dh), cap = StrokeCap.Round, join = StrokeJoin.Round),
                        )
                    }
                    waiting.forEach { op ->
                        when (op) {
                            is EditOp.Stroke -> line(op.points, op.width, Color(op.color))
                            is EditOp.Shape -> translate(ox.toFloat(), oy.toFloat()) {
                                drawShape(drawContext.canvas.nativeCanvas, op, dw.toFloat(), dh.toFloat())
                            }
                            is EditOp.Label -> translate(ox.toFloat(), oy.toFloat()) {
                                drawLabel(drawContext.canvas.nativeCanvas, op, dw.toFloat(), dh.toFloat())
                            }
                            else -> {}
                        }
                    }
                    if (pen.size > 1) line(pen, strokeFrac, penColor)
                    shape?.let { op ->
                        translate(ox.toFloat(), oy.toFloat()) {
                            drawShape(drawContext.canvas.nativeCanvas, op, dw.toFloat(), dh.toFloat())
                        }
                    }
                    draft?.takeIf { it.text.isNotEmpty() }?.let { l ->
                        translate(ox.toFloat(), oy.toFloat()) {
                            drawLabel(drawContext.canvas.nativeCanvas, l, dw.toFloat(), dh.toFloat())
                            val r = labelBounds(l, dw.toFloat(), dh.toFloat())
                            drawRect(
                                Color.White,
                                r.topLeft,
                                r.size,
                                style = Stroke(2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f))),
                            )
                        }
                    }
                    selection?.let { r ->
                        val a = Offset(ox + r.left * dw, oy + r.top * dh)
                        val z = Size(r.width * dw, r.height * dh)
                        if (mode == EditMode.Potong) {
                            clipRect(a.x, a.y, a.x + z.width, a.y + z.height, ClipOp.Difference) {
                                drawRect(Color(0xAA000000), Offset(ox.toFloat(), oy.toFloat()), Size(dw.toFloat(), dh.toFloat()))
                            }
                            for (i in 1..2) {
                                val x = a.x + z.width * i / 3
                                val y = a.y + z.height * i / 3
                                drawLine(Color(0x66FFFFFF), Offset(x, a.y), Offset(x, a.y + z.height), 1.5f)
                                drawLine(Color(0x66FFFFFF), Offset(a.x, y), Offset(a.x + z.width, y), 1.5f)
                            }
                        }
                        drawRect(Color.White, a, z, style = Stroke(width = 3f))
                        for (cx in listOf(a.x, a.x + z.width)) {
                            for (cy in listOf(a.y, a.y + z.height)) drawCircle(Color.White, 6.dp.toPx(), Offset(cx, cy))
                        }
                    }
                }
            }
            if ((bmp == null && !failed) || busy) CircularProgressIndicator()
            if (failed) Text("Foto tidak bisa dibuka untuk diedit", color = Color.White)
        }

        // Pilihan mode
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            EditMode.entries.forEach { m ->
                TextButton(onClick = { openMode(m) }, enabled = bmp != null && !busy) {
                    Text(
                        m.name,
                        color = if (mode == m) MaterialTheme.colorScheme.primary else Color.White,
                        fontWeight = if (mode == m) FontWeight.Bold else FontWeight.Normal,
                    )
                }
            }
        }

        // Opsi tiap mode
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
        ) {
            when (mode) {
                EditMode.Pena -> {
                    ColorRow(penColor) { penColor = it }
                    Slider(value = strokeFrac, onValueChange = { strokeFrac = it }, valueRange = 0.004f..0.04f)
                    Hint("Atur tebal garis, lalu gambar di foto")
                }
                EditMode.Teks -> {
                    ColorRow(penColor) { c ->
                        penColor = c
                        draft = draft?.copy(color = c.toArgb())
                    }
                    Slider(
                        value = textFrac,
                        onValueChange = {
                            textFrac = it
                            draft = draft?.copy(size = it)
                        },
                        valueRange = 0.02f..0.2f,
                    )
                    TextStyleRow(font, boxed) { f, b ->
                        font = f
                        boxed = b
                        draft = draft?.copy(font = f, boxed = b)
                    }
                    if (draft != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Hint("Seret untuk menggeser", Modifier.weight(1f))
                            TextButton(onClick = { draft = null }) { Text("Hapus teks") }
                            Button(onClick = { settle() }) { Text("Selesai") }
                        }
                    } else {
                        Hint("Ketuk foto untuk menulis. Ketuk teks yang sudah ada untuk mengubahnya.")
                    }
                }
                EditMode.Stiker -> {
                    val now = draft
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                    ) {
                        Emojis.forEach { e ->
                            Text(
                                e,
                                fontSize = 28.sp,
                                modifier = Modifier
                                    .clickable {
                                        settle()
                                        draft = EditOp.Label(e, Offset(0.5f, 0.5f), 0.12f, Color.White.toArgb())
                                    }
                                    .padding(8.dp),
                            )
                        }
                    }
                    if (now != null) {
                        Slider(value = now.size, onValueChange = { draft = now.copy(size = it) }, valueRange = 0.03f..0.5f)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Hint("Seret untuk menggeser", Modifier.weight(1f))
                            TextButton(onClick = { draft = null }) { Text("Hapus stiker") }
                            Button(onClick = { settle() }) { Text("Selesai") }
                        }
                    } else {
                        Hint("Pilih stiker. Ketuk stiker di foto untuk mengubahnya lagi.")
                    }
                }
                EditMode.Bentuk -> {
                    Chips(ShapeKind.entries.map { it.name }, shapeKind.name) { shapeKind = ShapeKind.valueOf(it) }
                    ColorRow(penColor) { penColor = it }
                    Slider(value = strokeFrac, onValueChange = { strokeFrac = it }, valueRange = 0.004f..0.04f)
                    Hint("Seret di foto untuk menggambar")
                }
                EditMode.Potong -> {
                    Chips(Ratio.entries.map { it.label }, ratio.label) { label ->
                        val x = Ratio.entries.first { it.label == label }
                        ratio = x
                        val b = bmp
                        selection = if (b != null && x.value != null) centered(x.value, b.width, b.height) else null
                    }
                    ApplyRow(
                        if (selection == null) "Seret di foto untuk memilih area" else "Seret sudut untuk mengubah ukuran",
                        selection != null,
                    ) { applySelection() }
                }
                EditMode.Blur -> ApplyRow("Seret di foto untuk memilih area", selection != null) { applySelection() }
                EditMode.Putar -> {
                    LabeledSlider("Luruskan ${if (tilt == 0f) "" else String.format(INDONESIA, "%.1f°", tilt)}", tilt / MAX_TILT) { tilt = it * MAX_TILT }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        TextButton(onClick = { commit(settle() + EditOp.Rotate(3)) }) { Text("Putar kiri") }
                        TextButton(onClick = { commit(settle() + EditOp.Rotate(1)) }) { Text("Putar kanan") }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        TextButton(onClick = { commit(settle() + EditOp.Flip(true)) }) { Text("Balik mendatar") }
                        TextButton(onClick = { commit(settle() + EditOp.Flip(false)) }) { Text("Balik tegak") }
                    }
                }
                EditMode.Warna -> {
                    Chips(Presets.map { it.first }, Presets.firstOrNull { it.second == adjust }?.first) { name ->
                        adjust = Presets.first { it.first == name }.second
                    }
                    LabeledSlider("Kecerahan", adjust.brightness) { adjust = adjust.copy(brightness = it) }
                    LabeledSlider("Kontras", adjust.contrast) { adjust = adjust.copy(contrast = it) }
                    LabeledSlider("Warna", adjust.saturation) { adjust = adjust.copy(saturation = it) }
                    LabeledSlider("Kehangatan", adjust.warmth) { adjust = adjust.copy(warmth = it) }
                }
            }
        }
    }

    // ---------- dialog ----------

    val d = draft
    if (typing && d != null) {
        TextDialog(
            d.text,
            onClose = {
                if (d.text.isEmpty()) draft = null
                typing = false
            },
        ) { text ->
            draft = if (text.isEmpty()) null else d.copy(text = text)
            typing = false
        }
    }

    if (showSave) {
        AlertDialog(
            onDismissRequest = { showSave = false },
            title = { Text("Simpan hasil edit") },
            text = {
                Text(
                    "Salinan baru: foto asli tidak berubah." +
                        if (onOverwrite != null) "\nTimpa asli: foto asli diganti dan tidak bisa dikembalikan." else "",
                )
            },
            confirmButton = {
                Row {
                    TextButton(onClick = { showSave = false }) { Text("Batal") }
                    if (onOverwrite != null) {
                        TextButton(onClick = {
                            showSave = false
                            export { onOverwrite(it) }
                        }) { Text("Timpa asli") }
                    }
                    TextButton(onClick = {
                        showSave = false
                        saveCopy()
                    }) { Text("Salinan baru") }
                }
            },
        )
    }

    if (showDiscard) {
        AlertDialog(
            onDismissRequest = { showDiscard = false },
            title = { Text("Buang hasil edit?") },
            text = { Text("Perubahan yang belum disimpan akan hilang.") },
            confirmButton = {
                TextButton(onClick = {
                    showDiscard = false
                    onClose()
                }) { Text("Buang") }
            },
            dismissButton = { TextButton(onClick = { showDiscard = false }) { Text("Lanjut edit") } },
        )
    }
}

@Composable
fun Hint(text: String, modifier: Modifier = Modifier) = Text(
    text,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    style = MaterialTheme.typography.bodySmall,
    modifier = modifier,
)

@Composable
private fun ApplyRow(hint: String, enabled: Boolean, onApply: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Hint(hint, Modifier.weight(1f))
        Button(enabled = enabled, onClick = onApply) { Text("Terapkan") }
    }
}

@Composable
fun Chips(labels: List<String>, selected: String?, onPick: (String) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        labels.forEach { l -> FilterChip(selected = l == selected, onClick = { onPick(l) }, label = { Text(l) }) }
    }
}

@Composable
private fun LabeledSlider(label: String, value: Float, onChange: (Float) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            label,
            color = Color.White,
            maxLines = 1,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.width(104.dp),
        )
        Slider(
            value = value,
            // Menempel di tengah supaya mudah kembali ke nol
            onValueChange = { onChange(if (abs(it) < 0.04f) 0f else it) },
            valueRange = -1f..1f,
            modifier = Modifier
                .weight(1f)
                .height(38.dp)
                .semantics { contentDescription = label },
        )
    }
}

@Composable
fun ColorRow(selected: Color, onPick: (Color) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        Palette.forEach { c ->
            Box(
                Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(c)
                    .border(
                        if (selected == c) 3.dp else 1.dp,
                        if (selected == c) MaterialTheme.colorScheme.primary else Color.Gray,
                        CircleShape,
                    )
                    .clickable { onPick(c) },
            )
        }
    }
}

@Composable
fun TextDialog(initial: String, onClose: () -> Unit, onDone: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(if (initial.isEmpty()) "Tambah teks" else "Ubah teks") },
        text = {
            OutlinedTextField(value = text, onValueChange = { text = it }, placeholder = { Text("Tulis teks") })
        },
        confirmButton = { TextButton(onClick = { onDone(text.trim()) }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onClose) { Text("Batal") } },
    )
}

@Composable
fun TextStyleRow(font: TextFont, boxed: Boolean, onChange: (TextFont, Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilterChip(selected = boxed, onClick = { onChange(font, !boxed) }, label = { Text("Latar") })
        TextFont.entries.forEach { f -> FilterChip(selected = f == font, onClick = { onChange(f, boxed) }, label = { Text(f.label) }) }
    }
}
