package com.galeri.app

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.ImageLoader
import coil.annotation.ExperimentalCoilApi
import coil.decode.VideoFrameDecoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private val vm: GalleryViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bars = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(bars, bars)
        setContent { GaleriTheme { GalleryApp(vm) } }
    }
}

private val Bg = Color(0xFF0B0B0C)

@Composable
fun GaleriTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Color(0xFF9DB7FF),
            onPrimary = Bg,
            background = Bg,
            onBackground = Color(0xFFECECEC),
            surface = Bg,
            onSurface = Color(0xFFECECEC),
            surfaceVariant = Color(0xFF1A1A1D),
            onSurfaceVariant = Color(0xFF9A9AA0),
        ),
        content = content,
    )
}

private enum class Tab(val label: String, val icon: ImageVector) {
    Foto("Foto", Icons.Filled.Home),
    Album("Album", Icons.AutoMirrored.Filled.List),
    Favorit("Favorit", Icons.Filled.Favorite),
    Pribadi("Pribadi", Icons.Filled.Lock),
}

private fun mediaPermissions(): Array<String> = when {
    Build.VERSION.SDK_INT >= 34 -> arrayOf(
        Manifest.permission.READ_MEDIA_IMAGES,
        Manifest.permission.READ_MEDIA_VIDEO,
        Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
    )
    Build.VERSION.SDK_INT >= 33 -> arrayOf(
        Manifest.permission.READ_MEDIA_IMAGES,
        Manifest.permission.READ_MEDIA_VIDEO,
    )
    else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
}

private fun hasMediaAccess(ctx: Context): Boolean =
    mediaPermissions().any {
        ContextCompat.checkSelfPermission(ctx, it) == PackageManager.PERMISSION_GRANTED
    }

@OptIn(ExperimentalCoilApi::class)
@Composable
fun GalleryApp(vm: GalleryViewModel) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    val items by vm.items.collectAsStateWithLifecycle()
    val favs by vm.favs.collectAsStateWithLifecycle()
    val hidden by vm.hidden.collectAsStateWithLifecycle()

    val loader = remember {
        ImageLoader.Builder(ctx)
            .components { add(VideoFrameDecoder.Factory()) }
            .build()
    }

    fun toast(msg: String) = Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()

    // ---------- izin ----------
    var hasAccess by remember { mutableStateOf(hasMediaAccess(ctx)) }
    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        hasAccess = hasMediaAccess(ctx)
        if (hasAccess) vm.refresh()
    }
    LaunchedEffect(Unit) { if (!hasAccess) permLauncher.launch(mediaPermissions()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        hasAccess = hasMediaAccess(ctx)
        vm.refresh()
    }

    // ---------- status layar ----------
    var tabIndex by rememberSaveable { mutableStateOf(0) }
    var albumId by rememberSaveable { mutableStateOf<Long?>(null) }
    var viewerIndex by rememberSaveable { mutableStateOf<Int?>(null) }
    var editingId by rememberSaveable { mutableStateOf<Long?>(null) }
    var playingId by rememberSaveable { mutableStateOf<Long?>(null) }

    val tab = Tab.entries[tabIndex]
    val aid = albumId
    val editing = items.firstOrNull { it.id == editingId }
    val playing = items.firstOrNull { it.id == playingId }

    val visible = remember(items, hidden) { items.filter { it.id !in hidden } }
    val hiddenItems = remember(items, hidden) { items.filter { it.id in hidden } }
    val albums = remember(visible) {
        visible.groupBy { it.bucketId }
            .map { (id, l) -> Album(id, l.first().bucket, l.size, l.first()) }
            .sortedByDescending { it.count }
    }
    val list: List<MediaItem> = when (tab) {
        Tab.Foto -> visible
        Tab.Album -> if (aid != null) visible.filter { it.bucketId == aid } else visible
        Tab.Favorit -> visible.filter { it.id in favs }
        Tab.Pribadi -> hiddenItems
    }

    val stateFoto = rememberLazyGridState()
    val stateAlbumList = rememberLazyGridState()
    val stateAlbum = rememberLazyGridState()
    val stateFav = rememberLazyGridState()
    val statePribadi = rememberLazyGridState()
    LaunchedEffect(aid) { stateAlbum.scrollToItem(0) }

    // ---------- hapus (konfirmasi dari sistem) ----------
    val deleteLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult(),
    ) { vm.refresh() }

    fun requestDelete(item: MediaItem) {
        val pi = MediaStore.createDeleteRequest(ctx.contentResolver, listOf(item.uri))
        deleteLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
    }

    // ---------- timpa foto asli setelah edit (izin tulis dari sistem) ----------
    var pendingOverwrite by remember { mutableStateOf<Pair<MediaItem, Bitmap>?>(null) }
    val writeLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult(),
    ) { res ->
        val p = pendingOverwrite
        pendingOverwrite = null
        if (res.resultCode == Activity.RESULT_OK && p != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    MediaRepository.overwrite(ctx, p.first.uri, p.second)
                }
                if (ok) {
                    loader.memoryCache?.clear()
                    loader.diskCache?.clear()
                }
                toast(if (ok) "Foto asli sudah diganti" else "Gagal menimpa foto")
                vm.refresh()
            }
        } else {
            toast("Dibatalkan, foto asli tidak berubah")
        }
    }

    // ---------- tombol kembali ----------
    BackHandler(enabled = viewerIndex != null || (tab == Tab.Album && aid != null)) {
        if (viewerIndex != null) viewerIndex = null else albumId = null
    }

    // ---------- tampilan ----------
    Box(Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                NavigationBar(containerColor = MaterialTheme.colorScheme.background) {
                    Tab.entries.forEachIndexed { i, t ->
                        NavigationBarItem(
                            selected = tabIndex == i,
                            onClick = {
                                tabIndex = i
                                albumId = null
                            },
                            icon = { Icon(t.icon, contentDescription = t.label) },
                            label = { Text(t.label) },
                        )
                    }
                }
            },
        ) { pad ->
            Column(
                Modifier
                    .padding(pad)
                    .fillMaxSize(),
            ) {
                val title = when (tab) {
                    Tab.Foto -> "Galeri"
                    Tab.Album -> albums.firstOrNull { it.id == aid }?.name ?: "Album"
                    Tab.Favorit -> "Favorit"
                    Tab.Pribadi -> "Pribadi"
                }
                Header(
                    title = title,
                    showBack = tab == Tab.Album && aid != null,
                    onBack = { albumId = null },
                )
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
                    when {
                        !hasAccess -> PermissionPrompt(
                            onRequest = { permLauncher.launch(mediaPermissions()) },
                        )
                        tab == Tab.Album && aid == null -> AlbumList(
                            albums, loader, stateAlbumList,
                        ) { albumId = it }
                        else -> MediaGrid(
                            list = list,
                            loader = loader,
                            favs = favs,
                            state = when (tab) {
                                Tab.Foto -> stateFoto
                                Tab.Album -> stateAlbum
                                Tab.Favorit -> stateFav
                                Tab.Pribadi -> statePribadi
                            },
                            emptyText = when (tab) {
                                Tab.Favorit -> "Belum ada favorit. Buka sebuah foto lalu ketuk Suka."
                                Tab.Pribadi -> "Belum ada yang disembunyikan. Buka sebuah foto lalu ketuk Sembunyikan."
                                else -> "Belum ada foto atau video"
                            },
                        ) { viewerIndex = it }
                    }
                }
            }
        }

        val vi = viewerIndex
        if (vi != null && list.isNotEmpty()) {
            Viewer(
                items = list,
                startIndex = vi.coerceIn(0, list.lastIndex),
                loader = loader,
                favs = favs,
                inPrivate = tab == Tab.Pribadi,
                onClose = { viewerIndex = null },
                onToggleFav = { vm.toggleFavorite(it.id) },
                onToggleHidden = {
                    toast(if (it.id in hidden) "Ditampilkan kembali" else "Disembunyikan ke Pribadi")
                    vm.toggleHidden(it.id)
                },
                onEdit = { editingId = it.id },
                onDelete = { requestDelete(it) },
                onPlay = { playingId = it.id },
            )
        }
        LaunchedEffect(list.isEmpty()) { if (list.isEmpty()) viewerIndex = null }

        if (playing != null) {
            VideoPlayer(
                item = playing,
                onClose = { playingId = null },
                onOpenExternal = {
                    playingId = null
                    openVideoExternally(ctx, playing)
                },
            )
        }

        if (editing != null) {
            Editor(
                item = editing,
                onClose = { editingId = null },
                onSavedCopy = {
                    editingId = null
                    vm.refresh()
                },
                onOverwrite = { bmp ->
                    pendingOverwrite = editing to bmp
                    editingId = null
                    val pi = MediaStore.createWriteRequest(ctx.contentResolver, listOf(editing.uri))
                    writeLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
                },
            )
        }
    }
}
