package com.galeri.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.provider.MediaStore
import androidx.annotation.OptIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.media3.common.C
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem as Media
import androidx.media3.common.MimeTypes
import androidx.media3.common.OverlaySettings
import androidx.media3.common.VideoCompositorSettings
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.SpeedProvider
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.effect.SpeedChangeEffect
import androidx.media3.effect.StaticOverlaySettings
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private const val FPS = 30
private const val MIN_CLIP_MS = 100L

/** Satu kotak di kolase. [durationMs] nol untuk foto. */
data class CollageBox(val uri: Uri, val isVideo: Boolean, val durationMs: Long)

data class CollagePlan(
    val boxes: List<CollageBox>,
    val width: Int,
    val height: Int,
    /** Kotak disusun dari atas ke bawah; kalau tidak, dari kiri ke kanan. */
    val stacked: Boolean,
    val fill: Boolean,
    /** Urutan kotak yang suaranya dipakai, atau -1 untuk tanpa suara. */
    val sound: Int,
    val repeat: Boolean,
    val labels: List<EditOp.Label>,
)

/** Semua fungsi dipanggil dari main thread, sesuai syarat Transformer. */
@OptIn(UnstableApi::class)
object VideoExport {

    /** Memotong durasi, mengubah kecepatan, dan membuang suara. */
    suspend fun trim(
        ctx: Context, uri: Uri, startMs: Long, endMs: Long, speed: Float, hasAudio: Boolean, mute: Boolean,
        onProgress: (Int) -> Unit,
    ): Long? {
        val media = clip(uri, startMs, endMs)
        val audio = ArrayList<AudioProcessor>()
        val video = ArrayList<Effect>()
        if (speed != 1f) {
            if (hasAudio && !mute) {
                val pair = Effects.createExperimentalSpeedChangingEffect(object : SpeedProvider {
                    override fun getSpeed(timeUs: Long) = speed
                    override fun getNextSpeedChangeTimeUs(timeUs: Long) = C.TIME_UNSET
                })
                audio += pair.first
                video += pair.second
            } else {
                video += SpeedChangeEffect(speed)
            }
        }
        val edited = EditedMediaItem.Builder(media).setRemoveAudio(mute).setEffects(Effects(audio, video)).build()
        val composition = Composition.Builder(EditedMediaItemSequence.Builder(edited).build()).build()
        return run(ctx, composition, Transformer.Builder(ctx).build(), "Video", onProgress)
    }

    suspend fun collage(ctx: Context, plan: CollagePlan, onProgress: (Int) -> Unit): Long? {
        val cellW = if (plan.stacked) plan.width else plan.width / 2
        val cellH = if (plan.stacked) plan.height / 2 else plan.height
        // Urutan pertama menentukan panjang hasil, jadi video terpanjang didahulukan
        val longest = plan.boxes.indices.filter { plan.boxes[it].isVideo }.maxBy { plan.boxes[it].durationMs }
        val order = listOf(longest) + plan.boxes.indices.filter { it != longest }
        val total = plan.boxes[longest].durationMs

        // Teks digambar sekali untuk seluruh bingkai, lalu tiap kotak membawa bagiannya sendiri
        val sheet = if (plan.labels.isEmpty()) null else Bitmap.createBitmap(plan.width, plan.height, Bitmap.Config.ARGB_8888)
        if (sheet != null) {
            val canvas = Canvas(sheet)
            plan.labels.forEach { drawLabel(canvas, it, plan.width.toFloat(), plan.height.toFloat()) }
        }

        fun edited(index: Int, media: Media): EditedMediaItem {
            val box = plan.boxes[index]
            val layout = if (plan.fill) Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP else Presentation.LAYOUT_SCALE_TO_FIT
            val effects = ArrayList<Effect>()
            effects += Presentation.createForWidthAndHeight(cellW, cellH, layout)
            if (sheet != null) {
                val x = if (plan.stacked || index == 0) 0 else cellW
                val y = if (plan.stacked && index == 1) cellH else 0
                val part = Bitmap.createBitmap(sheet, x, y, cellW, cellH)
                effects += OverlayEffect(listOf(BitmapOverlay.createStaticBitmapOverlay(part)))
            }
            return EditedMediaItem.Builder(media)
                .setRemoveAudio(!box.isVideo || plan.sound != index)
                .setEffects(Effects(emptyList(), effects))
                .apply { if (!box.isVideo) setFrameRate(FPS) }
                .build()
        }

        fun sequence(index: Int): EditedMediaItemSequence {
            val box = plan.boxes[index]
            val items = ArrayList<EditedMediaItem>()
            if (!box.isVideo) {
                items += edited(index, Media.Builder().setUri(box.uri).setImageDurationMs(total).build())
            } else {
                items += edited(index, Media.fromUri(box.uri))
                // Tanpa pengulangan, penggabung menahan frame terakhir sampai video terpanjang selesai
                var left = if (plan.repeat && box.durationMs > 0) total - box.durationMs else 0
                while (left >= MIN_CLIP_MS) {
                    items += edited(index, if (left >= box.durationMs) Media.fromUri(box.uri) else clip(box.uri, 0, left))
                    left -= box.durationMs
                }
            }
            return EditedMediaItemSequence.Builder(items).build()
        }

        val settings = object : VideoCompositorSettings {
            override fun getOutputSize(inputSizes: List<Size>) = Size(plan.width, plan.height)
            override fun getOverlaySettings(inputId: Int, presentationTimeUs: Long): OverlaySettings {
                val first = order[inputId] == 0
                // Sumbu y mengarah ke atas
                val x = if (plan.stacked) 0f else if (first) -0.5f else 0.5f
                val y = if (!plan.stacked) 0f else if (first) 0.5f else -0.5f
                return StaticOverlaySettings.Builder().setBackgroundFrameAnchor(x, y).build()
            }
        }
        val builder = Composition.Builder(order.map { sequence(it) })
            .setVideoCompositorSettings(settings)
            .setHdrMode(Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL)
        val transformer = Transformer.Builder(ctx)
            .setVideoMimeType(MimeTypes.VIDEO_H264)
            .setAudioMimeType(MimeTypes.AUDIO_AAC)
            .build()
        return run(ctx, builder.build(), transformer, "Kolase", onProgress)
    }

    private fun clip(uri: Uri, startMs: Long, endMs: Long): Media = Media.Builder()
        .setUri(uri)
        .setClippingConfiguration(
            Media.ClippingConfiguration.Builder().setStartPositionMs(startMs).setEndPositionMs(endMs).build(),
        )
        .build()

    /** Hasilnya id video baru di Pictures/Galeri. Melempar ExportException kalau HP tidak sanggup. */
    private suspend fun run(
        ctx: Context, composition: Composition, transformer: Transformer, prefix: String, onProgress: (Int) -> Unit,
    ): Long? = coroutineScope {
        val temp = File(ctx.cacheDir, "ekspor.mp4")
        temp.delete()
        try {
            val ticker = launch {
                val holder = ProgressHolder()
                while (true) {
                    if (transformer.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE) onProgress(holder.progress)
                    delay(250)
                }
            }
            try {
                suspendCancellableCoroutine { cont ->
                    transformer.addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, result: ExportResult) {
                            if (cont.isActive) cont.resume(Unit)
                        }

                        override fun onError(composition: Composition, result: ExportResult, e: ExportException) {
                            if (cont.isActive) cont.resumeWithException(e)
                        }
                    })
                    cont.invokeOnCancellation { transformer.cancel() }
                    transformer.start(composition, temp.path)
                }
            } finally {
                ticker.cancel()
            }
            withContext(Dispatchers.IO) {
                val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                val to = Target("Galeri", "Pictures/Galeri/", MediaStore.VOLUME_EXTERNAL_PRIMARY)
                AlbumRepository.write(
                    ctx, to, "${prefix}_$stamp.mp4", "video/mp4", true, System.currentTimeMillis(), { false },
                ) { temp.inputStream() }
            }
        } finally {
            temp.delete()
        }
    }
}

@Composable
fun ExportDialog(percent: Int, onStop: () -> Unit) {
    val view = LocalView.current
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    AlertDialog(
        onDismissRequest = {},
        title = { Text("Menyimpan video") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                LinearProgressIndicator(progress = { percent / 100f }, modifier = Modifier.fillMaxWidth())
                Text("$percent%. Jangan tutup aplikasi sampai selesai.", style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = onStop) { Text("Hentikan") } },
    )
}
