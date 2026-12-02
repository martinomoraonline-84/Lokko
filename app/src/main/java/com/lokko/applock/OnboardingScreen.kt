package com.lokko.applock

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.KeyboardOptions
import kotlinx.coroutines.launch

/**
 * Asistente de configuración de Lokko.
 *
 * Orden: nivel de seguridad -> clave/patrón (2 veces) -> huella (opcional)
 *        -> 2 preguntas de seguridad -> correo con código de confirmación -> listo.
 */
@Composable
fun OnboardingScreen(
    vault: SecurityVault,
    palette: LokkoPalette,
    onFinished: () -> Unit
) {
    var primary by remember { mutableStateOf(LockMethod.PIN) }
    var backup by remember { mutableStateOf(LockMethod.PIN) }
    var stepIndex by remember { mutableIntStateOf(0) }

    val steps = remember(primary, backup) { buildSteps(primary, backup) }
    val step = steps[stepIndex.coerceIn(0, steps.lastIndex)]

    var pin by remember { mutableStateOf("") }
    var pinConfirm by remember { mutableStateOf("") }
    var pinStage by remember { mutableIntStateOf(0) } // 0 = crear, 1 = confirmar
    var pinError by remember { mutableStateOf<String?>(null) }

    var pattern by remember { mutableStateOf<List<Int>>(emptyList()) }
    var patternConfirm by remember { mutableStateOf<List<Int>>(emptyList()) }
    var patternStage by remember { mutableIntStateOf(0) }
    var patternReset by remember { mutableIntStateOf(0) }
    var patternError by remember { mutableStateOf<String?>(null) }

    var biometricEnabled by remember { mutableStateOf(false) }

    val questions = remember { mutableStateListOf("", "") }
    val answers = remember { mutableStateListOf("", "") }
    var customQuestionSlot by remember { mutableIntStateOf(-1) }
    val customQuestion = remember { mutableStateOf("") }

    var email by remember { mutableStateOf("") }
    var emailCodeSent by remember { mutableStateOf(false) }
    var emailCode by remember { mutableStateOf("") }
    var emailVerified by remember { mutableStateOf(false) }
    var emailError by remember { mutableStateOf<String?>(null) }
    var emailSending by remember { mutableStateOf(false) }
    var emailVerifying by remember { mutableStateOf(false) }
    val emailScope = androidx.compose.runtime.rememberCoroutineScope()

    val context = androidx.compose.ui.platform.LocalContext.current
    val activity = context as? androidx.fragment.app.FragmentActivity
    val bioHelper = remember { activity?.let { BiometricHelper(it) } }
    // Si hay sesión Firebase con email, usamos su verificación REAL en vez del código local.
    val firebaseEmailUser = remember {
        FirebaseAccount.currentUser()?.takeIf { !it.isAnonymous && !it.email.isNullOrBlank() }
    }

    fun goNext() {
        if (stepIndex < steps.lastIndex) stepIndex++
    }

    fun goBack() {
        if (stepIndex > 0) stepIndex--
    }

    LokkoBackground(palette = palette) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 18.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Cabecera con progreso
            StepHeader(
                palette = palette,
                stepIndex = stepIndex,
                total = steps.size,
                onBack = if (stepIndex > 0 && step != "done") ::goBack else null
            )

            Spacer(Modifier.height(14.dp))

            when (step) {
                "welcome" -> WelcomeStep(
                    palette = palette,
                    primary = primary,
                    onPrimaryChange = { primary = it },
                    backup = backup,
                    onBackupChange = { backup = it; },
                    onContinue = ::goNext
                )

                "pin" -> PinStep(
                    palette = palette,
                    pin = pin,
                    onPinChange = { pin = it },
                    title = "Crea tu clave de 6 números",
                    subtitle = "La usarás para abrir Lokko y las apps protegidas.",
                    onContinue = { goNext() }
                )

                "pin2" -> PinStep(
                    palette = palette,
                    pin = pinConfirm,
                    onPinChange = {
                        pinConfirm = it
                        pinError = null
                    },
                    title = "Repite la clave",
                    subtitle = "Confírmala para guardarla (se pide 2 veces).",
                    error = pinError,
                    buttonText = "Guardar clave",
                    onContinue = {
                        if (pinConfirm == pin) {
                            vault.savePin(pin)
                            goNext()
                        } else {
                            pinError = "Las claves no coinciden. Inténtalo otra vez."
                            pin = ""
                            pinConfirm = ""
                            stepIndex = steps.indexOf("pin").coerceAtLeast(0)
                        }
                    }
                )

                "pattern" -> PatternStep(
                    palette = palette,
                    title = "Dibuja tu patrón",
                    subtitle = "Une al menos 4 puntos. Lo pediremos dos veces.",
                    resetSignal = patternReset,
                    error = patternError,
                    onComplete = {
                        pattern = it
                        goNext()
                    }
                )

                "pattern2" -> PatternStep(
                    palette = palette,
                    title = "Repite el patrón",
                    subtitle = "El patrón se guarda como desbloqueo de Lokko.",
                    resetSignal = patternReset,
                    error = patternError,
                    onComplete = { drawn ->
                        if (drawn == pattern) {
                            vault.savePattern(pattern)
                            goNext()
                        } else {
                            patternError = "Los patrones no coinciden."
                            pattern = emptyList()
                            patternReset++
                            stepIndex = steps.indexOf("pattern").coerceAtLeast(0)
                        }
                    }
                )

                "biometric" -> BiometricStep(
                    palette = palette,
                    biometricAvailable = biometricEnabled || BiometricHelper.isAvailable(context),
                    enabled = biometricEnabled || primary == LockMethod.BIOMETRIC,
                    onToggle = { biometricEnabled = it },
                    onTest = {
                        bioHelper?.authenticate(
                            title = "Prueba tu huella",
                            subtitle = "Si funciona, quedará activada como desbloqueo.",
                            onSuccess = { biometricEnabled = true },
                            onError = {}
                        )
                    },
                    onContinue = {
                        vault.biometricEnabled = biometricEnabled || primary == LockMethod.BIOMETRIC
                        goNext()
                    },
                    isPrimary = primary == LockMethod.BIOMETRIC
                )

                "questions" -> QuestionsStep(
                    palette = palette,
                    questions = questions,
                    answers = answers,
                    customSlot = customQuestionSlot,
                    customQuestion = customQuestion.value,
                    onCustomSlot = { customQuestionSlot = it },
                    onCustomQuestion = { customQuestion.value = it },
                    onPickSuggestion = { slot, text ->
                        questions[slot] = text
                        customQuestionSlot = -1
                    },
                    onContinue = {
                        vault.saveQuestions(
                            listOf(
                                questions[0] to answers[0],
                                questions[1] to answers[1]
                            )
                        )
                        goNext()
                    }
                )

                "email" -> EmailStep(
                    palette = palette,
                    email = email,
                    onEmailChange = {
                        email = it
                        emailError = null
                        emailVerified = false
                        emailCodeSent = false
                    },
                    code = emailCode,
                    onCodeChange = { emailCode = it; emailError = null },
                    codeSent = emailCodeSent,
                    verified = emailVerified,
                    error = emailError,
                    sending = emailSending,
                    verifying = emailVerifying,
                    isBackend = RecoveryMailer.isBackendConfigured(),
                    firebaseMode = firebaseEmailUser != null,
                    firebaseEmail = firebaseEmailUser?.email ?: "",
                    onSendCode = {
                        if (firebaseEmailUser != null) {
                            // CORREO REAL: Firebase envía el enlace de verificación.
                            emailSending = true
                            emailError = null
                            emailScope.launch {
                                val r = FirebaseAccount.sendEmailVerification()
                                emailSending = false
                                if (r.isSuccess) {
                                    emailCodeSent = true
                                    emailError = null
                                } else {
                                    emailError = r.exceptionOrNull()?.let { FirebaseAccount.friendlyError(it) }
                                        ?: "No se pudo enviar el correo de verificación"
                                }
                            }
                        } else if (!EmailUtils.isValid(email)) {
                            emailError = EmailUtils.friendlyError(email)
                        } else {
                            emailSending = true
                            emailError = null
                            emailScope.launch {
                                if (RecoveryMailer.isBackendConfigured()) {
                                    val result = RecoveryMailer.sendCode(email)
                                    emailSending = false
                                    if (result.ok) {
                                        vault.setRecoveryEmail(email)
                                        vault.emailVerified = false
                                        emailCodeSent = true
                                        emailCode = ""
                                    } else {
                                        emailError = result.message ?: "No se pudo enviar el código."
                                    }
                                } else {
                                    vault.setRecoveryEmail(email)
                                    val generated = vault.generateEmailCode()
                                    RecoveryMailer.showLocalDelivery(email, generated)
                                    emailSending = false
                                    emailCodeSent = true
                                    emailError = null
                                }
                            }
                        }
                    },
                    onVerifyCode = {
                        emailVerifying = true
                        emailError = null
                        emailScope.launch {
                            if (firebaseEmailUser != null) {
                                // Comprueba si ya verificó el correo (link real de Firebase).
                                val ok = FirebaseAccount.reloadAndIsVerified()
                                emailVerifying = false
                                if (ok) {
                                    emailVerified = true
                                    vault.setRecoveryEmail(firebaseEmailUser.email ?: "")
                                    vault.emailVerified = true
                                    emailError = null
                                } else {
                                    emailError = "Aún no has verificado el correo. Abre el enlace que te enviamos."
                                }
                            } else if (RecoveryMailer.isBackendConfigured()) {
                                val result = RecoveryMailer.verifyCode(email, emailCode)
                                emailVerifying = false
                                if (result.ok) {
                                    emailVerified = true
                                    vault.emailVerified = true
                                } else {
                                    emailError = result.message ?: "Código incorrecto o caducado."
                                }
                            } else {
                                val ok = vault.verifyEmailCode(emailCode)
                                emailVerifying = false
                                if (ok) {
                                    emailVerified = true
                                    emailError = null
                                } else {
                                    emailError = "Código incorrecto o caducado."
                                }
                            }
                        }
                    },
                    onContinue = { goNext() }
                )

                "done" -> DoneStep(
                    palette = palette,
                    primary = primary,
                    backup = backup,
                    emailVerified = emailVerified,
                    onFinish = {
                        vault.setPrimaryMethod(if (primary == LockMethod.BIOMETRIC) backup else primary)
                        vault.emailVerified = emailVerified
                        vault.onboarded = true
                        onFinished()
                    }
                )
            }
        }
    }
}

/** Construye la secuencia de pasos según el nivel de seguridad elegido. */
private fun buildSteps(primary: LockMethod, backup: LockMethod): List<String> {
    val list = mutableListOf("welcome")
    when (primary) {
        LockMethod.PIN -> {
            list += "pin"; list += "pin2"; list += "biometric"
        }

        LockMethod.PATTERN -> {
            list += "pattern"; list += "pattern2"; list += "biometric"
        }

        LockMethod.BIOMETRIC -> {
            list += "biometric"
            when (backup) {
                LockMethod.PATTERN -> { list += "pattern"; list += "pattern2" }
                else -> { list += "pin"; list += "pin2" }
            }
        }
    }
    list += "questions"
    list += "email"
    list += "done"
    return list
}

private fun isValidEmail(value: String): Boolean =
    value.trim().matches(Regex("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$"))

// =====================================================================
//  Cabecera de progreso
// =====================================================================

@Composable
private fun StepHeader(palette: LokkoPalette, stepIndex: Int, total: Int, onBack: (() -> Unit)?) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (onBack != null) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(palette.glassFill)
                        .border(1.dp, palette.divider, CircleShape)
                        .clickable { onBack() },
                    contentAlignment = Alignment.Center
                ) {
                    Text("‹", color = palette.textPrimary, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                }
            } else {
                Spacer(Modifier.size(38.dp))
            }

            Spacer(Modifier.width(10.dp))
            AnimatedCrocLogo(modifier = Modifier.size(52.dp))
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("Lokko", color = palette.textPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text("Configuración guiada", color = palette.textSecondary, fontSize = 12.sp)
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(total) { i ->
                Box(
                    modifier = Modifier
                        .height(5.dp)
                        .width(if (i == stepIndex) 26.dp else 12.dp)
                        .clip(RoundedCornerShape(50))
                        .background(if (i <= stepIndex) palette.accent else palette.divider)
                )
            }
        }
    }
}

@Composable
private fun StepCard(
    palette: LokkoPalette,
    title: String,
    subtitle: String?,
    content: @Composable ColumnScope.() -> Unit
) {
    LiquidGlassCard(palette = palette, modifier = Modifier.fillMaxWidth(), strong = true) {
        Text(title, color = palette.textPrimary, fontSize = 19.sp, fontWeight = FontWeight.Bold)
        if (subtitle != null) {
            Spacer(Modifier.height(4.dp))
            Text(subtitle, color = palette.textSecondary, fontSize = 13.sp)
        }
        Spacer(Modifier.height(14.dp))
        content()
    }
}

@Composable
private fun PrimaryButton(
    text: String,
    palette: LokkoPalette,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(if (enabled) palette.accent else palette.accent.copy(alpha = 0.35f))
            .clickable(enabled = enabled) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
    }
}

// =====================================================================
//  Paso 1: método de seguridad
// =====================================================================

@Composable
private fun WelcomeStep(
    palette: LokkoPalette,
    primary: LockMethod,
    onPrimaryChange: (LockMethod) -> Unit,
    backup: LockMethod,
    onBackupChange: (LockMethod) -> Unit,
    onContinue: () -> Unit
) {
    LiquidGlassCard(palette = palette, modifier = Modifier.fillMaxWidth(), strong = true) {
        Text(
            "Elige tu nivel de seguridad",
            color = palette.textPrimary,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "Lokko admite 3 formas de desbloqueo. Puedes cambiarlas luego desde la pestaña Bloqueo.",
            color = palette.textSecondary,
            fontSize = 13.sp
        )
        Spacer(Modifier.height(14.dp))

        LockMethod.entries.forEach { method ->
            MethodCard(
                method = method,
                selected = primary == method,
                palette = palette,
                onClick = { onPrimaryChange(method) }
            )
            Spacer(Modifier.height(9.dp))
        }

        if (primary == LockMethod.BIOMETRIC) {
            Spacer(Modifier.height(4.dp))
            Text(
                "La huella necesita una clave de respaldo. Elige cuál:",
                color = palette.textPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(LockMethod.PIN, LockMethod.PATTERN).forEach { option ->
                    val selected = backup == option
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (selected) palette.accent else palette.glassFill)
                            .border(
                                1.dp,
                                if (selected) Color.Transparent else palette.divider,
                                RoundedCornerShape(14.dp)
                            )
                            .clickable { onBackupChange(option) }
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            if (option == LockMethod.PIN) "Clave de 6" else "Patrón",
                            color = if (selected) Color.White else palette.textPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(18.dp))
        PrimaryButton("Continuar", palette, onClick = onContinue)
    }
}

@Composable
private fun MethodCard(
    method: LockMethod,
    selected: Boolean,
    palette: LokkoPalette,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(if (selected) palette.accentSoft else palette.glassFill)
            .border(
                width = if (selected) 1.6.dp else 1.dp,
                color = if (selected) palette.accent else palette.divider,
                shape = RoundedCornerShape(18.dp)
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        MethodGlyph(method = method, palette = palette, selected = selected)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(method.label, color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text(method.subtitle, color = palette.textSecondary, fontSize = 12.sp)
        }
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .border(2.dp, if (selected) palette.accent else palette.textSecondary, CircleShape)
                .padding(4.dp)
        ) {
            if (selected) {
                Box(modifier = Modifier.fillMaxSize().clip(CircleShape).background(palette.accent))
            }
        }
    }
}

@Composable
private fun MethodGlyph(method: LockMethod, palette: LokkoPalette, selected: Boolean) {
    val bg = if (selected) palette.accent else palette.glassFillStrong
    Box(
        modifier = Modifier
            .size(42.dp)
            .clip(RoundedCornerShape(13.dp))
            .background(bg),
        contentAlignment = Alignment.Center
    ) {
        when (method) {
            LockMethod.PIN -> Text(
                "••••",
                color = if (selected) Color.White else palette.textPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )

            LockMethod.PATTERN -> CanvasDotTriangle(selected)
            LockMethod.BIOMETRIC -> Text(
                "☝",
                color = if (selected) Color.White else palette.textPrimary,
                fontSize = 18.sp
            )
        }
    }
}

@Composable
private fun CanvasDotTriangle(selected: Boolean) {
    androidx.compose.foundation.Canvas(modifier = Modifier.size(22.dp)) {
        val r = size.minDimension * 0.11f
        val centers = listOf(
            Offset(size.width * 0.2f, size.height * 0.2f),
            Offset(size.width * 0.8f, size.height * 0.2f),
            Offset(size.width * 0.5f, size.height * 0.55f),
            Offset(size.width * 0.2f, size.height * 0.85f),
            Offset(size.width * 0.8f, size.height * 0.85f)
        )
        val color = if (selected) Color.White else Color(0xFF8C624C)
        drawLine(color, centers[0], centers[1], strokeWidth = 2.4f, cap = StrokeCap.Round)
        drawLine(color, centers[1], centers[2], strokeWidth = 2.4f, cap = StrokeCap.Round)
        drawLine(color, centers[2], centers[3], strokeWidth = 2.4f, cap = StrokeCap.Round)
        centers.forEach { drawCircle(color, r, it) }
    }
}

// =====================================================================
//  Paso PIN
// =====================================================================

@Composable
private fun PinStep(
    palette: LokkoPalette,
    pin: String,
    onPinChange: (String) -> Unit,
    title: String,
    subtitle: String,
    error: String? = null,
    buttonText: String = "Continuar",
    onContinue: () -> Unit
) {
    StepCard(palette = palette, title = title, subtitle = subtitle) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            PinDots(
                count = SecurityVault.PIN_LENGTH,
                filled = pin.length,
                onColor = palette.accent,
                offColor = palette.divider,
                isError = error != null
            )
            Spacer(Modifier.height(18.dp))
            NumericKeypad(
                onDigit = { if (pin.length < SecurityVault.PIN_LENGTH) onPinChange(pin + it) },
                onBackspace = { if (pin.isNotEmpty()) onPinChange(pin.dropLast(1)) },
                onFingerprint = null,
                keyBg = palette.glassFillStrong,
                keyText = palette.textPrimary,
                keyBorder = palette.divider,
                keySize = 70.dp
            )
            if (error != null) {
                Spacer(Modifier.height(10.dp))
                Text(error, color = palette.danger, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(16.dp))
            PrimaryButton(
                buttonText,
                palette,
                enabled = pin.length == SecurityVault.PIN_LENGTH,
                onClick = onContinue
            )
        }
    }
}

// =====================================================================
//  Paso patrón
// =====================================================================

@Composable
private fun PatternStep(
    palette: LokkoPalette,
    title: String,
    subtitle: String,
    resetSignal: Int,
    error: String?,
    onComplete: (List<Int>) -> Unit
) {
    StepCard(palette = palette, title = title, subtitle = subtitle) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.78f)
                    .clip(RoundedCornerShape(24.dp))
                    .background(palette.glassFill)
                    .border(1.dp, palette.divider, RoundedCornerShape(24.dp))
                    .padding(10.dp)
            ) {
                PatternGrid(
                    modifier = Modifier.fillMaxWidth(),
                    activeColor = palette.accent,
                    inactiveColor = palette.textSecondary.copy(alpha = 0.45f),
                    lineColor = palette.accent,
                    error = error != null,
                    resetSignal = resetSignal,
                    onComplete = onComplete
                )
            }
            if (error != null) {
                Spacer(Modifier.height(10.dp))
                Text(error, color = palette.danger, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "Suelta el dedo para validar",
                color = palette.textSecondary,
                fontSize = 11.sp
            )
        }
    }
}

// =====================================================================
//  Paso huella
// =====================================================================

@Composable
private fun BiometricStep(
    palette: LokkoPalette,
    biometricAvailable: Boolean,
    enabled: Boolean,
    isPrimary: Boolean,
    onToggle: (Boolean) -> Unit,
    onTest: () -> Unit,
    onContinue: () -> Unit
) {
    StepCard(
        palette = palette,
        title = if (isPrimary) "Huella del teléfono" else "¿Añadir huella también?",
        subtitle = if (biometricAvailable) {
            "Lokko usa la huella registrada en Android; no guarda tu huella."
        } else {
            "Este teléfono no tiene huellas registradas. Puedes activarla después en Ajustes de Android → Seguridad → Huella."
        }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(palette.glassFill)
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("☝", fontSize = 22.sp)
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    if (enabled) "Huella activada" else "Huella desactivada",
                    color = palette.textPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
                Text(
                    BiometricHelper.statusLabel(androidx.compose.ui.platform.LocalContext.current),
                    color = palette.textSecondary,
                    fontSize = 12.sp
                )
            }
            LokkoSwitch(
                checked = enabled,
                onCheckedChange = { onToggle(it) },
                palette = palette
            )
        }

        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.glassFill)
                    .border(1.dp, palette.divider, RoundedCornerShape(14.dp))
                    .clickable { onTest() },
                contentAlignment = Alignment.Center
            ) {
                Text("Probar huella", color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        Spacer(Modifier.height(18.dp))
        PrimaryButton("Continuar", palette, onClick = onContinue)
    }
}

// =====================================================================
//  Paso preguntas de seguridad (2, elegidas o propias)
// =====================================================================

@Composable
private fun QuestionsStep(
    palette: LokkoPalette,
    questions: MutableList<String>,
    answers: MutableList<String>,
    customSlot: Int,
    customQuestion: String,
    onCustomSlot: (Int) -> Unit,
    onCustomQuestion: (String) -> Unit,
    onPickSuggestion: (Int, String) -> Unit,
    onContinue: () -> Unit
) {
    val valid = questions.all { it.isNotBlank() } &&
        answers.all { it.trim().length >= 2 } &&
        questions[0].trim().lowercase() != questions[1].trim().lowercase()

    LiquidGlassCard(palette = palette, modifier = Modifier.fillMaxWidth(), strong = true) {
        Text("2 preguntas de seguridad", color = palette.textPrimary, fontSize = 19.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text(
            "Las usarás para recuperar el acceso junto al correo. Elige una sugerencia o escribe la tuya.",
            color = palette.textSecondary,
            fontSize = 13.sp
        )
        Spacer(Modifier.height(14.dp))

        repeat(2) { slot ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(palette.glassFill)
                    .border(1.dp, palette.divider, RoundedCornerShape(18.dp))
                    .padding(14.dp)
            ) {
                Text(
                    "Pregunta ${slot + 1}",
                    color = palette.accent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(8.dp))

                // Sugerencias
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SecurityVault.SUGGESTED_QUESTIONS.forEach { suggestion ->
                        val selected = questions[slot] == suggestion
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (selected) palette.accent else palette.glassFillStrong)
                                .border(
                                    1.dp,
                                    if (selected) Color.Transparent else palette.divider,
                                    RoundedCornerShape(50)
                                )
                                .clickable { onPickSuggestion(slot, suggestion) }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                suggestion,
                                color = if (selected) Color.White else palette.textSecondary,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))
                val custom = customSlot == slot
                if (custom) {
                    LokkoTextField(
                        value = customQuestion,
                        onValueChange = onCustomQuestion,
                        placeholder = "Escribe tu propia pregunta",
                        palette = palette
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(palette.accent)
                                .clickable {
                                    if (customQuestion.trim().length >= 4) {
                                        questions[slot] = customQuestion.trim()
                                        onCustomSlot(-1)
                                    }
                                }
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Text("Usar esta", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(palette.glassFill)
                                .clickable { onCustomSlot(-1) }
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Text("Cancelar", color = palette.textPrimary, fontSize = 12.sp)
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            questions[slot].ifBlank { "Sin pregunta elegida" },
                            color = if (questions[slot].isBlank()) palette.textSecondary else palette.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            if (questions[slot].isBlank()) "Elegir" else "Cambiar",
                            color = palette.accent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clickable {
                                    onCustomSlot(slot)
                                    onCustomQuestion("")
                                }
                                .padding(6.dp)
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))
                LokkoTextField(
                    value = answers[slot],
                    onValueChange = { answers[slot] = it },
                    placeholder = "Tu respuesta (mínimo 2 caracteres)",
                    palette = palette
                )
            }
            Spacer(Modifier.height(10.dp))
        }

        if (!valid) {
            Text(
                "Completa las 2 preguntas y sus respuestas.",
                color = palette.textSecondary,
                fontSize = 11.sp
            )
            Spacer(Modifier.height(8.dp))
        }
        PrimaryButton("Guardar preguntas", palette, enabled = valid, onClick = onContinue)
    }
}

@Composable
private fun LokkoTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    palette: LokkoPalette,
    keyboardType: KeyboardType = KeyboardType.Text
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = { Text(placeholder, color = palette.textSecondary, fontSize = 13.sp) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = palette.textPrimary,
            unfocusedTextColor = palette.textPrimary,
            focusedBorderColor = palette.accent,
            unfocusedBorderColor = palette.divider,
            cursorColor = palette.accent,
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent
        ),
        modifier = Modifier.fillMaxWidth()
    )
}

// =====================================================================
//  Paso correo de recuperación
// =====================================================================

@Composable
private fun EmailStep(
    palette: LokkoPalette,
    email: String,
    onEmailChange: (String) -> Unit,
    code: String,
    onCodeChange: (String) -> Unit,
    codeSent: Boolean,
    verified: Boolean,
    error: String?,
    sending: Boolean,
    verifying: Boolean,
    isBackend: Boolean,
    firebaseMode: Boolean = false,
    firebaseEmail: String = "",
    onSendCode: () -> Unit,
    onVerifyCode: () -> Unit,
    onContinue: () -> Unit
) {
    val typo = EmailUtils.typoSuggestion(email)
    val shownEmail = if (firebaseMode) firebaseEmail else email

    LiquidGlassCard(palette = palette, modifier = Modifier.fillMaxWidth(), strong = true) {
        Text("Correo de recuperación", color = palette.textPrimary, fontSize = 19.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text(
            if (firebaseMode) {
                "Confirmamos tu correo con un enlace que Firebase te envía. Es un correo real, sin servidor propio."
            } else {
                "Junto a las 2 preguntas sirve para recuperar tu bóveda. Te enviaremos un código de 6 dígitos."
            },
            color = palette.textSecondary,
            fontSize = 13.sp
        )
        Spacer(Modifier.height(14.dp))

        if (firebaseMode) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.glassFill)
                    .border(1.dp, palette.divider, RoundedCornerShape(14.dp))
                    .padding(12.dp)
            ) {
                Text("Correo de tu cuenta", color = palette.accent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(3.dp))
                Text(shownEmail.ifBlank { "Sin correo" }, color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        } else {
            LokkoTextField(
                value = email,
                onValueChange = onEmailChange,
                placeholder = "tu@correo.com",
                palette = palette,
                keyboardType = KeyboardType.Email
            )

            if (typo != null) {
                Spacer(Modifier.height(6.dp))
                Text(
                    "⚠ ¿Quisiste escribir $typo? Así el código no llegará.",
                    color = palette.danger,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            } else if (email.isNotBlank() && !EmailUtils.isValid(email)) {
                Spacer(Modifier.height(6.dp))
                Text(EmailUtils.friendlyError(email), color = palette.danger, fontSize = 11.sp)
            }
        }

        Spacer(Modifier.height(10.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        when {
                            verified -> palette.success.copy(alpha = 0.25f)
                            sending -> palette.accent.copy(alpha = 0.5f)
                            else -> palette.accent
                        }
                    )
                    .clickable(enabled = !verified && !sending) { onSendCode() },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    when {
                        verified -> "Correo confirmado ✓"
                        sending -> "Enviando…"
                        codeSent -> if (firebaseMode) "Reenviar correo" else "Reenviar código"
                        else -> if (firebaseMode) "Enviar correo de verificación" else "Enviar código"
                    },
                    color = if (verified) palette.success else Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp
                )
            }
        }

        if (codeSent && !verified) {
            Spacer(Modifier.height(14.dp))

            if (firebaseMode) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(palette.success.copy(alpha = 0.12f))
                        .border(1.dp, palette.success.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                        .padding(12.dp)
                ) {
                    Text("Correo enviado", color = palette.success, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(3.dp))
                    Text(
                        "Abre $shownEmail, toca el enlace de verificación y luego pulsa «Comprobar».",
                        color = palette.textSecondary,
                        fontSize = 11.sp
                    )
                }
                Spacer(Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (verifying) palette.accent.copy(alpha = 0.5f) else palette.accent)
                        .clickable(enabled = !verifying) { onVerifyCode() },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        if (verifying) "Comprobando…" else "Comprobar verificación",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }
            } else {
                if (isBackend) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(palette.success.copy(alpha = 0.12f))
                            .border(1.dp, palette.success.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                            .padding(12.dp)
                    ) {
                        Text("Código enviado a tu correo", color = palette.success, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(3.dp))
                        Text(
                            "$email · Revisa la bandeja de entrada y el spam. Caduca en 10 minutos.",
                            color = palette.textSecondary,
                            fontSize = 11.sp
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(palette.accent.copy(alpha = 0.12f))
                            .border(1.dp, palette.accent.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
                            .padding(12.dp)
                    ) {
                        Text("MODO PRUEBA · sin servidor de correo", color = palette.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(3.dp))
                        Text("El código se muestra aquí porque no hay servidor conectado.", color = palette.textSecondary, fontSize = 10.sp)
                    }
                    Spacer(Modifier.height(10.dp))
                    RecoveryMailPreview(palette = palette, email = email, code = RecoveryMailer.lastGeneratedCode)
                }

                Spacer(Modifier.height(10.dp))
                LokkoTextField(
                    value = code,
                    onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) onCodeChange(it) },
                    placeholder = "Código de 6 dígitos",
                    palette = palette,
                    keyboardType = KeyboardType.Number
                )
                Spacer(Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (verifying) palette.accent.copy(alpha = 0.5f) else palette.accent)
                        .clickable(enabled = code.length == 6 && !verifying) { onVerifyCode() },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        if (verifying) "Verificando…" else "Confirmar código",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "¿No llega? Revisa spam o que el correo esté bien escrito.",
                    color = palette.textSecondary,
                    fontSize = 10.sp
                )
            }
        }

        if (error != null) {
            Spacer(Modifier.height(10.dp))
            Text(error, color = palette.danger, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }

        Spacer(Modifier.height(16.dp))
        PrimaryButton("Continuar", palette, enabled = verified, onClick = onContinue)
        if (!verified) {
            Spacer(Modifier.height(8.dp))
            Text(
                "Continuar sin confirmar el correo",
                color = palette.textSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clickable(onClick = onContinue)
                    .padding(vertical = 10.dp)
            )
        }
    }
}

/** Vista previa del correo que Lokko genera con el código de confirmación. */
@Composable
fun RecoveryMailPreview(palette: LokkoPalette, email: String, code: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(if (palette.isNight) Color(0xFF2A1D16) else Color(0xFFFFFDFB))
            .border(1.dp, palette.divider, RoundedCornerShape(16.dp))
            .padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AnimatedCrocLogo(modifier = Modifier.size(26.dp), animate = false)
            Spacer(Modifier.width(8.dp))
            Column {
                Text("Lokko · Seguridad", color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text("Para: $email", color = palette.textSecondary, fontSize = 10.sp)
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "Tu código de confirmación es",
            color = palette.textSecondary,
            fontSize = 11.sp
        )
        Spacer(Modifier.height(4.dp))
        Text(
            code.chunked(3).joinToString(" "),
            color = palette.accent,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "Caduca en 10 minutos. Si no conectas un servidor de correo, Lokko muestra el código aquí (modo local).",
            color = palette.textSecondary,
            fontSize = 10.sp
        )
    }
}

// =====================================================================
//  Paso final
// =====================================================================

@Composable
private fun DoneStep(
    palette: LokkoPalette,
    primary: LockMethod,
    backup: LockMethod,
    emailVerified: Boolean,
    onFinish: () -> Unit
) {
    LiquidGlassCard(palette = palette, modifier = Modifier.fillMaxWidth(), strong = true) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            AnimatedCrocLogo(modifier = Modifier.size(88.dp))
            Spacer(Modifier.height(10.dp))
            Text("¡Bóveda lista!", color = palette.textPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(
                "Todo se guarda cifrado en tu teléfono.",
                color = palette.textSecondary,
                fontSize = 13.sp,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(16.dp))

            SummaryRow("Nivel de seguridad", if (primary == LockMethod.BIOMETRIC) "Huella + ${backup.label}" else primary.label, palette)
            SummaryRow("Preguntas de seguridad", "2 configuradas", palette)
            SummaryRow("Correo de recuperación", if (emailVerified) "Confirmado" else "Sin confirmar", palette)
            SummaryRow("Nombre del paquete", "com.lokko.applock (sin cambios)", palette)

            Spacer(Modifier.height(18.dp))
            PrimaryButton("Entrar a Lokko", palette, onClick = onFinish)
        }
    }
}

@Composable
private fun SummaryRow(label: String, value: String, palette: LokkoPalette) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = palette.textSecondary, fontSize = 12.sp)
        Text(value, color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}
