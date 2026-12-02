package com.lokko.applock

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

/**
 * Pantalla de bienvenida con REGISTRO / INICIO DE SESIÓN.
 * Es la primera pantalla que ve el usuario al abrir Lokko.
 *
 *  - Email + contraseña (registro e inicio de sesión)
 *  - Continuar con Google (Credential Manager + Firebase Auth)
 *  - Continuar como invitado (anónimo)
 *  - Recuperar contraseña (correo real de Firebase)
 *
 * Al registrarse con email se envía un correo de verificación REAL de Firebase.
 */
@Composable
fun AuthScreen(
    palette: LokkoPalette,
    onAuthenticated: () -> Unit
) {
    var isRegister by remember { mutableStateOf(true) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    var googleLoading by remember { mutableStateOf(false) }
    var resetLoading by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val busy = loading || googleLoading || resetLoading

    fun done() {
        loading = false
        googleLoading = false
        onAuthenticated()
    }

    fun fail(t: Throwable) {
        loading = false
        googleLoading = false
        error = FirebaseAccount.friendlyError(t)
    }

    LokkoBackground(palette = palette) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            AnimatedCrocLogo(modifier = Modifier.size(94.dp))
            Spacer(Modifier.height(12.dp))
            Text("Lokko", color = palette.textPrimary, fontSize = 34.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(
                "Tu bóveda de aplicaciones",
                color = palette.textSecondary,
                fontSize = 14.sp
            )
            Spacer(Modifier.height(22.dp))

            LiquidGlassCard(
                palette = palette,
                modifier = Modifier.fillMaxWidth(),
                strong = true,
                cornerRadius = 26.dp
            ) {
                Text(
                    if (isRegister) "Crea tu cuenta" else "Inicia sesión",
                    color = palette.textPrimary,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Con email o Google. Tu UID y fecha de registro se guardan en Firestore (users).",
                    color = palette.textSecondary,
                    fontSize = 12.sp
                )
                Spacer(Modifier.height(14.dp))

                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it; error = null; info = null },
                    placeholder = { Text("tu@correo.com", color = palette.textSecondary, fontSize = 13.sp) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    shape = RoundedCornerShape(14.dp),
                    colors = fieldColors(palette),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it; error = null; info = null },
                    placeholder = { Text("Contraseña (mín. 6 caracteres)", color = palette.textSecondary, fontSize = 13.sp) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    shape = RoundedCornerShape(14.dp),
                    colors = fieldColors(palette),
                    modifier = Modifier.fillMaxWidth()
                )

                if (error != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(error!!, color = palette.danger, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
                if (info != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(info!!, color = palette.success, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }

                Spacer(Modifier.height(14.dp))

                // ---- botón principal (degradado naranja pastel) ----
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            if (!busy) Brush.verticalGradient(listOf(Color(0xFFFFA679), Color(0xFFFF7A45)))
                            else Brush.verticalGradient(listOf(palette.accent.copy(alpha = 0.45f), palette.accent.copy(alpha = 0.35f)))
                        )
                        .clickable(enabled = !busy) {
                            if (!EmailUtils.isValid(email)) {
                                error = EmailUtils.friendlyError(email)
                            } else if (password.length < 6) {
                                error = "La contraseña debe tener al menos 6 caracteres"
                            } else {
                                loading = true
                                error = null
                                info = null
                                scope.launch {
                                    val result = if (isRegister) {
                                        FirebaseAccount.registerWithEmail(email, password)
                                    } else {
                                        FirebaseAccount.signInWithEmail(email, password)
                                    }
                                    result.onSuccess {
                                        if (isRegister) {
                                            val sent = FirebaseAccount.sendEmailVerification()
                                            sent.onFailure { err ->
                                                android.util.Log.e("LokkoFirebase", "verify after register", err)
                                            }
                                        }
                                        done()
                                    }.onFailure { fail(it) }
                                }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        when {
                            loading -> "Conectando…"
                            isRegister -> "Crear cuenta"
                            else -> "Entrar"
                        },
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(Modifier.height(10.dp))

                // ---- Continuar con Google ----
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(15.dp))
                        .background(palette.glassFillStrong)
                        .border(1.dp, palette.divider, RoundedCornerShape(15.dp))
                        .clickable(enabled = !busy) {
                            googleLoading = true
                            error = null
                            info = null
                            scope.launch {
                                GoogleAuth.signIn(context)
                                    .onSuccess { done() }
                                    .onFailure { fail(it) }
                            }
                        },
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(
                        painter = painterResource(R.drawable.ic_google),
                        contentDescription = "Google",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(9.dp))
                    Text(
                        if (googleLoading) "Conectando…" else "Continuar con Google",
                        color = palette.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Spacer(Modifier.height(8.dp))

                // ---- invitado ----
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.glassFill)
                        .border(1.dp, palette.divider, RoundedCornerShape(14.dp))
                        .clickable(enabled = !busy) {
                            loading = true
                            scope.launch {
                                FirebaseAccount.signInAnonymously()
                                    .onSuccess { done() }
                                    .onFailure { fail(it) }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "Continuar como invitado",
                        color = palette.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (isRegister) "Ya tengo cuenta" else "Crear cuenta",
                        color = palette.accent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clickable { isRegister = !isRegister; error = null; info = null }
                            .padding(vertical = 6.dp)
                    )
                    if (!isRegister) {
                        Text(
                            if (resetLoading) "Enviando…" else "¿Olvidaste tu contraseña?",
                            color = palette.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clickable(enabled = !busy) {
                                    if (!EmailUtils.isValid(email)) {
                                        error = "Escribe tu correo para enviarte el enlace"
                                    } else {
                                        resetLoading = true
                                        error = null
                                        info = null
                                        scope.launch {
                                            FirebaseAccount.sendPasswordReset(email)
                                                .onSuccess {
                                                    resetLoading = false
                                                    info = "Te enviamos un enlace a $email. Revisa tu correo y el spam."
                                                }
                                                .onFailure {
                                                    resetLoading = false
                                                    fail(it)
                                                }
                                        }
                                    }
                                }
                                .padding(vertical = 6.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun fieldColors(palette: LokkoPalette) = OutlinedTextFieldDefaults.colors(
    focusedTextColor = palette.textPrimary,
    unfocusedTextColor = palette.textPrimary,
    focusedBorderColor = palette.accent,
    unfocusedBorderColor = palette.divider,
    cursorColor = palette.accent,
    focusedContainerColor = Color.Transparent,
    unfocusedContainerColor = Color.Transparent
)
