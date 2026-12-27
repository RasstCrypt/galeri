package com.galeri.app

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_WEAK
import android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import android.hardware.biometrics.BiometricPrompt
import android.os.CancellationSignal
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** True kalau HP punya kunci layar (PIN, pola, sandi, atau biometrik). */
fun hasScreenLock(ctx: Context): Boolean =
    ctx.getSystemService(KeyguardManager::class.java).isDeviceSecure

/** Meminta sidik jari, wajah, atau kunci layar HP. */
fun askUnlock(ctx: Context, onSuccess: () -> Unit) {
    val prompt = BiometricPrompt.Builder(ctx)
        .setTitle("Buka tab Pribadi")
        .setAllowedAuthenticators(BIOMETRIC_WEAK or DEVICE_CREDENTIAL)
        .build()
    prompt.authenticate(
        CancellationSignal(),
        ctx.mainExecutor,
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onSuccess()
        },
    )
}

@Composable
fun LockedScreen(onUnlock: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            Icons.Filled.Lock,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(48.dp),
        )
        Spacer(Modifier.height(16.dp))
        Text("Tab Pribadi terkunci", textAlign = TextAlign.Center)
        Spacer(Modifier.height(16.dp))
        Button(onClick = onUnlock) { Text("Buka kunci") }
    }
}

/** Ditampilkan kalau HP belum punya kunci layar, sehingga tab Pribadi tidak bisa dikunci. */
@Composable
fun NoLockNotice() {
    val ctx = LocalContext.current
    Text(
        "HP ini belum punya kunci layar, jadi tab Pribadi tidak terkunci. Ketuk untuk membuka pengaturan keamanan.",
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable { ctx.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS)) }
            .padding(horizontal = 16.dp, vertical = 10.dp),
    )
}
