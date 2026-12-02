package com.lokko.applock

import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.delay

/**
 * Pantalla que se muestra ENCIMA de la app protegida.
 * Es la que aparece en la foto: "App bloqueada · WhatsApp · Liquid Glass noche".
 */
class LockOverlayActivity : FragmentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val vault = SecurityVault(this)
        val bioHelper = BiometricHelper(this)
        val targetPackage = intent.getStringExtra(EXTRA_TARGET_PACKAGE) ?: ""
        val targetLabel = resolveLabel(targetPackage)

        android.util.Log.i("LokkoAccess", "Mostrando bloqueo para: $targetPackage")

        // Si el usuario salió del bloqueo, avisamos al servicio.
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                goHome()
            }
        })

        setContent {
            // La huella queda desactivada si una sesión señuelo la bloqueó (según ajuste).
            val biometricAvailable = vault.isBiometricUsable() && BiometricHelper.isAvailable(this)

            val initialMethod = remember {
                when {
                    vault.primaryMethod() == LockMethod.BIOMETRIC && biometricAvailable -> LockMethod.BIOMETRIC
                    vault.hasPin() -> LockMethod.PIN
                    vault.hasPattern() -> LockMethod.PATTERN
                    else -> LockMethod.PIN
                }
            }

            var method by remember { mutableStateOf(initialMethod) }
            var pin by remember { mutableStateOf("") }
            var patternSignal by remember { mutableIntStateOf(0) }
            var isError by remember { mutableStateOf(false) }
            var message by remember { mutableStateOf<String?>(null) }
            var lockout by remember { mutableIntStateOf(vault.lockoutRemainingSeconds()) }

            fun unlock() {
                vault.clearFailures()
                LockSessionManager.onUnlocked(this@LockOverlayActivity, vault, targetPackage)
                LockSessionManager.overlayShowing = false
                finish()
            }

            LaunchedEffect(lockout) {
                var remaining = lockout
                while (remaining > 0) {
                    delay(1000)
                    remaining -= 1
                    lockout = remaining
                }
            }

            LaunchedEffect(method) {
                if (method == LockMethod.BIOMETRIC) {
                    bioHelper.authenticate(
                        title = "Lokko · $targetLabel",
                        subtitle = "Confirma tu huella para abrir la app",
                        onSuccess = {
                            // La huella siempre abre sesión maestra.
                            applyBiometricAuthSuccess(vault)
                            unlock()
                        },
                        onError = { message = null }
                    )
                }
            }

            LockScreen(
                title = "App bloqueada",
                subtitle = "$targetLabel · Liquid Glass noche",
                method = method,
                pinLength = SecurityVault.PIN_LENGTH,
                pinFilled = pin.length,
                patternResetSignal = patternSignal,
                isError = isError,
                message = message,
                lockedSeconds = lockout,
                biometricAvailable = biometricAvailable,
                onDigit = { digit ->
                    if (lockout > 0) return@LockScreen
                    if (method != LockMethod.PIN) return@LockScreen
                    isError = false
                    message = null
                    if (pin.length < SecurityVault.PIN_LENGTH) {
                        pin += digit
                        if (pin.length == SecurityVault.PIN_LENGTH) {
                            // Clasifica la clave: maestra (sesión completa),
                            // señuelo (modo espejo) o inválida.
                            when (val result = vault.classifyPin(pin)) {
                                PinAuthResult.MASTER -> {
                                    applyPinAuthResult(vault, result)
                                    unlock()
                                }
                                PinAuthResult.DECOY -> {
                                    applyPinAuthResult(vault, result)
                                    val ghost = vault.getDecoyLockedPackages()
                                    if (targetPackage in ghost) {
                                        unlock()
                                    } else {
                                        GhostPinLauncher.launchGhostApp(this@LockOverlayActivity, vault)
                                        LockSessionManager.overlayShowing = false
                                        finish()
                                    }
                                }
                                PinAuthResult.INVALID -> {
                                    pin = ""
                                    isError = true
                                    message = "Clave incorrecta"
                                    val wait = vault.registerFailure()
                                    if (wait > 0) {
                                        lockout = wait
                                        message = "Demasiados intentos"
                                    }
                                }
                            }
                        }
                    }
                },
                onBackspace = { if (pin.isNotEmpty()) pin = pin.dropLast(1) },
                onBiometric = {
                    bioHelper.authenticate(
                        title = "Lokko · $targetLabel",
                        subtitle = "Confirma tu huella",
                        onSuccess = {
                            applyBiometricAuthSuccess(vault)
                            unlock()
                        },
                        onError = { message = "Huella no reconocida" }
                    )
                },
                onPatternComplete = { drawn ->
                    if (lockout > 0) return@LockScreen
                    if (vault.verifyPattern(drawn)) {
                        unlock()
                    } else {
                        patternSignal++
                        isError = true
                        message = "Patrón incorrecto"
                        val wait = vault.registerFailure()
                        if (wait > 0) lockout = wait
                    }
                },
                footer = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (vault.hasPattern() && method != LockMethod.PATTERN) {
                                OverlayChip("Usar patrón") {
                                    method = LockMethod.PATTERN
                                    isError = false
                                    message = null
                                }
                            }
                            if (vault.hasPin() && method != LockMethod.PIN) {
                                OverlayChip("Usar clave") {
                                    method = LockMethod.PIN
                                    pin = ""
                                    isError = false
                                    message = null
                                }
                            }
                            if (biometricAvailable) {
                                OverlayChip("Huella") {
                                    method = LockMethod.BIOMETRIC
                                    isError = false
                                    message = null
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Volver al inicio",
                            color = Color(0xFFC9B9AD),
                            fontSize = 12.sp,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .clickable { goHome() }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            )
        }
    }

    override fun onStop() {
        super.onStop()
        // Si la pantalla de bloqueo deja de ser visible (Home, cambio de app…)
        // liberamos el flag para no bloquear futuros intentos.
        LockSessionManager.overlayShowing = false
    }

    private fun goHome() {
        LockSessionManager.overlayShowing = false
        val home = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        runCatching { startActivity(home) }
        finish()
    }

    private fun resolveLabel(pkg: String): String {
        if (pkg.isBlank()) return "Aplicación"
        return runCatching {
            val pm = packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getApplicationInfo(pkg, 0)
            }
            pm.getApplicationLabel(info).toString()
        }.getOrDefault("Aplicación")
    }

    companion object {
        const val EXTRA_TARGET_PACKAGE = "TARGET_PACKAGE"
    }
}

@Composable
private fun OverlayChip(text: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(Color(0x22FFFFFF))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(text, color = Color(0xFFD9C3B2), fontSize = 11.sp)
    }
}
