package com.galeri.app

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.graphics.SurfaceTexture
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.view.Surface
import android.view.TextureView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.delay
import java.util.Locale

private const val SKIP_MS = 10_000
private const val HIDE_AFTER_MS = 3_000L

/** Pembungkus MediaPlayer bawaan Android. Semua fungsi dipanggil dari main thread. */
class VideoController(
    private val ctx: Context,
    private val uri: Uri,
    startAt: Int,
    private val loop: Boolean = false,
    startMuted: Boolean = false,
) : TextureView.SurfaceTextureListener {

    var playing by mutableStateOf(false)
        private set
    var ready by mutableStateOf(false)
        private set
    var ended by mutableStateOf(false)
        private set
    var failed by mutableStateOf(false)
        private set
    var muted by mutableStateOf(startMuted)
        private set
    var position by mutableIntStateOf(startAt)
        private set
    var duration by mutableIntStateOf(0)
        private set
    var ratio by mutableFloatStateOf(0f)
        private set

    private var player: MediaPlayer? = null
    private var surface: Surface? = null
    private var wantPlay = true

    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
        .build()
    private val audio = ctx.getSystemService(AudioManager::class.java)
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(attributes)
        .setOnAudioFocusChangeListener { change ->
            if (change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) pause()
        }
        .build()

    private fun open(texture: SurfaceTexture) {
        val s = Surface(texture)
        surface = s
        val p = MediaPlayer()
        player = p
        try {
            p.setAudioAttributes(attributes)
            p.setDataSource(ctx, uri)
            p.setSurface(s)
            p.setOnVideoSizeChangedListener { _, w, h -> if (w > 0 && h > 0) ratio = w.toFloat() / h }
            p.setOnPreparedListener {
                duration = it.duration.coerceAtLeast(0)
                ready = true
                applyVolume()
                it.isLooping = loop
                it.seekTo(position.toLong(), MediaPlayer.SEEK_CLOSEST)
                if (wantPlay) play()
            }
            p.setOnCompletionListener {
                playing = false
                wantPlay = false
                ended = true
                position = duration
                audio.abandonAudioFocusRequest(focus)
            }
            p.setOnErrorListener { _, _, _ ->
                fail()
                true
            }
            p.prepareAsync()
        } catch (e: Exception) {
            fail()
        }
    }

    private fun fail() {
        failed = true
        close()
    }

    private fun applyVolume() {
        val v = if (muted) 0f else 1f
        player?.setVolume(v, v)
    }

    fun play() {
        wantPlay = true
        val p = player ?: return
        if (!ready) return
        if (ended) {
            ended = false
            position = 0
            p.seekTo(0L, MediaPlayer.SEEK_CLOSEST)
        }
        if (!muted) audio.requestAudioFocus(focus)
        p.start()
        playing = true
    }

    fun pause() {
        wantPlay = false
        if (playing) {
            tick()
            player?.pause()
        }
        playing = false
        audio.abandonAudioFocusRequest(focus)
    }

    fun toggle() = if (playing) pause() else play()

    fun seekTo(ms: Int) {
        if (!ready) return
        val target = ms.coerceIn(0, duration)
        position = target
        ended = false
        player?.seekTo(target.toLong(), MediaPlayer.SEEK_CLOSEST)
    }

    /** Kecepatan pratinjau. Hanya diatur saat berjalan, karena MediaPlayer ikut memutar begitu kecepatannya diisi. */
    fun setSpeed(speed: Float) {
        if (!ready || !playing) return
        runCatching { player?.let { it.playbackParams = it.playbackParams.setSpeed(speed) } }
    }

    fun mute(on: Boolean) {
        if (on != muted) toggleMute()
    }

    fun toggleMute() {
        muted = !muted
        applyVolume()
        if (muted) audio.abandonAudioFocusRequest(focus) else if (playing) audio.requestAudioFocus(focus)
    }

    /** Memperbarui posisi untuk bilah durasi. */
    fun tick() {
        if (ready && playing) player?.let { position = it.currentPosition.coerceIn(0, duration) }
    }

    fun close() {
        tick()
        ready = false
        playing = false
        player?.release()
        player = null
        surface?.release()
        surface = null
        audio.abandonAudioFocusRequest(focus)
    }

    override fun onSurfaceTextureAvailable(texture: SurfaceTexture, w: Int, h: Int) {
        if (!failed) open(texture)
    }

    override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
        close()
        return true
    }

    override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, w: Int, h: Int) = Unit
    override fun onSurfaceTextureUpdated(texture: SurfaceTexture) = Unit
}

private fun Context.activity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

private fun clock(ms: Int): String {
    val s = ms / 1000
    return if (s >= 3600) {
        String.format(Locale.US, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60)
    } else {
        String.format(Locale.US, "%d:%02d", s / 60, s % 60)
    }
}

@Composable
fun VideoPlayer(item: MediaItem, onClose: () -> Unit, onOpenExternal: () -> Unit) {
    val ctx = LocalContext.current
    val view = LocalView.current
    val activity = remember(ctx) { ctx.activity() }

    var savedPosition by rememberSaveable(item.id) { mutableIntStateOf(0) }
    val video = remember(item.id) { VideoController(ctx, item.uri, savedPosition) }
    var showUi by remember { mutableStateOf(true) }
    var touches by remember { mutableIntStateOf(0) }
    var dragging by remember { mutableStateOf<Float?>(null) }
    var landscape by rememberSaveable { mutableStateOf(false) }

    BackHandler { onClose() }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { video.pause() }

    LaunchedEffect(video.playing) {
        while (video.playing) {
            video.tick()
            savedPosition = video.position
            delay(200)
        }
        savedPosition = video.position
    }
    // Kontrol hilang sendiri saat video berjalan
    LaunchedEffect(showUi, video.playing, touches, dragging == null) {
        if (showUi && video.playing && dragging == null) {
            delay(HIDE_AFTER_MS)
            showUi = false
        }
    }
    LaunchedEffect(video.playing) { if (!video.playing) showUi = true }

    // Bilah sistem ikut sembunyi bersama kontrol
    LaunchedEffect(showUi) {
        val window = activity?.window ?: return@LaunchedEffect
        val bars = WindowCompat.getInsetsController(window, view)
        bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (showUi) bars.show(WindowInsetsCompat.Type.systemBars()) else bars.hide(WindowInsetsCompat.Type.systemBars())
    }
    LaunchedEffect(landscape) {
        activity?.requestedOrientation = if (landscape) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }
    DisposableEffect(video.playing) {
        view.keepScreenOn = video.playing
        onDispose { view.keepScreenOn = false }
    }
    DisposableEffect(video) {
        onDispose {
            video.close()
            activity?.let {
                WindowCompat.getInsetsController(it.window, view).show(WindowInsetsCompat.Type.systemBars())
                it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(video) {
                detectTapGestures(
                    onTap = { showUi = !showUi },
                    onDoubleTap = { p ->
                        // Ketuk dua kali di kiri/kanan: mundur/maju 10 detik
                        val step = if (p.x < size.width / 2) -SKIP_MS else SKIP_MS
                        video.seekTo(video.position + step)
                        showUi = true
                        touches++
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        if (!video.failed) {
            AndroidView(
                factory = { TextureView(it).apply { surfaceTextureListener = video } },
                modifier = if (video.ratio > 0f) Modifier.aspectRatio(video.ratio) else Modifier.fillMaxSize(),
            )
        }

        if (video.failed) {
            Column(
                Modifier.padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text("Video ini tidak bisa diputar di sini", color = Color.White)
                Button(onClick = onOpenExternal) { Text("Buka di aplikasi lain") }
            }
        } else if (!video.ready) {
            CircularProgressIndicator()
        }

        if (showUi || video.failed) {
            Row(
                Modifier
                    .align(Alignment.TopStart)
                    .fillMaxWidth()
                    .background(Color(0x88000000))
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top))
                    .padding(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onClose) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Tutup video", tint = Color.White)
                }
                Text(
                    item.name,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        if (showUi && video.ready) {
            IconButton(
                onClick = {
                    video.toggle()
                    touches++
                },
                modifier = Modifier
                    .size(72.dp)
                    .background(Color(0x99000000), CircleShape),
            ) {
                val icon = Modifier.size(44.dp)
                when {
                    video.playing -> Icon(painterResource(R.drawable.ic_pause), "Jeda", icon, Color.White)
                    video.ended -> Icon(Icons.Filled.Refresh, "Putar ulang", icon, Color.White)
                    else -> Icon(Icons.Filled.PlayArrow, "Lanjutkan", icon, Color.White)
                }
            }

            Row(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Color(0x88000000))
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val total = video.duration.coerceAtLeast(1)
                val shown = dragging ?: video.position.toFloat()
                Text(clock(shown.toInt()), color = Color.White, fontSize = 13.sp)
                Slider(
                    value = shown.coerceIn(0f, total.toFloat()),
                    onValueChange = { dragging = it },
                    onValueChangeFinished = {
                        dragging?.let { video.seekTo(it.toInt()) }
                        dragging = null
                        touches++
                    },
                    valueRange = 0f..total.toFloat(),
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 10.dp),
                )
                Text(clock(video.duration), color = Color.White, fontSize = 13.sp)
                IconButton(onClick = {
                    video.toggleMute()
                    touches++
                }) {
                    Icon(
                        painterResource(if (video.muted) R.drawable.ic_volume_off else R.drawable.ic_volume_on),
                        contentDescription = if (video.muted) "Nyalakan suara" else "Bisukan",
                        tint = Color.White,
                    )
                }
                IconButton(onClick = {
                    landscape = !landscape
                    touches++
                }) {
                    Icon(painterResource(R.drawable.ic_fullscreen), contentDescription = "Putar layar", tint = Color.White)
                }
            }
        }
    }
}
