package com.lokko.applock

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.setContent
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity

class MainActivity : FragmentActivity() {

    private lateinit var vault: SecurityVault
    private lateinit var bioHelper: BiometricHelper

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        vault = SecurityVault(this)
        bioHelper = BiometricHelper(this)

        // Android 13+: el aviso persistente del servicio necesita este permiso en runtime.
        requestNotificationPermissionIfNeeded()

        val bypassDisguise = intent.getBooleanExtra(EXTRA_BYPASS_DISGUISE, false)
        val startedFromCalculator = vault.getDisguiseMode() == DisguiseMode.CALCULATOR.name && !bypassDisguise

        setContent {
            var configured by remember { mutableStateOf(vault.isConfigured()) }
            // El código secreto (*#*#1234#*#*) solo desactiva el disfraz:
            // NUNCA salta la puerta de autenticación (maestra o señuelo).
            var unlocked by remember { mutableStateOf(!configured) }
            var nightMode by remember { mutableStateOf(vault.nightMode) }
            var calculatorUnlocked by remember { mutableStateOf(!startedFromCalculator) }
            var authenticated by remember { mutableStateOf(FirebaseAccount.currentUser() != null) }
            val palette = lokkoPalette(nightMode)
            val accessibilityEnabled by rememberAccessibilityEnabled()

            when {
                // 1) Registro / inicio de sesión (email, Google o invitado) al abrir la app
                !authenticated -> AuthScreen(palette) { authenticated = true }

                // 2) Configuración de la bóveda (clave/patrón/huella, preguntas, correo)
                !configured -> OnboardingScreen(vault, palette) {
                    configured = true
                    unlocked = true
                    // Samsung cierra servicios en segundo plano: pedimos la exclusión de batería.
                    maybeRequestBatteryExemption()
                }

                // 3) PUERTA OBLIGATORIA: sin accesibilidad no se puede usar la bóveda
                configured && !accessibilityEnabled -> AccessibilityPermissionScreen(
                    palette = palette,
                    onGranted = {}
                )

                !unlocked -> AppGate(vault, bioHelper) {
                    unlocked = true
                    if (DecoySession.isDecoyActive) {
                        GhostPinLauncher.launchGhostApp(this@MainActivity, vault)
                        moveTaskToBack(true)
                    }
                }

                !calculatorUnlocked -> FakeCalculatorGate(
                    onVaultRequested = { calculatorUnlocked = true }
                )

                else -> VaultHome(
                    vault = vault,
                    palette = palette,
                    nightMode = nightMode,
                    onToggleNight = { value ->
                        nightMode = value
                        vault.nightMode = value
                    },
                    onLockNow = { unlocked = false }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val bypass = intent.getBooleanExtra(EXTRA_BYPASS_DISGUISE, false)
        if (bypass) {
            setIntent(intent)
            recreate()
        }
    }

    /** Android 13+ (API 33): pide el permiso de notificaciones una vez. */
    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val granted = ContextCompat.checkSelfPermission(
            this, Manifest.permission.POST_NOTIFICATIONS
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (!granted) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                1001
            )
        }
    }

    /** Pide excluir a Lokko de la optimización de batería (clave en Samsung). */
    private fun maybeRequestBatteryExemption() {
        runCatching {
            val pm = getSystemService(POWER_SERVICE) as PowerManager
            if (!pm.isIgnoringBatteryOptimizations(packageName)) {
                startActivity(
                    Intent(
                        Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                        Uri.parse("package:$packageName")
                    )
                )
            }
        }
    }

    companion object {
        const val EXTRA_BYPASS_DISGUISE = "BYPASS_DISGUISE"
    }
}

/**
 * Camuflaje "Calculadora": parece una calculadora real.
 * Si escribes tu clave de 6 números y pulsas "=", se abre Lokko.
 * Si pulsas "=" sin nada escrito, aparece la pantalla de desbloqueo normal
 * (para quien use patrón o huella).
 */
@Composable
private fun FakeCalculatorGate(onVaultRequested: () -> Unit) {
    var display by remember { mutableStateOf("0") }
    val context = androidx.compose.ui.platform.LocalContext.current
    val vault = remember(context) { SecurityVault(context) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF1A2229), Color(0xFF0E1418))))
            .statusBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp),
            verticalArrangement = Arrangement.Bottom
        ) {
            Text(
                display,
                color = Color.White,
                fontSize = 54.sp,
                fontWeight = FontWeight.Light,
                modifier = Modifier
                    .align(Alignment.End)
                    .padding(bottom = 22.dp)
            )

            val rows = listOf(
                listOf("C", "±", "%", "÷"),
                listOf("7", "8", "9", "×"),
                listOf("4", "5", "6", "−"),
                listOf("1", "2", "3", "+"),
                listOf("0", ".", "⌫", "=")
            )

            rows.forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    row.forEach { key ->
                        val isOperator = key in listOf("÷", "×", "−", "+", "=")
                        val isFunction = key in listOf("C", "±", "%")
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(64.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(
                                    when {
                                        key == "=" -> Color(0xFFFF8C5A)
                                        isOperator -> Color(0xFF3A4A55)
                                        isFunction -> Color(0xFF2A353D)
                                        else -> Color(0xFF202A31)
                                    }
                                )
                                .clickable {
                                    when (key) {
                                        "C" -> display = "0"
                                        "⌫" -> display = if (display.length > 1) display.dropLast(1) else "0"
                                        "=" -> {
                                            when {
                                                // La calculadora también clasifica: clave maestra
                                                // abre sesión completa, clave señuelo abre espejo.
                                                display.length == SecurityVault.PIN_LENGTH &&
                                                    vault.classifyPin(display) != PinAuthResult.INVALID -> {
                                                    val result = vault.classifyPin(display)
                                                    applyPinAuthResult(vault, result)
                                                    if (result == PinAuthResult.DECOY) {
                                                        GhostPinLauncher.launchGhostApp(context, vault)
                                                    }
                                                    onVaultRequested()
                                                }

                                                display == "0" -> onVaultRequested()
                                                else -> display = "0"
                                            }
                                        }

                                        else -> {
                                            if (display == "0" && key != ".") {
                                                display = key
                                            } else if (display.length < 12) {
                                                display += key
                                            }
                                        }
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                key,
                                color = Color.White,
                                fontSize = 22.sp,
                                fontWeight = if (key == "=") FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }
    }
}
