package com.galeri.app

import android.text.format.Formatter
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class MediaKind { Semua, Foto, Video, Screenshot }

/** Setiap kata harus ada di nama file atau nama album. */
fun MediaItem.matches(query: String, kind: MediaKind): Boolean {
    val kindOk = when (kind) {
        MediaKind.Semua -> true
        MediaKind.Foto -> !isVideo && !isScreenshot
        MediaKind.Video -> isVideo
        MediaKind.Screenshot -> isScreenshot
    }
    return kindOk && query.trim().split(' ').all {
        name.contains(it, ignoreCase = true) || bucket.contains(it, ignoreCase = true)
    }
}

@Composable
fun SearchBar(
    query: String,
    onQuery: (String) -> Unit,
    kind: MediaKind,
    onKind: (MediaKind) -> Unit,
    count: Int,
    onClose: () -> Unit,
) {
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    var focused by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!focused) focus.requestFocus()
        focused = true
    }
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .height(64.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onClose) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Tutup pencarian")
            }
            TextField(
                value = query,
                onValueChange = onQuery,
                placeholder = { Text("Cari nama file atau album") },
                singleLine = true,
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { onQuery("") }) {
                            Icon(Icons.Filled.Close, contentDescription = "Hapus tulisan")
                        }
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(focus),
            )
        }
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MediaKind.entries.forEach { k ->
                FilterChip(
                    selected = kind == k,
                    onClick = {
                        focusManager.clearFocus()
                        onKind(k)
                    },
                    label = { Text(k.name) },
                )
            }
        }
        Text(
            "$count ditemukan",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
        )
    }
}

private fun clock(ms: Long): String {
    val s = ms / 1000
    return if (s >= 3600) {
        String.format(Locale.US, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60)
    } else {
        String.format(Locale.US, "%d:%02d", s / 60, s % 60)
    }
}

@Composable
fun InfoDialog(item: MediaItem, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val rows = remember(item) {
        val date = Instant.ofEpochMilli(item.dateMs).atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy, HH.mm", INDONESIA))
        buildList {
            add("Nama" to item.name)
            add("Tanggal" to date)
            add("Ukuran file" to Formatter.formatShortFileSize(ctx, item.sizeBytes))
            if (item.width > 0 && item.height > 0) {
                val mp = item.width.toLong() * item.height / 1_000_000.0
                val extra = if (!item.isVideo && mp >= 0.1) String.format(INDONESIA, " (%.1f MP)", mp) else ""
                add("Resolusi" to "${item.width} × ${item.height}$extra")
            }
            if (item.isVideo && item.durationMs > 0) add("Durasi" to clock(item.durationMs))
            if (item.folder.isNotEmpty()) add("Lokasi file" to item.folder)
            if (item.mime.isNotEmpty()) add("Jenis" to item.mime)
        }
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(if (item.isVideo) "Info video" else "Info foto") },
        text = {
            SelectionContainer {
                Column(
                    Modifier
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    rows.forEach { (label, value) ->
                        Column {
                            Text(
                                label,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.labelMedium,
                            )
                            Text(value, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Tutup") } },
    )
}
