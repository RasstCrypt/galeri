package com.galeri.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/**
 * Satu-satunya bagian aplikasi yang memakai internet. Yang dikirim hanya permintaan ke halaman rilis
 * GitHub, tanpa data apa pun dari HP.
 */
object Updates {
    private const val LATEST = "https://github.com/RasstCrypt/galeri/releases/latest"
    private const val APK = "$LATEST/download/galeri.apk"
    private const val DAY = 24 * 60 * 60 * 1000L

    private const val KEY_AUTO = "auto"
    private const val KEY_LAST = "terakhir"
    private const val KEY_FOUND = "tersedia"
    private const val KEY_SKIPPED = "dilewati"

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("pembaruan", Context.MODE_PRIVATE)

    fun current(ctx: Context): String = ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName.orEmpty()

    fun isAuto(ctx: Context) = prefs(ctx).getBoolean(KEY_AUTO, true)

    fun setAuto(ctx: Context, on: Boolean) = prefs(ctx).edit().putBoolean(KEY_AUTO, on).apply()

    private fun isNewer(found: String, now: String): Boolean {
        val a = found.split('.').map { it.toIntOrNull() ?: 0 }
        val b = now.split('.').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(a.size, b.size)) {
            val d = (a.getOrNull(i) ?: 0) - (b.getOrNull(i) ?: 0)
            if (d != 0) return d > 0
        }
        return false
    }

    /** Versi baru dari pengecekan terakhir, atau null kalau aplikasi ini sudah terbaru. */
    fun available(ctx: Context): String? = prefs(ctx).getString(KEY_FOUND, null)?.takeIf { isNewer(it, current(ctx)) }

    /** True kalau pengecekan berhasil. GitHub mengalihkan alamat ini ke .../tag/v1.9.10. */
    suspend fun check(ctx: Context): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val c = URL(LATEST).openConnection() as HttpURLConnection
            val target = try {
                c.requestMethod = "HEAD"
                c.instanceFollowRedirects = false
                c.connectTimeout = 10_000
                c.readTimeout = 10_000
                c.getHeaderField("Location").orEmpty()
            } finally {
                c.disconnect()
            }
            // Angka ketiga hanya nomor build, jadi tidak dibandingkan
            val version = checkNotNull(Regex("/tag/v(\\d+\\.\\d+)").find(target)) { "alamat tidak dikenal" }.groupValues[1]
            prefs(ctx).edit().putString(KEY_FOUND, version).putLong(KEY_LAST, System.currentTimeMillis()).apply()
        }.onFailure { Log.i("Galeri", "gagal mengecek versi baru: $it") }.isSuccess
    }

    /** Pengecekan otomatis, paling banyak sekali sehari. Hasilnya versi yang perlu ditawarkan, atau null. */
    suspend fun autoCheck(ctx: Context): String? {
        if (!isAuto(ctx)) return null
        val age = System.currentTimeMillis() - prefs(ctx).getLong(KEY_LAST, 0)
        if (age !in 0 until DAY) check(ctx)
        return available(ctx)?.takeIf { it != prefs(ctx).getString(KEY_SKIPPED, null) }
    }

    /** Versi ini tidak ditawarkan lagi dengan sendirinya, tapi tetap ada di dialog Tentang. */
    fun skip(ctx: Context, version: String) = prefs(ctx).edit().putString(KEY_SKIPPED, version).apply()

    fun download(ctx: Context) {
        // Browser dibuka terpisah, supaya Galeri tidak tertutup olehnya saat dibuka lagi
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(APK)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { ctx.startActivity(intent) }
            .onFailure { Toast.makeText(ctx, "Tidak ada browser di HP ini", Toast.LENGTH_SHORT).show() }
    }
}

@Composable
fun UpdateDialog(version: String, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val later = {
        Updates.skip(ctx, version)
        onClose()
    }
    AlertDialog(
        onDismissRequest = later,
        title = { Text("Galeri $version sudah ada") },
        text = {
            Text(
                "Kamu memakai versi ${Updates.current(ctx)}. APK diunduh lewat browser. " +
                    "Setelah selesai, buka filenya untuk memasang. Favorit, Pribadi, dan Brankas tetap ada.",
            )
        },
        confirmButton = {
            TextButton(onClick = {
                later()
                Updates.download(ctx)
            }) { Text("Unduh") }
        },
        dismissButton = { TextButton(onClick = later) { Text("Nanti") } },
    )
}

@Composable
fun AboutDialog(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var auto by remember { mutableStateOf(Updates.isAuto(ctx)) }
    var found by remember { mutableStateOf(Updates.available(ctx)) }
    var checking by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Galeri ${Updates.current(ctx)}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    when {
                        checking -> "Mengecek…"
                        found != null -> "Versi $found sudah ada."
                        else -> result ?: "Cek apakah ada versi yang lebih baru."
                    },
                )
                Row(
                    Modifier
                        .fillMaxWidth()
                        .toggleable(auto, role = Role.Switch) {
                            auto = it
                            Updates.setAuto(ctx, it)
                        },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Cek otomatis sekali sehari", Modifier.weight(1f))
                    Switch(checked = auto, onCheckedChange = null)
                }
                Text(
                    "Internet hanya dipakai untuk melihat nomor versi di GitHub. Foto dan video tidak pernah dikirim.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            if (found != null) {
                TextButton(onClick = { Updates.download(ctx) }) { Text("Unduh") }
            } else {
                TextButton(enabled = !checking, onClick = {
                    checking = true
                    scope.launch {
                        val ok = Updates.check(ctx)
                        found = Updates.available(ctx)
                        result = if (ok) "Kamu sudah memakai versi terbaru." else "Tidak bisa mengecek. Periksa koneksi internet."
                        checking = false
                    }
                }) { Text("Cek sekarang") }
            }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Tutup") } },
    )
}
