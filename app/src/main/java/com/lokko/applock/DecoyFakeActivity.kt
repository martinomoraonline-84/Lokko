package com.lokko.applock

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.fragment.app.FragmentActivity

/**
 * Pantalla que el servicio de accesibilidad pone encima de una app realmente
 * protegida durante una sesión señuelo (alcance "Lokko + apps protegidas").
 * Nunca muestra nada relacionado con Lokko: o un error de conexión genérico
 * o una pantalla vacía, según `decoy_fake_style`.
 */
class DecoyFakeActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val style = intent.getStringExtra(EXTRA_FAKE_STYLE) ?: SecurityVault.DECOY_FAKE_ERROR
        setContent {
            if (style == SecurityVault.DECOY_FAKE_BLANK) {
                BlankFakeScreen(onDismiss = { finish() })
            } else {
                ConnectionErrorFakeScreen(onDismiss = { finish() })
            }
        }
    }

    override fun onStop() {
        super.onStop()
        // Si el usuario se va al home desde la falsa, liberamos el flag del servicio.
        LockSessionManager.overlayShowing = false
    }

    companion object {
        const val EXTRA_FAKE_STYLE = "FAKE_STYLE"
    }
}

@Composable
private fun BlankFakeScreen(onDismiss: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White)
            .clickable { onDismiss() }
    )
}

@Composable
private fun ConnectionErrorFakeScreen(onDismiss: () -> Unit) {
    Box(modifier = Modifier.fillMaxSize().background(Color(0xFFFAFAFA)))
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Sin conexión") },
        text = { Text("No se pudo establecer la conexión. Comprueba tu red e inténtalo de nuevo más tarde.") },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Aceptar") }
        }
    )
}
