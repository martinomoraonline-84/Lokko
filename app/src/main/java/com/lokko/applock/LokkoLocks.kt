package com.lokko.applock

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backspace
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// =====================================================================
//  Puntos del PIN
// =====================================================================

@Composable
fun PinDots(
    count: Int,
    filled: Int,
    onColor: Color,
    offColor: Color,
    errorColor: Color = Color(0xFFFF6B6B),
    isError: Boolean = false,
    dotSize: Dp = 14.dp,
    spacing: Dp = 16.dp
) {
    Row(horizontalArrangement = Arrangement.spacedBy(spacing)) {
        repeat(count) { index ->
            val active = index < filled
            Box(
                modifier = Modifier
                    .size(dotSize)
                    .clip(CircleShape)
                    .background(
                        when {
                            isError -> errorColor
                            active -> onColor
                            else -> offColor
                        }
                    )
            )
        }
    }
}

// =====================================================================
//  Teclado numérico del teléfono
// =====================================================================

@Composable
fun NumericKeypad(
    onDigit: (Char) -> Unit,
    onBackspace: () -> Unit,
    onFingerprint: (() -> Unit)?,
    keyBg: Color,
    keyText: Color,
    keyBorder: Color = Color(0x1AFFFFFF),
    fingerprintTint: Color = Color(0xFFF5B841),
    keySize: Dp = 76.dp,
    enabled: Boolean = true,
    horizontalSpacing: Dp = 14.dp,
    verticalSpacing: Dp = 12.dp
) {
    val rows = listOf(
        listOf("1", "2", "3"),
        listOf("4", "5", "6"),
        listOf("7", "8", "9"),
        listOf("FP", "0", "⌫")
    )

    Column(verticalArrangement = Arrangement.spacedBy(verticalSpacing)) {
        rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(horizontalSpacing)) {
                row.forEach { key ->
                    Box(
                        modifier = Modifier
                            .size(keySize)
                            .clip(RoundedCornerShape(keySize * 0.30f))
                            .background(keyBg)
                            .border(
                                width = 1.dp,
                                color = keyBorder,
                                shape = RoundedCornerShape(keySize * 0.30f)
                            )
                            .clickable(enabled = enabled) {
                                when (key) {
                                    "⌫" -> onBackspace()
                                    "FP" -> onFingerprint?.invoke()
                                    else -> onDigit(key[0])
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        when (key) {
                            "FP" -> Icon(
                                imageVector = Icons.Filled.Fingerprint,
                                contentDescription = "Usar huella",
                                tint = fingerprintTint,
                                modifier = Modifier.size(keySize * 0.42f)
                            )

                            "⌫" -> Icon(
                                imageVector = Icons.Filled.Backspace,
                                contentDescription = "Borrar",
                                tint = keyText,
                                modifier = Modifier.size(keySize * 0.36f)
                            )

                            else -> Text(
                                text = key,
                                color = keyText,
                                fontSize = (keySize.value * 0.36f).sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }
    }
}

// =====================================================================
//  Patrón de dibujo 3×3
// =====================================================================

@Composable
fun PatternGrid(
    modifier: Modifier = Modifier,
    activeColor: Color,
    inactiveColor: Color,
    lineColor: Color,
    error: Boolean = false,
    enabled: Boolean = true,
    resetSignal: Int = 0,
    onComplete: (List<Int>) -> Unit
) {
    val selected = remember { mutableStateListOf<Int>() }
    var currentNode by remember { mutableStateOf<Offset?>(null) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }

    LaunchedEffect(resetSignal) {
        selected.clear()
        currentNode = null
    }

    val gap = 0f

    fun nodeCenter(index: Int, size: IntSize): Offset {
        val cell = size.width / 3f
        val col = index % 3
        val row = index / 3
        return Offset(col * cell + cell / 2f, row * cell + cell / 2f)
    }

    fun hitTest(position: Offset, size: IntSize): Int? {
        val cell = size.width / 3f
        val radius = cell * 0.30f
        var best: Int? = null
        var bestDistance = Float.MAX_VALUE
        for (i in 0 until 9) {
            val center = nodeCenter(i, size)
            val distance = (center - position).getDistance()
            if (distance <= radius && distance < bestDistance) {
                best = i
                bestDistance = distance
            }
        }
        return best
    }

    Canvas(
        modifier = modifier
            .aspectRatio(1f)
            .onSizeChanged { canvasSize = it }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectDragGestures(
                    onDragStart = { offset ->
                        selected.clear()
                        currentNode = offset
                        hitTest(offset, canvasSize)?.let { if (!selected.contains(it)) selected.add(it) }
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        currentNode = change.position
                        hitTest(change.position, canvasSize)?.let { node ->
                            if (!selected.contains(node)) selected.add(node)
                        }
                    },
                    onDragEnd = {
                        val result = selected.toList()
                        currentNode = null
                        if (result.size >= SecurityVault.MIN_PATTERN_DOTS) {
                            onComplete(result)
                        } else {
                            selected.clear()
                        }
                    },
                    onDragCancel = {
                        selected.clear()
                        currentNode = null
                    }
                )
            }
    ) {
        val width = size.width
        val cell = width / 3f
        val dotRadius = cell * 0.085f
        val touchRadius = cell * 0.12f

        // líneas
        for (i in 0 until selected.size - 1) {
            val a = nodeCenter(selected[i], IntSize(width.toInt(), size.height.toInt()))
            val b = nodeCenter(selected[i + 1], IntSize(width.toInt(), size.height.toInt()))
            drawLine(
                color = if (error) Color(0xFFFF6B6B) else lineColor,
                start = a,
                end = b,
                strokeWidth = width * 0.026f,
                cap = StrokeCap.Round
            )
        }

        // línea viva hasta el dedo
        if (selected.isNotEmpty() && currentNode != null) {
            val last = nodeCenter(selected.last(), IntSize(width.toInt(), size.height.toInt()))
            drawLine(
                color = (if (error) Color(0xFFFF6B6B) else lineColor).copy(alpha = 0.7f),
                start = last,
                end = currentNode!!,
                strokeWidth = width * 0.026f,
                cap = StrokeCap.Round
            )
        }

        // puntos
        for (i in 0 until 9) {
            val center = nodeCenter(i, IntSize(width.toInt(), size.height.toInt()))
            val isSelected = selected.contains(i)
            val color = when {
                error -> Color(0xFFFF6B6B)
                isSelected -> activeColor
                else -> inactiveColor
            }
            if (isSelected) {
                drawCircle(color = color.copy(alpha = 0.18f), radius = touchRadius * 1.5f, center = center)
            }
            drawCircle(color = color, radius = if (isSelected) touchRadius else dotRadius, center = center)
            if (isSelected) {
                drawCircle(color = Color.White.copy(alpha = 0.9f), radius = touchRadius * 0.34f, center = center)
            }
        }
    }
}

// =====================================================================
//  Pantalla de bloqueo completa (modo oscuro Liquid Glass)
// =====================================================================

@Composable
fun LockScreen(
    title: String,
    subtitle: String,
    method: LockMethod,
    pinLength: Int,
    pinFilled: Int,
    patternResetSignal: Int,
    isError: Boolean,
    message: String?,
    lockedSeconds: Int,
    biometricAvailable: Boolean,
    onDigit: (Char) -> Unit,
    onBackspace: () -> Unit,
    onBiometric: () -> Unit,
    onPatternComplete: (List<Int>) -> Unit,
    footer: (@Composable () -> Unit)? = null
) {
    val palette = lockPalette
    var localPin by remember { mutableIntStateOf(0) }
    LaunchedEffect(pinFilled) { localPin = pinFilled }

    val shake = remember { Animatable(0f) }
    LaunchedEffect(isError) {
        if (isError) {
            shake.animateTo(1f, tween(60))
            shake.animateTo(-1f, tween(60))
            shake.animateTo(0.6f, tween(60))
            shake.animateTo(0f, tween(60))
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(palette.scrimTop, palette.scrimBottom)
                )
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x22FF8C5A), Color.Transparent),
                    center = Offset(size.width * 0.5f, size.height * 0.22f),
                    radius = size.width * 1.1f
                ),
                radius = size.width * 1.1f,
                center = Offset(size.width * 0.5f, size.height * 0.22f)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 22.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // Panel de cristal
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(34.dp))
                    .background(palette.panelFill)
                    .border(1.dp, palette.panelBorder, RoundedCornerShape(34.dp))
                    .padding(horizontal = 22.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                AnimatedCrocLogo(modifier = Modifier.size(104.dp))

                Spacer(Modifier.height(12.dp))
                Text(
                    text = title,
                    color = palette.title,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = subtitle,
                    color = palette.subtitle,
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(18.dp))

                when (method) {
                    LockMethod.PIN -> {
                        PinDots(
                            count = pinLength,
                            filled = localPin,
                            onColor = palette.dotOn,
                            offColor = palette.dotOff,
                            isError = isError,
                            dotSize = 14.dp,
                            spacing = 15.dp
                        )
                        Spacer(Modifier.height(18.dp))
                        NumericKeypad(
                            onDigit = onDigit,
                            onBackspace = onBackspace,
                            onFingerprint = if (biometricAvailable) onBiometric else null,
                            keyBg = palette.keyBg,
                            keyText = palette.keyText,
                            keyBorder = palette.keyBorder,
                            fingerprintTint = palette.iconGold,
                            enabled = lockedSeconds == 0
                        )
                    }

                    LockMethod.PATTERN -> {
                        PatternGrid(
                            modifier = Modifier
                                .fillMaxWidth(0.72f)
                                .padding(vertical = 4.dp),
                            activeColor = palette.dotOn,
                            inactiveColor = palette.dotOff,
                            lineColor = palette.dotOn,
                            error = isError,
                            resetSignal = patternResetSignal,
                            onComplete = onPatternComplete
                        )
                        Spacer(Modifier.height(10.dp))
                        if (biometricAvailable) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .clickable { onBiometric() }
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Fingerprint,
                                    contentDescription = null,
                                    tint = palette.iconGold,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Usar huella", color = palette.iconGold, fontSize = 13.sp)
                            }
                        }
                    }

                    LockMethod.BIOMETRIC -> {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                modifier = Modifier
                                    .size(96.dp)
                                    .clip(CircleShape)
                                    .background(palette.keyBg)
                                    .clickable { onBiometric() },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Fingerprint,
                                    contentDescription = "Huella",
                                    tint = palette.iconGold,
                                    modifier = Modifier.size(48.dp)
                                )
                            }
                            Spacer(Modifier.height(12.dp))
                            Text(
                                "Toca el sensor o el icono para usar tu huella",
                                color = palette.subtitle,
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                if (message != null) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = message,
                        color = palette.danger,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center
                    )
                }
                if (lockedSeconds > 0) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Espera ${lockedSeconds}s antes de reintentar",
                        color = palette.iconGold,
                        fontSize = 13.sp
                    )
                }

                if (footer != null) {
                    Spacer(Modifier.height(16.dp))
                    footer()
                }
            }
        }
    }
}
