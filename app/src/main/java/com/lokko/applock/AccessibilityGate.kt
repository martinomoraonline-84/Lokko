package com.lokko.applock

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner

// =====================================================================
//  Estado reactivo del permiso de Accesibilidad
// =====================================================================

/**
 * Devuelve un [State] que se actualiza automáticamente al volver a la app
 * (ON_RESUME), por ejemplo tras activar el permiso en Ajustes y regresar.
 */
@Composable
fun rememberAccessibilityEnabled(): State<Boolean> {
    val context = LocalContext.current
    val state = remember { mutableStateOf(LokkoPermissions.isAccessibilityEnabled(context)) }
    val lifecycleOwner = remember(context) { context as? LifecycleOwner }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                state.value = LokkoPermissions.isAccessibilityEnabled(context)
            }
        }
        lifecycleOwner?.lifecycle?.addObserver(observer)
        onDispose { lifecycleOwner?.lifecycle?.removeObserver(observer) }
    }
    return state
}

// =====================================================================
//  Pantalla de permiso de Accesibilidad (onboarding / puerta obligatoria)
// =====================================================================

/**
 * Pantalla que explica por qué se necesita la Accesibilidad y obliga a activarla.
 *
 * - [onGranted]: se llama cuando el usuario ya activó el permiso y pulsa continuar.
 * - [onSkip]:    si se pasa, muestra un botón "Saltar por ahora". Si es null, la
 *                pantalla es una PUERTA OBLIGATORIA (no se puede salir sin activar).
 */
@Composable
fun AccessibilityPermissionScreen(
    palette: LokkoPalette,
    onGranted: () -> Unit,
    onSkip: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val enabled by rememberAccessibilityEnabled()
    var showHelp by remember { mutableStateOf(false) }

    // Si activó el permiso y volvió, se avanza automáticamente.
    LaunchedEffect(enabled) {
        if (enabled) onGranted()
    }

    LokkoBackground(palette = palette) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            ShieldIcon(modifier = Modifier.size(120.dp), palette = palette)
            Spacer(Modifier.height(18.dp))

            Text(
                "Permiso requerido para bloquear apps",
                color = palette.textPrimary,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(10.dp))

            Text(
                "Lokko necesita el Servicio de Accesibilidad para detectar cuándo abres una app bloqueada. " +
                    "Sin este permiso, la app no puede guardar tus configuraciones ni funcionar.",
                color = palette.textSecondary,
                fontSize = 13.sp,
                lineHeight = 19.sp,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(22.dp))

            LiquidGlassCard(
                palette = palette,
                modifier = Modifier.fillMaxWidth(),
                strong = true,
                cornerRadius = 24.dp
            ) {
                // ---- estado actual ----
                StatusRow(
                    enabled = enabled,
                    palette = palette
                )
                Spacer(Modifier.height(16.dp))

                // ---- botón principal ----
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            if (enabled) {
                                Brush.verticalGradient(listOf(palette.success, palette.success))
                            } else {
                                Brush.verticalGradient(listOf(Color(0xFFFFA679), Color(0xFFFF7A45)))
                            }
                        )
                        .clickable {
                            if (enabled) {
                                onGranted()
                            } else {
                                activity?.let { LokkoPermissions.openAccessibilitySettings(it) }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        if (enabled) "Continuar" else "Activar Accesibilidad",
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(Modifier.height(10.dp))

                // ---- botón secundario ----
                Text(
                    "¿El interruptor está bloqueado?",
                    color = palette.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showHelp = true }
                        .padding(vertical = 8.dp)
                )

                // ---- salida opcional ----
                if (onSkip != null) {
                    Text(
                        "Saltar por ahora",
                        color = palette.accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSkip() }
                            .padding(vertical = 6.dp)
                    )
                }
            }
        }
    }

    if (showHelp) {
        RestrictedSettingsHelpDialog(palette = palette, onDismiss = { showHelp = false })
    }
}

@Composable
private fun StatusRow(enabled: Boolean, palette: LokkoPalette) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (enabled) palette.success.copy(alpha = 0.12f) else palette.danger.copy(alpha = 0.12f))
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(if (enabled) palette.success else palette.danger)
        )
        Spacer(Modifier.size(8.dp))
        Text(
            if (enabled) "Servicio de Accesibilidad activado" else "Servicio de Accesibilidad desactivado",
            color = if (enabled) palette.success else palette.danger,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

// =====================================================================
//  Diálogo de ayuda: desbloquear "Ajustes restringidos" (Android 13+)
// =====================================================================

@Composable
fun RestrictedSettingsHelpDialog(palette: LokkoPalette, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                "Desbloquear el interruptor",
                color = palette.textPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val steps = listOf(
                    "Ve a Ajustes del teléfono.",
                    "Entra en Aplicaciones → Lokko.",
                    "Toca los tres puntos (⋮) arriba a la derecha.",
                    "Selecciona «Permitir ajustes restringidos».",
                    "Vuelve a Accesibilidad y activa Lokko."
                )
                steps.forEachIndexed { index, step ->
                    Row {
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .clip(CircleShape)
                                .background(palette.accent),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "${index + 1}",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(Modifier.size(8.dp))
                        Text(
                            step,
                            color = palette.textPrimary,
                            fontSize = 13.sp,
                            lineHeight = 17.sp
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Entendido", color = palette.accent, fontWeight = FontWeight.Bold)
            }
        },
        containerColor = if (palette.isNight) Color(0xFF2A1D16) else Color(0xFFFFFBF7)
    )
}

// =====================================================================
//  Icono grande: escudo con check
// =====================================================================

@Composable
fun ShieldIcon(modifier: Modifier = Modifier, palette: LokkoPalette) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = w * 0.05f

        // halo suave
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(palette.accent.copy(alpha = 0.35f), Color.Transparent),
                center = Offset(w / 2f, h / 2f),
                radius = w * 0.6f
            ),
            radius = w * 0.6f,
            center = Offset(w / 2f, h / 2f)
        )

        // escudo
        val shield = androidx.compose.ui.graphics.Path().apply {
            moveTo(w * 0.50f, h * 0.06f)
            lineTo(w * 0.86f, h * 0.20f)
            lineTo(w * 0.86f, h * 0.52f)
            cubicTo(w * 0.86f, h * 0.76f, w * 0.72f, h * 0.90f, w * 0.50f, h * 0.97f)
            cubicTo(w * 0.28f, h * 0.90f, w * 0.14f, h * 0.76f, w * 0.14f, h * 0.52f)
            lineTo(w * 0.14f, h * 0.20f)
            close()
        }
        drawPath(
            path = shield,
            brush = Brush.verticalGradient(listOf(palette.accent, Color(0xFFFF7A45)))
        )
        drawPath(shield, color = palette.onAccent, style = Stroke(width = stroke * 0.6f))

        // check
        drawLine(
            color = Color.White,
            start = Offset(w * 0.33f, h * 0.52f),
            end = Offset(w * 0.46f, h * 0.64f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
        drawLine(
            color = Color.White,
            start = Offset(w * 0.46f, h * 0.64f),
            end = Offset(w * 0.68f, h * 0.38f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
    }
}

// =====================================================================
//  Utilidades reutilizables
// =====================================================================

/** Muestra el aviso obligatorio cuando se intenta guardar sin permiso. */
fun showAccessibilityRequiredToast(context: Context) {
    Toast.makeText(
        context,
        "No puedes guardar cambios sin activar el permiso de Accesibilidad",
        Toast.LENGTH_LONG
    ).show()
}

/** Abre la ficha de la app (para llegar a ⋮ → Permitir ajustes restringidos). */
fun openRestrictedSettings(activity: Activity) {
    runCatching {
        activity.startActivity(
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:${activity.packageName}")
            )
        )
    }
}
