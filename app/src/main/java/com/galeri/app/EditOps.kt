package com.galeri.app

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.net.Uri
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Satu langkah edit. Semua posisi dan ukuran berupa pecahan (0..1) dari foto pada saat langkah itu
 * dibuat, jadi langkah yang sama bisa dijalankan di pratinjau kecil maupun di foto asli.
 */
sealed interface EditOp {
    data class Stroke(val points: List<Offset>, val width: Float, val color: Int) : EditOp
    data class Blur(val rect: Rect) : EditOp
    /** [ratio] (lebar/tinggi) diisi kalau dikunci, supaya ukuran akhirnya tepat sampai ke piksel. */
    data class Crop(val rect: Rect, val ratio: Float? = null) : EditOp

    /** Putar searah jarum jam, [turns] x 90 derajat. */
    data class Rotate(val turns: Int) : EditOp
    data class Flip(val horizontal: Boolean) : EditOp
    data class Label(
        val text: String,
        val center: Offset,
        val size: Float,
        val color: Int,
        val font: TextFont = TextFont.Tebal,
        /** Kotak di belakang teks, hitam atau putih supaya selalu terbaca. */
        val boxed: Boolean = false,
    ) : EditOp

    data class Shape(val kind: ShapeKind, val from: Offset, val to: Offset, val width: Float, val color: Int) : EditOp

    /** Memutar sedikit untuk meluruskan foto, lalu membuang tepi yang kosong. */
    data class Straighten(val degrees: Float) : EditOp
    data class Adjust(
        val brightness: Float = 0f,
        val contrast: Float = 0f,
        val saturation: Float = 0f,
        val warmth: Float = 0f,
    ) : EditOp {
        val isNeutral get() = brightness == 0f && contrast == 0f && saturation == 0f && warmth == 0f
    }

    /** Mengubah bentuk foto, sehingga posisi langkah sebelumnya tidak berlaku lagi di foto yang sekarang. */
    val changesShape get() = this is Crop || this is Rotate || this is Flip || this is Straighten
}

/** Matriks warna 4x5 untuk pratinjau (Compose) dan hasil akhir (Android). */
fun EditOp.Adjust.matrix(): FloatArray {
    val m = ColorMatrix().apply { setSaturation(1f + saturation) }
    val c = if (contrast >= 0) 1f + contrast * 0.8f else 1f + contrast * 0.6f
    val t = 127.5f * (1f - c) + brightness * 90f
    m.postConcat(
        ColorMatrix(
            floatArrayOf(
                c * (1f + 0.22f * warmth), 0f, 0f, 0f, t,
                0f, c, 0f, 0f, t,
                0f, 0f, c * (1f - 0.22f * warmth), 0f, t,
                0f, 0f, 0f, 1f, 0f,
            ),
        ),
    )
    return m.array
}

enum class TextFont(val label: String, private val family: String, private val style: Int) {
    Tebal("Tebal", "sans-serif", Typeface.BOLD),
    Biasa("Biasa", "sans-serif", Typeface.NORMAL),
    Ramping("Ramping", "sans-serif-condensed", Typeface.BOLD),
    Buku("Buku", "serif", Typeface.NORMAL),
    Mesin("Mesin ketik", "monospace", Typeface.NORMAL),
    Tangan("Tulisan tangan", "cursive", Typeface.NORMAL);

    val typeface: Typeface by lazy { Typeface.create(family, style) }
}

enum class ShapeKind { Panah, Kotak, Lingkaran }

private fun labelPaint(label: EditOp.Label, size: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    color = label.color
    textSize = size
    textAlign = Paint.Align.CENTER
    typeface = label.font.typeface
    if (!label.boxed) setShadowLayer(size / 12f, 0f, 0f, 0xAA000000.toInt())
}

private fun isLight(argb: Int): Boolean =
    0.299 * (argb shr 16 and 255) + 0.587 * (argb shr 8 and 255) + 0.114 * (argb and 255) > 140

fun drawShape(canvas: Canvas, op: EditOp.Shape, w: Float, h: Float) {
    val line = op.width * max(w, h)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = op.color
        style = Paint.Style.STROKE
        strokeWidth = line
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    val x1 = op.from.x * w
    val y1 = op.from.y * h
    val x2 = op.to.x * w
    val y2 = op.to.y * h
    when (op.kind) {
        ShapeKind.Kotak -> canvas.drawRect(min(x1, x2), min(y1, y2), max(x1, x2), max(y1, y2), paint)
        ShapeKind.Lingkaran -> canvas.drawOval(min(x1, x2), min(y1, y2), max(x1, x2), max(y1, y2), paint)
        ShapeKind.Panah -> {
            val angle = atan2(y2 - y1, x2 - x1)
            val head = min(line * 5f, hypot(x2 - x1, y2 - y1) * 0.6f)
            val path = Path().apply {
                moveTo(x1, y1)
                lineTo(x2, y2)
                for (side in listOf(-1, 1)) {
                    moveTo(x2, y2)
                    lineTo(x2 - head * cos(angle + side * 0.55f), y2 - head * sin(angle + side * 0.55f))
                }
            }
            canvas.drawPath(path, paint)
        }
    }
}

/** Seberapa besar foto harus diperbesar supaya tidak ada tepi kosong setelah diputar [degrees]. */
fun straightenZoom(degrees: Float, w: Float, h: Float): Float {
    val a = abs(degrees) * PI.toFloat() / 180f
    return cos(a) + sin(a) * max(w / h, h / w)
}

private const val LINE = 1.15f

fun drawLabel(canvas: Canvas, label: EditOp.Label, w: Float, h: Float) {
    val size = label.size * max(w, h)
    val paint = labelPaint(label, size)
    val lines = label.text.lines()
    if (label.boxed) {
        val r = labelBounds(label, w, h)
        val back = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (isLight(label.color)) 0xFF000000.toInt() else 0xFFFFFFFF.toInt() }
        canvas.drawRoundRect(r.left, r.top, r.right, r.bottom, size * 0.2f, size * 0.2f, back)
    }
    val top = label.center.y * h - lines.size * size * LINE / 2f
    lines.forEachIndexed { i, line ->
        canvas.drawText(line, label.center.x * w, top + size * (0.93f + i * LINE), paint)
    }
}

/** Kotak pembatas teks dalam piksel foto berukuran [w] x [h]. */
fun labelBounds(label: EditOp.Label, w: Float, h: Float): Rect {
    val size = label.size * max(w, h)
    val paint = labelPaint(label, size)
    val lines = label.text.lines()
    val half = lines.maxOf { paint.measureText(it) } / 2f + size * 0.2f
    val tall = lines.size * size * LINE / 2f + size * 0.05f
    val x = label.center.x * w
    val y = label.center.y * h
    return Rect(x - half, y - tall, x + half, y + tall)
}

private class PixelBox(val x: Int, val y: Int, val w: Int, val h: Int)

private fun Rect.pixels(b: Bitmap): PixelBox {
    val x = (left * b.width).roundToInt().coerceIn(0, b.width - 1)
    val y = (top * b.height).roundToInt().coerceIn(0, b.height - 1)
    return PixelBox(
        x,
        y,
        (width * b.width).roundToInt().coerceIn(1, b.width - x),
        (height * b.height).roundToInt().coerceIn(1, b.height - y),
    )
}

private fun PixelBox.withRatio(ratio: Float?, b: Bitmap): PixelBox {
    if (ratio == null) return this
    var nw = w
    var nh = (w / ratio).roundToInt().coerceAtLeast(1)
    if (nh > b.height) {
        nh = b.height
        nw = (nh * ratio).roundToInt().coerceIn(1, b.width)
    }
    return PixelBox(min(x, b.width - nw), min(y, b.height - nh), nw, nh)
}

private fun transformed(b: Bitmap, m: Matrix): Bitmap {
    val out = Bitmap.createBitmap(b, 0, 0, b.width, b.height, m, true)
    return if (out.isMutable) out else out.copy(Bitmap.Config.ARGB_8888, true)
}

/** Kehalusan blur ditentukan dari porsi area terhadap foto, supaya hasil akhir sama dengan pratinjau. */
private fun blurRegion(b: Bitmap, rect: Rect) {
    val r = rect.pixels(b)
    val part = max(r.w, r.h).toFloat() / max(b.width, b.height)
    val samples = (part * 340f).coerceIn(2f, 32f)
    val k = samples / max(r.w, r.h)
    val tw = (r.w * k).roundToInt().coerceAtLeast(1)
    val th = (r.h * k).roundToInt().coerceAtLeast(1)
    var small = Bitmap.createBitmap(b, r.x, r.y, r.w, r.h)
    // Diperkecil setengah demi setengah, jadi setiap piksel ikut dirata-rata
    while (small.width > tw * 2 || small.height > th * 2) {
        small = Bitmap.createScaledBitmap(
            small,
            max(tw, (small.width + 1) / 2),
            max(th, (small.height + 1) / 2),
            true,
        )
    }
    small = Bitmap.createScaledBitmap(small, tw, th, true)
    Canvas(b).drawBitmap(
        small,
        null,
        android.graphics.Rect(r.x, r.y, r.x + r.w, r.y + r.h),
        Paint(Paint.FILTER_BITMAP_FLAG),
    )
}

/** Menjalankan [ops] pada [source] yang bisa diubah. Bitmap lama langsung dilepas dari memori. */
fun renderOps(source: Bitmap, ops: List<EditOp>): Bitmap {
    var b = source
    fun replace(next: Bitmap) {
        if (next !== b) b.recycle()
        b = next
    }
    for (op in ops) {
        when (op) {
            is EditOp.Stroke -> {
                val path = Path()
                op.points.forEachIndexed { i, p ->
                    if (i == 0) path.moveTo(p.x * b.width, p.y * b.height) else path.lineTo(p.x * b.width, p.y * b.height)
                }
                if (op.points.size == 1) path.rLineTo(0.1f, 0f)
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = op.color
                    style = Paint.Style.STROKE
                    strokeWidth = op.width * max(b.width, b.height)
                    strokeCap = Paint.Cap.ROUND
                    strokeJoin = Paint.Join.ROUND
                }
                Canvas(b).drawPath(path, paint)
            }
            is EditOp.Blur -> blurRegion(b, op.rect)
            is EditOp.Crop -> {
                val r = op.rect.pixels(b).withRatio(op.ratio, b)
                val out = Bitmap.createBitmap(r.w, r.h, Bitmap.Config.ARGB_8888)
                Canvas(out).drawBitmap(b, -r.x.toFloat(), -r.y.toFloat(), null)
                replace(out)
            }
            is EditOp.Rotate -> replace(transformed(b, Matrix().apply { postRotate(90f * op.turns) }))
            is EditOp.Flip -> replace(
                transformed(b, Matrix().apply { if (op.horizontal) postScale(-1f, 1f) else postScale(1f, -1f) }),
            )
            is EditOp.Shape -> drawShape(Canvas(b), op, b.width.toFloat(), b.height.toFloat())
            is EditOp.Straighten -> {
                val zoom = straightenZoom(op.degrees, b.width.toFloat(), b.height.toFloat())
                val w = (b.width / zoom).roundToInt().coerceAtLeast(1)
                val h = (b.height / zoom).roundToInt().coerceAtLeast(1)
                val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                Canvas(out).apply {
                    translate(w / 2f, h / 2f)
                    rotate(op.degrees)
                    drawBitmap(b, -b.width / 2f, -b.height / 2f, Paint(Paint.FILTER_BITMAP_FLAG))
                }
                replace(out)
            }
            is EditOp.Label -> drawLabel(Canvas(b), op, b.width.toFloat(), b.height.toFloat())
            is EditOp.Adjust -> {
                val out = Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888)
                Canvas(out).drawBitmap(b, 0f, 0f, Paint().apply { colorFilter = ColorMatrixColorFilter(op.matrix()) })
                replace(out)
            }
        }
    }
    return b
}

/** Membuka foto dalam bentuk yang bisa diubah, dengan orientasi sudah benar. */
fun decodeEditable(ctx: Context, uri: Uri, maxSide: Int, maxPixels: Long): Bitmap {
    val source = ImageDecoder.createSource(ctx.contentResolver, uri)
    val b = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        decoder.isMutableRequired = true
        val w = info.size.width
        val h = info.size.height
        val s = min(
            maxSide.toFloat() / max(w, h),
            sqrt(maxPixels.toDouble() / (w.toLong() * h)).toFloat(),
        )
        if (s < 1f) {
            decoder.setTargetSize((w * s).roundToInt().coerceAtLeast(1), (h * s).roundToInt().coerceAtLeast(1))
        }
    }
    if (b.config == Bitmap.Config.ARGB_8888) return b
    return b.copy(Bitmap.Config.ARGB_8888, true).also { b.recycle() }
}

/**
 * Menerapkan semua langkah ke foto asli pada resolusi penuh. Kalau memori HP tidak cukup,
 * ukurannya diturunkan bertahap sampai berhasil.
 */
fun renderFull(ctx: Context, uri: Uri, ops: List<EditOp>): Bitmap? {
    val info = ActivityManager.MemoryInfo()
    ctx.getSystemService(ActivityManager::class.java).getMemoryInfo(info)
    // Paling banyak dua bitmap (4 byte per piksel) hidup bersamaan, ditambah ruang cadangan
    var pixels = (info.availMem / 12).coerceIn(4_000_000L, 200_000_000L)
    repeat(4) {
        try {
            return renderOps(decodeEditable(ctx, uri, Int.MAX_VALUE, pixels), ops)
        } catch (e: OutOfMemoryError) {
            pixels /= 2
        } catch (e: Exception) {
            return null
        }
    }
    return null
}
