package com.galeri.app

import android.content.Context
import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.util.Locale

enum class Clean(val label: String) { Duplikat("Duplikat"), Terbesar("File terbesar") }

data class Scan(val done: Int, val total: Int, val running: Boolean, val groups: List<List<MediaItem>>)

const val LARGEST_COUNT = 200

object Cleaner {
    private const val HEAD = 64L * 1024

    private fun hash(ctx: Context, m: MediaItem, limit: Long): String? =
        runCatching { AlbumRepository.openOriginal(ctx, m).use { it.sha256(limit) } }.getOrNull()

    /** File yang isinya persis sama. Hanya file berukuran sama yang dibaca, jadi cepat. */
    fun duplicates(ctx: Context, items: List<MediaItem>, stopped: () -> Boolean, progress: (Int, Int) -> Unit): List<List<MediaItem>> {
        val candidates = items.filter { it.sizeBytes > 0 }.groupBy { it.sizeBytes }.values.filter { it.size > 1 }
        val total = candidates.sumOf { it.size }
        var done = 0
        val out = ArrayList<List<MediaItem>>()
        for (sameSize in candidates) {
            val sameHead = sameSize.groupBy { m ->
                if (stopped()) return out
                progress(++done, total)
                hash(ctx, m, HEAD)
            }
            for ((head, group) in sameHead) {
                if (head == null || group.size < 2) continue
                val same = if (group[0].sizeBytes <= HEAD) {
                    listOf(group)
                } else {
                    group.groupBy { if (stopped()) return out else hash(ctx, it, Long.MAX_VALUE) }
                        .filter { (full, l) -> full != null && l.size > 1 }.values
                }
                out += same
            }
        }
        return out.sortedByDescending { it[0].sizeBytes * (it.size - 1) }
    }

    /** Yang pertama adalah yang disarankan untuk disimpan: favorit dulu, lalu yang paling lama. */
    fun keeperFirst(group: List<MediaItem>, favs: Set<Long>) =
        group.sortedWith(compareBy({ it.id !in favs }, { it.dateMs }, { it.id }))
}

@Composable
fun CleanBar(
    kind: Clean,
    scan: Scan?,
    groups: List<List<MediaItem>>,
    onKind: (Clean) -> Unit,
    onPickCopies: () -> Unit,
) {
    val ctx = LocalContext.current
    Column(Modifier.padding(horizontal = 16.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Clean.entries.forEach { c -> FilterChip(selected = c == kind, onClick = { onKind(c) }, label = { Text(c.label) }) }
        }
        if (kind == Clean.Terbesar) {
            Note("Diurutkan dari yang terbesar. Tahan foto untuk memilih.")
        } else if (scan == null || scan.running) {
            LinearProgressIndicator(
                progress = { if (scan == null || scan.total == 0) 0f else scan.done.toFloat() / scan.total },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
            )
            Note("Memeriksa file yang ukurannya sama…")
        } else if (groups.isNotEmpty()) {
            val extra = groups.sumOf { it[0].sizeBytes * (it.size - 1) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    String.format(Locale.US, "%d grup, bisa menghemat %s", groups.size, Formatter.formatShortFileSize(ctx, extra)),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                )
                TextButton(onClick = onPickCopies) { Text("Pilih salinannya") }
            }
            Note("Satu file di setiap grup selalu disisakan. Memori baru bertambah setelah Sampah dikosongkan.")
        }
    }
}

@Composable
private fun Note(text: String) = Text(
    text,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    style = MaterialTheme.typography.bodySmall,
    modifier = Modifier.padding(bottom = 8.dp),
)
