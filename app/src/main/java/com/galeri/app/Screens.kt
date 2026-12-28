package com.galeri.app

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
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
import androidx.compose.foundation.lazy.grid.GridItemSpan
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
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
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

val INDONESIA: Locale = Locale.forLanguageTag("id-ID")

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
    columns: Int,
    onColumns: (Int) -> Unit,
    showDates: Boolean,
    sections: List<Section>? = null,
    badge: ((MediaItem) -> String)? = null,
    onLongPress: (MediaItem) -> Unit,
    onOpen: (Int) -> Unit,
) {
    if (list.isEmpty()) {
        EmptyState(emptyText)
    } else {
        val config = LocalConfiguration.current
        val shortSide = minOf(config.screenWidthDp, config.screenHeightDp)
        val groups = remember(list, showDates, sections) {
            sections ?: if (showDates) groupByDate(list) else listOf(Section(null, 0, list))
        }
        val currentColumns by rememberUpdatedState(columns)
        val changeColumns by rememberUpdatedState(onColumns)
        LazyVerticalGrid(
            // Ukuran sel dihitung dari sisi pendek layar, jadi posisi mendatar memuat lebih banyak kolom
            columns = GridCells.Adaptive(((shortSide - 1f) / columns - 1.5f).dp),
            state = state,
            contentPadding = PaddingValues(1.dp),
            horizontalArrangement = Arrangement.spacedBy(1.dp),
            verticalArrangement = Arrangement.spacedBy(1.dp),
            modifier = Modifier
                .fillMaxSize()
                .pinchSteps { step -> changeColumns(currentColumns + step) },
        ) {
            groups.forEach { group ->
                if (group.label != null) {
                    item(
                        key = "tanggal-${group.start}-${group.label}",
                        span = { GridItemSpan(maxLineSpan) },
                        contentType = "tanggal",
                    ) {
                        Text(
                            group.label,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.padding(start = 12.dp, top = 16.dp, bottom = 8.dp),
                        )
                    }
                }
                itemsIndexed(group.items, key = { _, m -> m.id }, contentType = { _, _ -> "media" }) { i, m ->
                    val index = group.start + i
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
                            model = imageOf(m),
                            contentDescription = m.name,
                            imageLoader = loader,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        if (badge != null) {
                            Text(
                                badge(m),
                                color = Color.White,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .background(Color(0xAA000000))
                                    .padding(horizontal = 5.dp, vertical = 2.dp),
                            )
                        }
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
}

/** Satu kelompok foto dengan judul; [start] adalah posisi foto pertamanya di daftar lengkap. */
class Section(val label: String?, val start: Int, val items: List<MediaItem>)

private fun groupByDate(list: List<MediaItem>): List<Section> {
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val month = DateTimeFormatter.ofPattern("MMMM yyyy", INDONESIA)
    fun label(m: MediaItem): String {
        val day = Instant.ofEpochMilli(m.dateMs).atZone(zone).toLocalDate()
        return when (day) {
            today -> "Hari ini"
            today.minusDays(1) -> "Kemarin"
            else -> day.format(month)
        }
    }
    val out = ArrayList<Section>()
    var start = 0
    while (start < list.size) {
        val name = label(list[start])
        var end = start + 1
        while (end < list.size && label(list[end]) == name) end++
        out += Section(name, start, list.subList(start, end))
        start = end
    }
    return out
}

/** Cubit dua jari: -1 saat jari merenggang (foto membesar), +1 saat merapat. */
private fun Modifier.pinchSteps(onStep: (Int) -> Unit): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        var zoom = 1f
        do {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            if (event.changes.count { it.pressed } > 1) {
                zoom *= event.calculateZoom()
                if (zoom > 1.3f) {
                    onStep(-1)
                    zoom = 1f
                } else if (zoom < 0.77f) {
                    onStep(1)
                    zoom = 1f
                }
                // Ditahan di sini supaya grid tidak ikut bergeser dan foto tidak terpilih
                event.changes.forEach { it.consume() }
            }
        } while (event.changes.any { it.pressed })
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
                        model = imageOf(a.cover),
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
