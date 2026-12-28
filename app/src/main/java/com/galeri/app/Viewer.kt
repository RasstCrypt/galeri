package com.galeri.app

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.request.ImageRequest

@Composable
fun Viewer(
    items: List<MediaItem>,
    startIndex: Int,
    loader: ImageLoader,
    favs: Set<Long>,
    inPrivate: Boolean,
    onClose: () -> Unit,
    onEdit: (MediaItem) -> Unit,
    onPlay: (MediaItem) -> Unit,
    onWallpaper: (MediaItem) -> Unit,
    // Null untuk file dari aplikasi lain, yang tidak bisa diatur dari sini
    onToggleFav: ((MediaItem) -> Unit)? = null,
    onToggleHidden: ((MediaItem) -> Unit)? = null,
    onDelete: ((MediaItem) -> Unit)? = null,
    onAlbum: ((MediaItem) -> Unit)? = null,
    onRename: ((MediaItem) -> Unit)? = null,
) {
    val ctx = LocalContext.current
    val pager = rememberPagerState(initialPage = startIndex) { items.size }
    var zoomed by remember { mutableStateOf(false) }
    var showUi by remember { mutableStateOf(true) }
    var showInfo by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }

    LaunchedEffect(pager.currentPage) { zoomed = false }

    val current = items.getOrNull(pager.currentPage)

    if (showInfo && current != null) InfoDialog(current) { showInfo = false }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .blockTouches(),
    ) {
        HorizontalPager(
            state = pager,
            userScrollEnabled = !zoomed,
            key = { items[it].id },
            modifier = Modifier.fillMaxSize(),
        ) { page ->
            val item = items[page]
            if (item.isVideo) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .clickable { showUi = !showUi },
                    contentAlignment = Alignment.Center,
                ) {
                    AsyncImage(
                        model = imageOf(item),
                        contentDescription = null,
                        imageLoader = loader,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                    IconButton(
                        onClick = { onPlay(item) },
                        modifier = Modifier
                            .size(72.dp)
                            .background(Color(0x99000000), CircleShape),
                    ) {
                        Icon(
                            Icons.Filled.PlayArrow,
                            contentDescription = "Putar",
                            tint = Color.White,
                            modifier = Modifier.size(44.dp),
                        )
                    }
                }
            } else {
                ZoomableImage(
                    model = imageOf(item),
                    loader = loader,
                    onZoomChange = { zoomed = it },
                    onTap = { showUi = !showUi },
                )
            }
        }

        if (showUi && current != null) {
            Row(
                Modifier
                    .align(Alignment.TopStart)
                    .fillMaxWidth()
                    .background(Color(0x88000000))
                    .statusBarsPadding()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onClose) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Kembali",
                        tint = Color.White,
                    )
                }
                Text(
                    current.name,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (onAlbum != null) {
                    IconButton(onClick = { showInfo = true }) {
                        Icon(Icons.Filled.Info, contentDescription = "Info", tint = Color.White)
                    }
                }
                val actions = buildList<Pair<String, () -> Unit>> {
                    if (onAlbum != null) add("Pindah atau salin ke album" to { onAlbum(current) })
                    if (onRename != null) add("Ganti nama" to { onRename(current) })
                    if (!current.isVideo) add("Jadikan wallpaper" to { onWallpaper(current) })
                }
                if (actions.isNotEmpty()) {
                    Box {
                        IconButton(onClick = { showMenu = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "Lainnya", tint = Color.White)
                        }
                        DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                            actions.forEach { (label, action) ->
                                DropdownMenuItem(
                                    text = { Text(label) },
                                    onClick = {
                                        showMenu = false
                                        action()
                                    },
                                )
                            }
                        }
                    }
                }
            }

            Row(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Color(0x88000000))
                    .navigationBarsPadding()
                    .padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                val fav = current.id in favs
                if (onToggleFav != null) {
                    ActionButton(
                        Icons.Filled.Favorite,
                        if (fav) "Favorit" else "Suka",
                        if (fav) Color(0xFFFF4D6D) else Color.White,
                    ) { onToggleFav(current) }
                }
                ActionButton(Icons.Filled.Share, "Bagikan") { share(ctx, current) }
                if (!current.isVideo) {
                    ActionButton(Icons.Filled.Edit, "Edit") { onEdit(current) }
                }
                if (onToggleHidden != null) {
                    ActionButton(
                        Icons.Filled.Lock,
                        if (inPrivate) "Tampilkan" else "Sembunyikan",
                    ) { onToggleHidden(current) }
                }
                if (onDelete != null) ActionButton(Icons.Filled.Delete, "Hapus") { onDelete(current) }
            }
        }
    }
}

@Composable
fun ActionButton(
    icon: ImageVector,
    label: String,
    tint: Color = Color.White,
    onClick: () -> Unit,
) {
    Column(
        Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(24.dp))
        Text(label, color = Color.White, fontSize = 11.sp)
    }
}

@Composable
private fun ZoomableImage(
    model: Any,
    loader: ImageLoader,
    onZoomChange: (Boolean) -> Unit,
    onTap: () -> Unit,
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var size by remember { mutableStateOf(IntSize.Zero) }

    fun clamp(o: Offset, s: Float): Offset {
        val mx = size.width * (s - 1f) / 2f
        val my = size.height * (s - 1f) / 2f
        return Offset(o.x.coerceIn(-mx, mx), o.y.coerceIn(-my, my))
    }

    Box(
        Modifier
            .fillMaxSize()
            .onSizeChanged { size = it }
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = {
                        if (scale > 1f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            scale = 2.5f
                        }
                        onZoomChange(scale > 1f)
                    },
                    onTap = { onTap() },
                )
            }
            .pointerInput(Unit) {
                // Gerakan sendiri: satu jari hanya digeser kalau sudah diperbesar,
                // supaya geser satu jari pada skala 1x tetap pindah ke foto berikutnya.
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val zoom = event.calculateZoom()
                        val pan = event.calculatePan()
                        if (event.changes.size > 1 || scale > 1f) {
                            val newScale = (scale * zoom).coerceIn(1f, 5f)
                            scale = newScale
                            offset = if (newScale <= 1f) Offset.Zero else clamp(offset + pan, newScale)
                            onZoomChange(newScale > 1f)
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
    ) {
        AsyncImage(
            model = model,
            contentDescription = null,
            imageLoader = loader,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                },
        )
    }
}

/** Cadangan kalau pemutar bawaan tidak mendukung formatnya. */
fun openVideoExternally(ctx: Context, item: MediaItem) {
    val intent = Intent(Intent.ACTION_VIEW)
        .setDataAndType(item.uri, "video/*")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    try {
        ctx.startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(ctx, "Tidak ada aplikasi pemutar video", Toast.LENGTH_SHORT).show()
    }
}

fun shareMany(ctx: Context, items: List<MediaItem>) {
    if (items.size == 1) return share(ctx, items[0])
    val type = when {
        items.all { it.isVideo } -> "video/*"
        items.none { it.isVideo } -> "image/*"
        else -> "*/*"
    }
    val send = Intent(Intent.ACTION_SEND_MULTIPLE)
        .setType(type)
        .putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(items.map { it.uri }))
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    ctx.startActivity(Intent.createChooser(send, null))
}

private fun share(ctx: Context, item: MediaItem) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = if (item.isVideo) "video/*" else "image/*"
        putExtra(Intent.EXTRA_STREAM, item.uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    // File dari aplikasi lain kadang tidak boleh diteruskan
    runCatching { ctx.startActivity(Intent.createChooser(send, null)) }
        .onFailure { Toast.makeText(ctx, "File ini tidak bisa dibagikan", Toast.LENGTH_SHORT).show() }
}

/** Permintaan gambar yang ikut berubah saat isi file berubah, supaya hasil edit langsung terlihat. */
@Composable
fun imageOf(item: MediaItem): ImageRequest {
    val ctx = LocalContext.current
    return remember(item.uri, item.generation) {
        ImageRequest.Builder(ctx)
            .data(item.uri)
            .setParameter("versi", item.generation)
            .build()
    }
}
