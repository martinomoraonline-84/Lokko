package com.lokko.applock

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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.KeyboardOptions
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Pantalla de desbloqueo de la propia bóveda Lokko.
 * Usa el mismo panel oscuro "Liquid Glass noche" que el bloqueo de apps.
 */
@Composable
fun AppGate(
    vault: SecurityVault,
    bioHelper: BiometricHelper?,
    onUnlocked: () -> Unit
) {
    val context = LocalContext.current
    val initial = remember {
        when {
            vault.primaryMethod() == LockMethod.BIOMETRIC &&
                vault.isBiometricUsable() && BiometricHelper.isAvailable(context) -> LockMethod.BIOMETRIC

            vault.hasPin() -> LockMethod.PIN
            vault.hasPattern() -> LockMethod.PATTERN
            else -> LockMethod.PIN
        }
    }

    var method by remember { mutableStateOf(initial) }
    var pin by remember { mutableStateOf("") }
    var patternSignal by remember { mutableIntStateOf(0) }
    var isError by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var lockout by remember { mutableIntStateOf(vault.lockoutRemainingSeconds()) }
    var showRecovery by remember { mutableStateOf(false) }

    // La huella queda desactivada si una sesión señuelo la bloqueó (según ajuste).
    val biometricAvailable = vault.isBiometricUsable() && BiometricHelper.isAvailable(context)

    LaunchedEffect(lockout) {
        var remaining = lockout
        while (remaining > 0) {
            delay(1000)
            remaining -= 1
            lockout = remaining
        }
    }

    LaunchedEffect(method) {
        if (method == LockMethod.BIOMETRIC && bioHelper != null) {
            bioHelper.authenticate(
                title = "Lokko · bóveda protegida",
                subtitle = "Confirma tu huella para entrar",
                onSuccess = {
                    // La huella siempre abre sesión maestra.
                    applyBiometricAuthSuccess(vault)
                    vault.clearFailures()
                    onUnlocked()
                },
                onError = { message = null }
            )
        }
    }

    fun registerFailure() {
        val wait = vault.registerFailure()
        isError = true
        message = if (wait > 0) "Demasiados intentos. Espera un momento." else "Clave incorrecta"
        if (wait > 0) lockout = wait
    }

    fun tryPin(value: String) {
        if (lockout > 0) return
        // Clasifica la clave: maestra (sesión completa), señuelo (modo espejo)
        // o inválida. No hay ningún indicador visual de cuál se usó.
        when (val result = vault.classifyPin(value)) {
            PinAuthResult.MASTER, PinAuthResult.DECOY -> {
                applyPinAuthResult(vault, result)
                vault.clearFailures()
                onUnlocked()
            }
            PinAuthResult.INVALID -> {
                pin = ""
                registerFailure()
            }
        }
    }

    if (showRecovery) {
        RecoveryScreen(vault, onDismiss = { showRecovery = false }, onRecovered = onUnlocked)
        return
    }

    LockScreen(
        title = "Bóveda Lokko",
        subtitle = when (method) {
            LockMethod.PIN -> "Introduce tu clave de 6 números"
            LockMethod.PATTERN -> "Dibuja tu patrón de desbloqueo"
            LockMethod.BIOMETRIC -> "Usa tu huella del teléfono"
        },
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
                if (pin.length == SecurityVault.PIN_LENGTH) tryPin(pin)
            }
        },
        onBackspace = {
            if (pin.isNotEmpty()) pin = pin.dropLast(1)
        },
        onBiometric = {
            bioHelper?.authenticate(
                title = "Lokko · bóveda protegida",
                subtitle = "Confirma tu huella",
                onSuccess = {
                    applyBiometricAuthSuccess(vault)
                    vault.clearFailures()
                    onUnlocked()
                },
                onError = { message = "Huella no reconocida" }
            )
        },
        onPatternComplete = { drawn ->
            if (lockout > 0) return@LockScreen
            if (vault.verifyPattern(drawn)) {
                vault.clearFailures()
                onUnlocked()
            } else {
                patternSignal++
                registerFailure()
            }
        },
        footer = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (vault.hasPattern() && method != LockMethod.PATTERN) {
                        FooterChip("Usar patrón") {
                            method = LockMethod.PATTERN
                            isError = false
                            message = null
                        }
                    }
                    if (vault.hasPin() && method != LockMethod.PIN) {
                        FooterChip("Usar clave") {
                            method = LockMethod.PIN
                            pin = ""
                            isError = false
                            message = null
                        }
                    }
                    if (biometricAvailable) {
                        FooterChip("Huella") {
                            method = LockMethod.BIOMETRIC
                            isError = false
                            message = null
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "¿Olvidaste tu clave?",
                    color = Color(0xFFC9B9AD),
                    fontSize = 12.sp,
                    modifier = Modifier
                        .clickable { showRecovery = true }
                        .padding(6.dp)
                )
            }
        }
    )
}

@Composable
private fun FooterChip(text: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(Color(0x22FFFFFF))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(text, color = Color(0xFFD9C3B2), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}

/**
 * Recuperación: 2 preguntas de seguridad + código enviado al correo → nueva clave.
 */
@Composable
fun RecoveryScreen(
    vault: SecurityVault,
    onDismiss: () -> Unit,
    onRecovered: () -> Unit
) {
    val palette = lokkoPalette(true)
    var step by remember { mutableIntStateOf(0) }
    val answers = remember { mutableStateListOf("", "") }
    var code by remember { mutableStateOf("") }
    var codeSent by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var newPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var pinStage by remember { mutableIntStateOf(0) }
    var sending by remember { mutableStateOf(false) }
    var verifying by remember { mutableStateOf(false) }
    var firebaseMailSent by remember { mutableStateOf(false) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val isBackend = RecoveryMailer.isBackendConfigured()

    LokkoBackground(palette = palette) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AnimatedCrocLogo(modifier = Modifier.size(78.dp))
            Spacer(Modifier.height(10.dp))
            Text("Recuperar acceso", color = palette.textPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(
                "2 preguntas + correo de recuperación",
                color = palette.textSecondary,
                fontSize = 12.sp
            )
            Spacer(Modifier.height(16.dp))

            LiquidGlassCard(palette = palette, modifier = Modifier.fillMaxWidth(), strong = true) {
                if (step == 0) {
                    val questions = vault.getQuestions()
                    if (questions.size < SecurityVault.QUESTIONS_COUNT) {
                        Text(
                            "No hay preguntas configuradas. Restablece Lokko desde Ajustes de Android.",
                            color = palette.danger,
                            fontSize = 12.sp
                        )
                    } else {
                        questions.forEachIndexed { index, question ->
                            Text(question.question, color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(6.dp))
                            OutlinedTextField(
                                value = answers[index],
                                onValueChange = { answers[index] = it },
                                placeholder = { Text("Respuesta", color = palette.textSecondary, fontSize = 12.sp) },
                                singleLine = true,
                                shape = RoundedCornerShape(13.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = palette.textPrimary,
                                    unfocusedTextColor = palette.textPrimary,
                                    focusedBorderColor = palette.accent,
                                    unfocusedBorderColor = palette.divider,
                                    cursorColor = palette.accent
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(10.dp))
                        }

                        Text(
                            "Correo: ${vault.getRecoveryEmail().ifBlank { "sin configurar" }}",
                            color = palette.textSecondary,
                            fontSize = 11.sp
                        )
                        Spacer(Modifier.height(8.dp))

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (sending) palette.accent.copy(alpha = 0.5f) else palette.accent)
                                    .clickable(enabled = !sending) {
                                        sending = true
                                        error = null
                                        scope.launch {
                                            val firebaseEmail = FirebaseAccount.currentUser()
                                                ?.takeIf { !it.isAnonymous && !it.email.isNullOrBlank() }
                                                ?.email
                                                ?.trim()
                                                ?.lowercase()
                                                .orEmpty()
                                            if (firebaseEmail.isNotBlank()) {
                                                val verify = FirebaseAccount.sendEmailVerification()
                                                val reset = FirebaseAccount.sendPasswordReset(firebaseEmail)
                                                sending = false
                                                if (verify.isSuccess || reset.isSuccess) {
                                                    codeSent = true
                                                    firebaseMailSent = true
                                                    vault.setRecoveryEmail(firebaseEmail)
                                                } else {
                                                    error = listOfNotNull(
                                                        verify.exceptionOrNull()?.let { FirebaseAccount.friendlyError(it) },
                                                        reset.exceptionOrNull()?.let { FirebaseAccount.friendlyError(it) }
                                                    ).joinToString(" · ").ifBlank { "Firebase rechazó el envío" }
                                                }
                                            } else if (isBackend) {
                                                val result = RecoveryMailer.sendCode(vault.getRecoveryEmail())
                                                sending = false
                                                if (result.ok) {
                                                    codeSent = true
                                                    code = ""
                                                } else {
                                                    error = result.message ?: "No se pudo enviar el código"
                                                }
                                            } else {
                                                val generated = vault.generateEmailCode()
                                                RecoveryMailer.showLocalDelivery(vault.getRecoveryEmail(), generated)
                                                sending = false
                                                codeSent = true
                                                error = null
                                            }
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    when {
                                        sending -> "Enviando…"
                                        codeSent -> "Reenviar código"
                                        else -> "Enviar código"
                                    },
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        if (codeSent) {
                            Spacer(Modifier.height(10.dp))
                            if (firebaseMailSent) {
                                Text(
                                    "Firebase ha aceptado el envío a ${vault.getRecoveryEmail()}. Revisa bandeja y spam, abre el enlace y pulsa Verificar.",
                                    color = palette.success,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            } else if (isBackend) {
                                Text(
                                    "Código enviado a ${vault.getRecoveryEmail()}. Revisa la bandeja de entrada y el spam.",
                                    color = palette.success,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            } else {
                                Text(
                                    "MODO PRUEBA · el código se muestra abajo (sin servidor de correo).",
                                    color = palette.accent,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(Modifier.height(6.dp))
                                RecoveryMailPreview(
                                    palette = palette,
                                    email = vault.getRecoveryEmail(),
                                    code = RecoveryMailer.lastGeneratedCode
                                )
                            }
                            if (!firebaseMailSent) {
                                Spacer(Modifier.height(8.dp))
                                OutlinedTextField(
                                    value = code,
                                    onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) code = it },
                                    placeholder = { Text("Código de 6 dígitos", color = palette.textSecondary, fontSize = 12.sp) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    shape = RoundedCornerShape(13.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedTextColor = palette.textPrimary,
                                        unfocusedTextColor = palette.textPrimary,
                                        focusedBorderColor = palette.accent,
                                        unfocusedBorderColor = palette.divider,
                                        cursorColor = palette.accent
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }

                        if (error != null) {
                            Spacer(Modifier.height(8.dp))
                            Text(error!!, color = palette.danger, fontSize = 11.sp)
                        }

                        Spacer(Modifier.height(12.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(palette.accent)
                                .clickable(enabled = !verifying) {
                                    verifying = true
                                    error = null
                                    scope.launch {
                                        val answersOk = vault.verifyAnswers(answers.toList())
                                        if (!answersOk) {
                                            verifying = false
                                            error = "Las respuestas no coinciden"
                                            return@launch
                                        }
                                        val codeOk = when {
                                            firebaseMailSent -> FirebaseAccount.reloadAndIsVerified() ||
                                                FirebaseAccount.isEmailVerified()
                                            isBackend -> RecoveryMailer.verifyCode(vault.getRecoveryEmail(), code).ok
                                            else -> vault.verifyEmailCode(code)
                                        }
                                        verifying = false
                                        if (codeOk) {
                                            error = null
                                            step = 1
                                        } else {
                                            error = "Código incorrecto o caducado"
                                        }
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Verificar", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }
                } else {
                    Text(
                        if (pinStage == 0) "Nueva clave de 6 números" else "Repite la clave",
                        color = palette.textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(10.dp))
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                        PinDots(
                            count = 6,
                            filled = if (pinStage == 0) newPin.length else confirmPin.length,
                            onColor = palette.accent,
                            offColor = palette.divider
                        )
                        Spacer(Modifier.height(12.dp))
                        NumericKeypad(
                            onDigit = { digit ->
                                if (pinStage == 0) { if (newPin.length < 6) newPin += digit }
                                else { if (confirmPin.length < 6) confirmPin += digit }
                            },
                            onBackspace = {
                                if (pinStage == 0) { if (newPin.isNotEmpty()) newPin = newPin.dropLast(1) }
                                else { if (confirmPin.isNotEmpty()) confirmPin = confirmPin.dropLast(1) }
                            },
                            onFingerprint = null,
                            keyBg = palette.glassFillStrong,
                            keyText = palette.textPrimary,
                            keyBorder = palette.divider,
                            keySize = 60.dp,
                            horizontalSpacing = 10.dp,
                            verticalSpacing = 9.dp
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.accent)
                            .clickable {
                                if (pinStage == 0) {
                                    if (newPin.length == 6) pinStage = 1 else error = "Faltan números"
                                } else {
                                    if (confirmPin == newPin) {
                                        vault.savePin(newPin)
                                        vault.setPrimaryMethod(LockMethod.PIN)
                                        vault.clearFailures()
                                        onRecovered()
                                    } else {
                                        error = "Las claves no coinciden"
                                        confirmPin = ""
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            if (pinStage == 0) "Siguiente" else "Guardar y entrar",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                    if (error != null) {
                        Spacer(Modifier.height(8.dp))
                        Text(error!!, color = palette.danger, fontSize = 11.sp)
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Text(
                "Volver",
                color = palette.textSecondary,
                fontSize = 13.sp,
                modifier = Modifier
                    .clickable { onDismiss() }
                    .padding(8.dp)
            )
        }
    }
}
