package com.galeri.app

import android.Manifest
import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.WindowManager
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
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.unit.dp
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

/** Batas aman jumlah file dalam satu permintaan ke sistem. */
private const val MAX_BATCH = 500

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
    val trash by vm.trash.collectAsStateWithLifecycle()
    val columns by vm.columns.collectAsStateWithLifecycle()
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
    var showTrash by rememberSaveable { mutableStateOf(false) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var kind by rememberSaveable { mutableStateOf(MediaKind.Semua) }
    var picked by remember { mutableStateOf<Set<Long>>(emptySet()) }

    // ---------- kunci tab Pribadi ----------
    var unlocked by remember { mutableStateOf(false) }
    val canLock = remember(unlocked, hasAccess, tabIndex) { hasScreenLock(ctx) }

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
    val locked = tab == Tab.Pribadi && canLock && !unlocked
    // Sampah milik foto tersembunyi hanya muncul di tab Pribadi, supaya tidak bocor ke tab lain
    val trashItems = remember(trash, hidden, tab) {
        trash.filter { (it.id in hidden) == (tab == Tab.Pribadi) }.sortedBy { it.expiresMs }
    }
    val inTrash = showTrash && (tab == Tab.Album || tab == Tab.Pribadi)
    val found = remember(visible, searching, query, kind) {
        if (searching) visible.filter { it.matches(query, kind) } else visible
    }
    val list: List<MediaItem> = when {
        locked -> emptyList()
        inTrash -> trashItems
        else -> when (tab) {
            Tab.Foto -> found
            Tab.Album -> if (aid != null) visible.filter { it.bucketId == aid } else emptyList()
            Tab.Favorit -> visible.filter { it.id in favs }
            Tab.Pribadi -> hiddenItems
        }
    }
    val chosen = list.filter { it.id in picked }
    val selecting = chosen.isNotEmpty()

    LaunchedEffect(tab) {
        if (tab != Tab.Pribadi) {
            unlocked = false
        } else if (canLock && !unlocked) {
            askUnlock(ctx) { unlocked = true }
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        unlocked = false
        if (tab == Tab.Pribadi && canLock) {
            viewerIndex = null
            playingId = null
            picked = emptySet()
        }
    }
    // Isi tab Pribadi tidak ikut terlihat di daftar aplikasi terakhir atau screenshot
    DisposableEffect(tab == Tab.Pribadi) {
        val window = (ctx as? Activity)?.window
        if (tab == Tab.Pribadi) window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }

    val stateFoto = rememberLazyGridState()
    val stateAlbumList = rememberLazyGridState()
    val stateAlbum = rememberLazyGridState()
    val stateFav = rememberLazyGridState()
    val statePribadi = rememberLazyGridState()
    val stateTrash = rememberLazyGridState()
    LaunchedEffect(aid) { stateAlbum.scrollToItem(0) }
    LaunchedEffect(query, kind) { if (searching) stateFoto.scrollToItem(0) }

    fun closeSearch() {
        searching = false
        query = ""
        kind = MediaKind.Semua
    }

    // ---------- sampah, pulihkan, hapus permanen (konfirmasi dari sistem) ----------
    var doneMessage by rememberSaveable { mutableStateOf("") }
    val requestLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult(),
    ) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            picked = emptySet()
            toast(doneMessage)
        }
        vm.refresh()
    }

    fun ask(targets: List<MediaItem>, message: String, request: (List<Uri>) -> PendingIntent) {
        if (targets.size > MAX_BATCH) {
            toast("Pilih maksimal $MAX_BATCH sekaligus")
            return
        }
        doneMessage = message
        requestLauncher.launch(IntentSenderRequest.Builder(request(targets.map { it.uri }).intentSender).build())
    }

    fun moveToTrash(targets: List<MediaItem>) =
        ask(targets, "Dipindahkan ke Sampah") { MediaStore.createTrashRequest(ctx.contentResolver, it, true) }

    fun restore(targets: List<MediaItem>) =
        ask(targets, "Dipulihkan") { MediaStore.createTrashRequest(ctx.contentResolver, it, false) }

    fun deleteForever(targets: List<MediaItem>) =
        ask(targets, "Dihapus permanen") { MediaStore.createDeleteRequest(ctx.contentResolver, it) }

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
    val canGoBack = tab == Tab.Album && aid != null
    BackHandler(enabled = viewerIndex != null || selecting || inTrash || canGoBack || searching) {
        when {
            viewerIndex != null -> viewerIndex = null
            selecting -> picked = emptySet()
            inTrash -> showTrash = false
            searching -> closeSearch()
            else -> albumId = null
        }
    }

    // ---------- tampilan ----------
    Box(Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                if (selecting) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .navigationBarsPadding()
                            .padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        if (inTrash) {
                            ActionButton(Icons.Filled.Refresh, "Pulihkan") { restore(chosen) }
                            ActionButton(Icons.Filled.Delete, "Hapus permanen") { deleteForever(chosen) }
                        } else {
                            val ids = chosen.map { it.id }.toSet()
                            val allFav = favs.containsAll(ids)
                            ActionButton(Icons.Filled.Favorite, if (allFav) "Batal suka" else "Suka") {
                                vm.setFavorite(ids, !allFav)
                                picked = emptySet()
                            }
                            ActionButton(Icons.Filled.Share, "Bagikan") {
                                if (chosen.size > MAX_BATCH) toast("Pilih maksimal $MAX_BATCH sekaligus") else shareMany(ctx, chosen)
                            }
                            ActionButton(Icons.Filled.Lock, if (tab == Tab.Pribadi) "Tampilkan" else "Sembunyikan") {
                                val hide = tab != Tab.Pribadi
                                vm.setHidden(ids, hide)
                                picked = emptySet()
                                toast(if (hide) "Disembunyikan ke Pribadi" else "Ditampilkan kembali")
                            }
                            ActionButton(Icons.Filled.Delete, "Hapus") { moveToTrash(chosen) }
                        }
                    }
                } else {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.background) {
                        Tab.entries.forEachIndexed { i, t ->
                            NavigationBarItem(
                                selected = tabIndex == i,
                                onClick = {
                                    tabIndex = i
                                    albumId = null
                                    showTrash = false
                                    picked = emptySet()
                                    closeSearch()
                                },
                                icon = { Icon(t.icon, contentDescription = t.label) },
                                label = { Text(t.label) },
                            )
                        }
                    }
                }
            },
        ) { pad ->
            Column(
                Modifier
                    .padding(pad)
                    .fillMaxSize(),
            ) {
                val title = when {
                    selecting -> "${chosen.size} dipilih"
                    inTrash -> "Sampah"
                    else -> when (tab) {
                        Tab.Foto -> "Galeri"
                        Tab.Album -> albums.firstOrNull { it.id == aid }?.name ?: "Album"
                        Tab.Favorit -> "Favorit"
                        Tab.Pribadi -> "Pribadi"
                    }
                }
                if (searching && !selecting) {
                    SearchBar(
                        query = query,
                        onQuery = { query = it },
                        kind = kind,
                        onKind = { kind = it },
                        count = list.size,
                        onClose = { closeSearch() },
                    )
                } else {
                    Header(
                        title = title,
                        showBack = selecting || inTrash || canGoBack,
                        onBack = {
                            when {
                                selecting -> picked = emptySet()
                                inTrash -> showTrash = false
                                else -> albumId = null
                            }
                        },
                        selecting = selecting,
                    ) {
                        when {
                            selecting -> TextButton(onClick = { picked = list.map { it.id }.toSet() }) { Text("Pilih semua") }
                            inTrash || locked || !hasAccess -> {}
                            tab == Tab.Foto -> IconButton(onClick = { searching = true }) {
                                Icon(Icons.Filled.Search, contentDescription = "Cari")
                            }
                            tab == Tab.Pribadi || (tab == Tab.Album && aid == null) ->
                                TextButton(onClick = { showTrash = true }) { Text("Sampah (${trashItems.size})") }
                        }
                    }
                }
                if (tab == Tab.Pribadi && !canLock) NoLockNotice()
                if (inTrash && !locked && list.isNotEmpty() && !selecting) {
                    Text(
                        "Foto di sini dihapus otomatis oleh Android setelah 30 hari. Ketuk foto untuk memilih.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
                    when {
                        !hasAccess -> PermissionPrompt(
                            onRequest = { permLauncher.launch(mediaPermissions()) },
                        )
                        locked -> LockedScreen { askUnlock(ctx) { unlocked = true } }
                        tab == Tab.Album && aid == null && !inTrash -> AlbumList(
                            albums, loader, stateAlbumList,
                        ) { albumId = it }
                        else -> MediaGrid(
                            list = list,
                            loader = loader,
                            favs = favs,
                            state = when {
                                inTrash -> stateTrash
                                tab == Tab.Foto -> stateFoto
                                tab == Tab.Album -> stateAlbum
                                tab == Tab.Favorit -> stateFav
                                else -> statePribadi
                            },
                            emptyText = when {
                                inTrash -> "Sampah kosong"
                                searching -> "Tidak ada yang cocok"
                                tab == Tab.Favorit -> "Belum ada favorit. Buka sebuah foto lalu ketuk Suka."
                                tab == Tab.Pribadi -> "Belum ada yang disembunyikan. Buka sebuah foto lalu ketuk Sembunyikan."
                                else -> "Belum ada foto atau video"
                            },
                            selected = picked,
                            columns = columns,
                            onColumns = { vm.setColumns(it) },
                            showDates = !inTrash,
                            onLongPress = { picked = if (it.id in picked) picked - it.id else picked + it.id },
                        ) { index ->
                            val id = list[index].id
                            if (selecting || inTrash) {
                                picked = if (id in picked) picked - id else picked + id
                            } else {
                                viewerIndex = index
                            }
                        }
                    }
                }
            }
        }

        val vi = viewerIndex
        if (vi != null && !inTrash && list.isNotEmpty()) {
            Viewer(
                items = list,
                startIndex = vi.coerceIn(0, list.lastIndex),
                loader = loader,
                favs = favs,
                inPrivate = tab == Tab.Pribadi,
                onClose = { viewerIndex = null },
                onToggleFav = { vm.setFavorite(setOf(it.id), it.id !in favs) },
                onToggleHidden = {
                    toast(if (it.id in hidden) "Ditampilkan kembali" else "Disembunyikan ke Pribadi")
                    vm.setHidden(setOf(it.id), it.id !in hidden)
                },
                onEdit = { editingId = it.id },
                onDelete = { moveToTrash(listOf(it)) },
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
                onSavedCopy = { newId ->
                    // Salinan dari foto tersembunyi ikut disembunyikan
                    if (editing.id in hidden) vm.setHidden(setOf(newId), true)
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
