package com.galeri.app

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.provider.MediaStore
import android.provider.MediaStore.MediaColumns
import android.util.Log
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.io.File
import java.io.InputStream

/** Folder tujuan. [volume] membedakan memori HP dan kartu SD. */
data class Target(val name: String, val folder: String, val volume: String)

fun newAlbum(name: String) = Target(name, "Pictures/$name/", MediaStore.VOLUME_EXTERNAL_PRIMARY)

object AlbumRepository {

    /** Android hanya mengizinkan foto dan video disimpan di dua folder utama ini. */
    fun accepts(folder: String) = folder.startsWith("Pictures/") || folder.startsWith("DCIM/")

    /** Memindahkan file. Pemanggil harus sudah mendapat izin tulis dari createWriteRequest. */
    fun move(ctx: Context, item: MediaItem, folder: String): Boolean = update(ctx, item, MediaColumns.RELATIVE_PATH, folder)

    fun rename(ctx: Context, item: MediaItem, name: String): Boolean = update(ctx, item, MediaColumns.DISPLAY_NAME, name)

    private fun update(ctx: Context, item: MediaItem, column: String, value: String): Boolean = runCatching {
        ctx.contentResolver.update(item.uri, ContentValues().apply { put(column, value) }, null, null) > 0
    }.onFailure { Log.w("Galeri", "gagal mengubah $column", it) }.getOrDefault(false)

    /** Isi file apa adanya. Tanpa izin lokasi media, Android menghapus data GPS dari isi yang dibaca. */
    fun openOriginal(ctx: Context, item: MediaItem): InputStream {
        if (item.inVault) return Vault.file(item).inputStream()
        val cr = ctx.contentResolver
        return runCatching { cr.openInputStream(MediaStore.setRequireOriginal(item.uri)) }.getOrNull()
            ?: checkNotNull(cr.openInputStream(item.uri))
    }

    /** Hasilnya id file baru, atau null kalau gagal atau dibatalkan. */
    fun copy(ctx: Context, item: MediaItem, to: Target, stopped: () -> Boolean): Long? =
        write(ctx, to, item.name, item.mime, item.isVideo, item.dateMs, stopped) { openOriginal(ctx, item) }

    fun write(
        ctx: Context,
        to: Target,
        name: String,
        mime: String,
        isVideo: Boolean,
        dateMs: Long,
        stopped: () -> Boolean,
        open: () -> InputStream,
    ): Long? {
        val cr = ctx.contentResolver
        val base = if (isVideo) {
            MediaStore.Video.Media.getContentUri(to.volume)
        } else {
            MediaStore.Images.Media.getContentUri(to.volume)
        }
        val values = ContentValues().apply {
            put(MediaColumns.DISPLAY_NAME, name)
            put(MediaColumns.MIME_TYPE, mime)
            put(MediaColumns.RELATIVE_PATH, to.folder)
            put(MediaColumns.IS_PENDING, 1)
        }
        val uri = runCatching { cr.insert(base, values) }
            .onFailure { Log.w("Galeri", "gagal membuat file", it) }.getOrNull() ?: return null
        return runCatching {
            open().use { input ->
                cr.openOutputStream(uri)!!.use { out ->
                    val buffer = ByteArray(256 * 1024)
                    while (true) {
                        check(!stopped()) { "dibatalkan" }
                        val n = input.read(buffer)
                        if (n < 0) break
                        out.write(buffer, 0, n)
                    }
                }
            }
            // Tanggal file ikut disalin, supaya salinannya tidak muncul sebagai foto hari ini
            runCatching {
                cr.query(uri, arrayOf(MediaColumns.DATA), null, null, null)?.use { c ->
                    if (c.moveToFirst()) File(c.getString(0)).setLastModified(dateMs)
                }
            }
            check(cr.update(uri, ContentValues().apply { put(MediaColumns.IS_PENDING, 0) }, null, null) > 0)
            ContentUris.parseId(uri)
        }.onFailure {
            Log.w("Galeri", "gagal menyalin", it)
            runCatching { cr.delete(uri, null, null) }
        }.getOrNull()
    }
}

/** Null kalau namanya boleh dipakai. */
fun nameProblem(name: String): String? = when {
    name.isBlank() -> "Nama tidak boleh kosong"
    name.any { it in "/\\:*?\"<>|" || it.isISOControl() } -> "Jangan pakai / \\ : * ? \" < > |"
    name.trim().startsWith(".") -> "Jangan diawali titik"
    name.trim().length > 80 -> "Nama terlalu panjang"
    else -> null
}

@Composable
fun NameDialog(
    title: String,
    initial: String,
    confirm: String,
    suffix: String = "",
    problem: (String) -> String? = { null },
    onClose: () -> Unit,
    onDone: (String) -> Unit,
) {
    var field by remember { mutableStateOf(TextFieldValue(initial, TextRange(initial.length))) }
    val name = field.text
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val issue = nameProblem(name) ?: problem(name.trim())
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = field,
                onValueChange = { field = it },
                modifier = Modifier.focusRequester(focus),
                singleLine = true,
                isError = issue != null && name.isNotEmpty(),
                supportingText = { if (issue != null && name.isNotEmpty()) Text(issue) },
                placeholder = { Text("Tulis nama") },
                suffix = { if (suffix.isNotEmpty()) Text(suffix) },
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Done,
                ),
            )
        },
        confirmButton = {
            TextButton(enabled = issue == null && name.trim() != initial, onClick = { onDone(name.trim()) }) { Text(confirm) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Batal") } },
    )
}

@Composable
fun AlbumPicker(
    count: Int,
    albums: List<Album>,
    onClose: () -> Unit,
    onNew: (move: Boolean) -> Unit,
    onPick: (Album, move: Boolean) -> Unit,
) {
    var move by remember { mutableStateOf(true) }
    val usable = remember(albums) { albums.filter { AlbumRepository.accepts(it.cover.folder) } }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(if (count == 1) "Masukkan ke album" else "Masukkan $count file ke album") },
        text = {
            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = move, onClick = { move = true }, label = { Text("Pindahkan") })
                    FilterChip(selected = !move, onClick = { move = false }, label = { Text("Salin") })
                }
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    item {
                        Text(
                            "+ Album baru",
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onNew(move) }
                                .padding(vertical = 14.dp),
                        )
                    }
                    items(usable, key = { it.id }) { a ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { onPick(a, move) }
                                .padding(vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                a.name,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text("${a.count}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Batal") } },
    )
}

/** Pekerjaan panjang yang sedang berjalan. */
data class Work(val title: String, val done: Int, val total: Int)

@Composable
fun WorkDialog(work: Work, onStop: () -> Unit) {
    AlertDialog(
        onDismissRequest = {},
        title = { Text(work.title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                LinearProgressIndicator(
                    progress = { if (work.total == 0) 0f else work.done.toFloat() / work.total },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("${work.done} dari ${work.total}", style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = onStop) { Text("Hentikan") } },
    )
}
