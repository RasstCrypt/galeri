package com.galeri.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import android.graphics.Canvas as AndroidCanvas

enum class EditMode(val label: String) {
    Potong("Potong"),
    Blur("Blur"),
    Teks("Teks"),
    Pena("Pena"),
}

private const val MAX_EDIT_SIDE = 2048
private const val MAX_UNDO = 5

private val Palette = listOf(
    Color.White,
    Color.Black,
    Color(0xFFFF3B30),
    Color(0xFFFFD60A),
    Color(0xFF34C759),
    Color(0xFF0A84FF),
    Color(0xFFFF2D92),
)

private fun decodeForEdit(ctx: Context, uri: Uri): Bitmap? = runCatching {
    val source = ImageDecoder.createSource(ctx.contentResolver, uri)
    ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        decoder.isMutableRequired = true
        val w = info.size.width
        val h = info.size.height
        val longSide = max(w, h)
        if (longSide > MAX_EDIT_SIDE) {
            val s = MAX_EDIT_SIDE.toFloat() / longSide
            decoder.setTargetSize(
                (w * s).roundToInt().coerceAtLeast(1),
                (h * s).roundToInt().coerceAtLeast(1),
            )
        }
    }
}.getOrNull()

@Composable
fun Editor(
    item: MediaItem,
    onClose: () -> Unit,
    onSavedCopy: (Long) -> Unit,
    onOverwrite: (Bitmap) -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    var bmp by remember { mutableStateOf<Bitmap?>(null) }
    val undo = remember { mutableStateListOf<Bitmap>() }
    var version by remember { mutableIntStateOf(0) }
    var mode by remember { mutableStateOf(EditMode.Pena) }
    var penColor by remember { mutableStateOf(Color(0xFFFF3B30)) }
    var strokeFrac by remember { mutableFloatStateOf(0.012f) }
    var selection by remember { mutableStateOf<Rect?>(null) }
    val pen = remember { mutableStateListOf<Offset>() }
    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    var textAt by remember { mutableStateOf<Offset?>(null) }
    var showSave by remember { mutableStateOf(false) }
    var showDiscard by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(item.id) {
        val b = withContext(Dispatchers.IO) { decodeForEdit(ctx, item.uri) }
        if (b == null) failed = true else bmp = b
    }

    // ---------- operasi pada bitmap ----------

    fun push() {
        bmp?.copy(Bitmap.Config.ARGB_8888, true)?.let {
            undo.add(it)
            if (undo.size > MAX_UNDO) undo.removeAt(0)
        }
    }

    fun undoLast() {
        if (undo.isNotEmpty()) {
            bmp = undo.removeAt(undo.lastIndex)
            selection = null
            pen.clear()
            version++
        }
    }

    fun requestClose() {
        if (undo.isNotEmpty()) showDiscard = true else onClose()
    }

    fun commitStroke() {
        val b = bmp
        if (b == null || pen.isEmpty()) {
            pen.clear()
            return
        }
        push()
        val argb = penColor.toArgb()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = argb
            style = Paint.Style.STROKE
            strokeWidth = strokeFrac * max(b.width, b.height)
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val path = android.graphics.Path()
        pen.forEachIndexed { i, p -> if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y) }
        if (pen.size == 1) path.lineTo(pen[0].x + 0.1f, pen[0].y)
        AndroidCanvas(b).drawPath(path, paint)
        pen.clear()
        version++
    }

    fun applyBlur() {
        val b = bmp ?: return
        val r = selection ?: return
        val x = r.left.roundToInt().coerceIn(0, b.width - 1)
        val y = r.top.roundToInt().coerceIn(0, b.height - 1)
        val w = r.width.roundToInt().coerceAtMost(b.width - x)
        val h = r.height.roundToInt().coerceAtMost(b.height - y)
        if (w < 8 || h < 8) return
        push()
        val region = Bitmap.createBitmap(b, x, y, w, h)
        val f = max(6, max(w, h) / 32)
        val small = Bitmap.createScaledBitmap(region, max(1, w / f), max(1, h / f), true)
        val big = Bitmap.createScaledBitmap(small, w, h, true)
        AndroidCanvas(b).drawBitmap(big, x.toFloat(), y.toFloat(), null)
        selection = null
        version++
    }

    fun applyCrop() {
        val b = bmp ?: return
        val r = selection ?: return
        val x = r.left.roundToInt().coerceIn(0, b.width - 1)
        val y = r.top.roundToInt().coerceIn(0, b.height - 1)
        val w = r.width.roundToInt().coerceAtMost(b.width - x)
        val h = r.height.roundToInt().coerceAtMost(b.height - y)
        if (w < 8 || h < 8) return
        push()
        val cropped = Bitmap.createBitmap(b, x, y, w, h).copy(Bitmap.Config.ARGB_8888, true)
        if (cropped != null) bmp = cropped
        selection = null
        version++
    }

    fun applyText(text: String, at: Offset) {
        val b = bmp ?: return
        push()
        val size = strokeFrac * max(b.width, b.height) * 4f
        val argb = penColor.toArgb()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = argb
            textSize = size
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
            setShadowLayer(size / 12f, 0f, 0f, 0xAA000000.toInt())
        }
        val canvas = AndroidCanvas(b)
        text.lines().forEachIndexed { i, line ->
            canvas.drawText(line, at.x, at.y + i * size * 1.15f, paint)
        }
        version++
    }

    fun saveCopy() {
        val b = bmp ?: return
        busy = true
        scope.launch {
            val id = withContext(Dispatchers.IO) { MediaRepository.saveBitmap(ctx, b) }
            busy = false
            Toast.makeText(
                ctx,
                if (id != null) "Disimpan sebagai salinan baru di Pictures/Galeri" else "Gagal menyimpan",
                Toast.LENGTH_SHORT,
            ).show()
            if (id != null) onSavedCopy(id)
        }
    }

    // ---------- koordinat layar <-> foto ----------

    fun toImage(pos: Offset, b: Bitmap): Offset {
        val s = min(boxSize.width.toFloat() / b.width, boxSize.height.toFloat() / b.height)
        val ox = (boxSize.width - b.width * s) / 2f
        val oy = (boxSize.height - b.height * s) / 2f
        return Offset(
            ((pos.x - ox) / s).coerceIn(0f, b.width.toFloat()),
            ((pos.y - oy) / s).coerceIn(0f, b.height.toFloat()),
        )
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
            TextButton(onClick = { undoLast() }, enabled = undo.isNotEmpty()) { Text("Urungkan") }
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
                    detectTapGestures { pos ->
                        val b = bmp
                        if (b != null && mode == EditMode.Teks) textAt = toImage(pos, b)
                    }
                }
                .pointerInput(Unit) {
                    var start = Offset.Zero
                    detectDragGestures(
                        onDragStart = { pos ->
                            bmp?.let { b ->
                                val p = toImage(pos, b)
                                when (mode) {
                                    EditMode.Pena -> {
                                        pen.clear()
                                        pen.add(p)
                                    }
                                    EditMode.Potong, EditMode.Blur -> {
                                        start = p
                                        selection = Rect(p, p)
                                    }
                                    else -> {}
                                }
                            }
                        },
                        onDrag = { change, _ ->
                            bmp?.let { b ->
                                val p = toImage(change.position, b)
                                when (mode) {
                                    EditMode.Pena -> {
                                        change.consume()
                                        pen.add(p)
                                    }
                                    EditMode.Potong, EditMode.Blur -> {
                                        change.consume()
                                        selection = Rect(
                                            min(start.x, p.x), min(start.y, p.y),
                                            max(start.x, p.x), max(start.y, p.y),
                                        )
                                    }
                                    else -> {}
                                }
                            }
                        },
                        onDragEnd = { if (mode == EditMode.Pena) commitStroke() },
                        onDragCancel = { pen.clear() },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val v = version
                val b = bmp
                if (b != null && v >= 0) {
                    val s = min(size.width / b.width, size.height / b.height)
                    val dw = (b.width * s).roundToInt()
                    val dh = (b.height * s).roundToInt()
                    val ox = ((size.width - dw) / 2f).roundToInt()
                    val oy = ((size.height - dh) / 2f).roundToInt()
                    drawImage(
                        b.asImageBitmap(),
                        dstOffset = IntOffset(ox, oy),
                        dstSize = IntSize(dw, dh),
                    )
                    if (pen.size > 1) {
                        val path = Path()
                        pen.forEachIndexed { i, p ->
                            val x = ox + p.x * s
                            val y = oy + p.y * s
                            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        }
                        drawPath(
                            path,
                            penColor,
                            style = Stroke(
                                width = strokeFrac * max(b.width, b.height) * s,
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round,
                            ),
                        )
                    }
                    selection?.let { r ->
                        drawRect(
                            Color.White,
                            topLeft = Offset(ox + r.left * s, oy + r.top * s),
                            size = Size(r.width * s, r.height * s),
                            style = Stroke(width = 3f),
                        )
                    }
                }
            }
            if (bmp == null && !failed) CircularProgressIndicator()
            if (failed) Text("Foto tidak bisa dibuka untuk diedit", color = Color.White)
        }

        // Pilihan mode
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            EditMode.entries.forEach { m ->
                TextButton(onClick = {
                    mode = m
                    selection = null
                    pen.clear()
                }) {
                    Text(
                        m.label,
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
                EditMode.Pena, EditMode.Teks -> {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        Palette.forEach { c ->
                            Box(
                                Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(c)
                                    .border(
                                        if (penColor == c) 3.dp else 1.dp,
                                        if (penColor == c) MaterialTheme.colorScheme.primary else Color.Gray,
                                        CircleShape,
                                    )
                                    .clickable { penColor = c },
                            )
                        }
                    }
                    Slider(
                        value = strokeFrac,
                        onValueChange = { strokeFrac = it },
                        valueRange = 0.004f..0.04f,
                    )
                    Text(
                        if (mode == EditMode.Teks) "Atur ukuran teks, lalu ketuk foto untuk menaruhnya" else "Atur tebal garis, lalu gambar di foto",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                EditMode.Potong, EditMode.Blur -> {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "Seret di foto untuk memilih area",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                        )
                        Button(
                            enabled = selection != null,
                            onClick = { if (mode == EditMode.Potong) applyCrop() else applyBlur() },
                        ) { Text("Terapkan") }
                    }
                }
            }
        }
    }

    // ---------- dialog ----------

    val ta = textAt
    if (ta != null) {
        var text by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { textAt = null },
            title = { Text("Tambah teks") },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = { Text("Tulis teks") },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (text.isNotBlank()) applyText(text, ta)
                    textAt = null
                }) { Text("Tambah") }
            },
            dismissButton = { TextButton(onClick = { textAt = null }) { Text("Batal") } },
        )
    }

    if (showSave) {
        AlertDialog(
            onDismissRequest = { showSave = false },
            title = { Text("Simpan hasil edit") },
            text = {
                Text(
                    "Salinan baru: foto asli tidak berubah.\n" +
                        "Timpa asli: foto asli diganti dan tidak bisa dikembalikan.\n\n" +
                        "Hasil edit dibatasi maksimal 2048 piksel pada sisi terpanjang.",
                )
            },
            confirmButton = {
                Row {
                    TextButton(onClick = { showSave = false }) { Text("Batal") }
                    TextButton(onClick = {
                        showSave = false
                        bmp?.let { onOverwrite(it) }
                    }) { Text("Timpa asli") }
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
