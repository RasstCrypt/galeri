package com.galeri.app

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.ImageLoader
import coil.compose.AsyncImage

data class Album(val id: Long, val name: String, val count: Int, val cover: MediaItem)

/** Menahan sentuhan supaya tidak tembus ke layar di bawah (dipakai viewer dan editor). */
fun Modifier.blockTouches(): Modifier = pointerInput(Unit) { detectTapGestures { } }

@Composable
fun Header(
    title: String,
    showBack: Boolean,
    onBack: () -> Unit,
    selecting: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(64.dp)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showBack) {
            IconButton(onClick = onBack) {
                if (selecting) {
                    Icon(Icons.Filled.Close, contentDescription = "Batal memilih")
                } else {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                }
            }
        }
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(start = if (showBack) 0.dp else 8.dp),
        )
        actions()
    }
}

@Composable
fun EmptyState(text: String) {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(
            text,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MediaGrid(
    list: List<MediaItem>,
    loader: ImageLoader,
    favs: Set<Long>,
    state: LazyGridState,
    emptyText: String,
    selected: Set<Long>,
    onLongPress: (MediaItem) -> Unit,
    onOpen: (Int) -> Unit,
) {
    if (list.isEmpty()) {
        EmptyState(emptyText)
    } else {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(104.dp),
            state = state,
            contentPadding = PaddingValues(1.dp),
            horizontalArrangement = Arrangement.spacedBy(1.dp),
            verticalArrangement = Arrangement.spacedBy(1.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            itemsIndexed(list, key = { _, m -> m.id }) { index, m ->
                val isSelected = m.id in selected
                Box(
                    Modifier
                        .aspectRatio(1f)
                        .semantics { this.selected = isSelected }
                        .combinedClickable(
                            onLongClickLabel = "Pilih",
                            onLongClick = { onLongPress(m) },
                            onClick = { onOpen(index) },
                        ),
                ) {
                    AsyncImage(
                        model = m.uri,
                        contentDescription = m.name,
                        imageLoader = loader,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    if (m.expiresMs > 0) {
                        val days = ((m.expiresMs - System.currentTimeMillis() + 86_399_999L) / 86_400_000L).coerceIn(0, 30)
                        Text(
                            "$days hari lagi",
                            color = Color.White,
                            fontSize = 11.sp,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .background(Color(0xAA000000))
                                .padding(horizontal = 5.dp, vertical = 2.dp),
                        )
                    }
                    if (isSelected) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .background(Color(0x88000000)),
                        )
                        Icon(
                            Icons.Filled.Check,
                            contentDescription = "Dipilih",
                            tint = Color(0xFF0B0B0C),
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(6.dp)
                                .size(24.dp)
                                .background(MaterialTheme.colorScheme.primary, CircleShape)
                                .padding(4.dp),
                        )
                    }
                    if (m.isVideo) {
                        Icon(
                            Icons.Filled.PlayArrow,
                            contentDescription = "Video",
                            tint = Color.White,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(4.dp)
                                .size(20.dp),
                        )
                    }
                    if (m.id in favs) {
                        Icon(
                            Icons.Filled.Favorite,
                            contentDescription = "Favorit",
                            tint = Color(0xFFFF4D6D),
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(4.dp)
                                .size(16.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AlbumList(
    albums: List<Album>,
    loader: ImageLoader,
    state: LazyGridState,
    onOpen: (Long) -> Unit,
) {
    if (albums.isEmpty()) {
        EmptyState("Belum ada album")
    } else {
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            state = state,
            contentPadding = PaddingValues(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(albums, key = { it.id }) { a ->
                Column(Modifier.clickable { onOpen(a.id) }) {
                    AsyncImage(
                        model = a.cover.uri,
                        contentDescription = a.name,
                        imageLoader = loader,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(12.dp)),
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        a.name,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        "${a.count}",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }
}

@Composable
fun PermissionPrompt(onRequest: () -> Unit) {
    val ctx = LocalContext.current
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            "Izinkan akses ke foto dan video agar galeri bisa ditampilkan.",
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(16.dp))
        Button(onClick = onRequest) { Text("Beri izin") }
        TextButton(
            onClick = {
                ctx.startActivity(
                    Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", ctx.packageName, null),
                    ),
                )
            },
        ) { Text("Buka pengaturan app") }
    }
}
