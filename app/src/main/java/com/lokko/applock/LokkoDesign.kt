package com.lokko.applock

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap

// =====================================================================
//  Paleta Liquid Glass
// =====================================================================

data class LokkoPalette(
    val isNight: Boolean,
    val bgTop: Color,
    val bgBottom: Color,
    val bgGlow: Color,
    val glassFill: Color,
    val glassFillStrong: Color,
    val glassBorderTop: Color,
    val glassBorderBottom: Color,
    val accent: Color,
    val accentSoft: Color,
    val onAccent: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val success: Color,
    val danger: Color,
    val trackOff: Color,
    val divider: Color
)

fun lokkoPalette(night: Boolean): LokkoPalette = if (night) LokkoPalette(
    isNight = true,
    bgTop = Color(0xFF1B100B),
    bgBottom = Color(0xFF33200F),
    bgGlow = Color(0x33FF8C5A),
    glassFill = Color(0x1FFFFFFF),
    glassFillStrong = Color(0x33FFFFFF),
    glassBorderTop = Color(0x55FFD3B8),
    glassBorderBottom = Color(0x14FF8C5A),
    accent = Color(0xFFFF9666),
    accentSoft = Color(0x33FF8C5A),
    onAccent = Color(0xFFFFFFFF),
    textPrimary = Color(0xFFFFEDE2),
    textSecondary = Color(0xFFC9A28C),
    success = Color(0xFF8CE0B4),
    danger = Color(0xFFFF7A7A),
    trackOff = Color(0x33FFFFFF),
    divider = Color(0x22FFFFFF)
) else LokkoPalette(
    isNight = false,
    bgTop = Color(0xFFFFF8F2),
    bgBottom = Color(0xFFFFDDC0),
    bgGlow = Color(0x55FFB894),
    glassFill = Color(0xBFFFFFFF),
    glassFillStrong = Color(0xF2FFFFFF),
    glassBorderTop = Color(0xFFFFFFFF),
    glassBorderBottom = Color(0x66FF9E6D),
    accent = Color(0xFFFF8C5A),
    accentSoft = Color(0x33FF8C5A),
    onAccent = Color(0xFFFFFFFF),
    textPrimary = Color(0xFF4A2E20),
    textSecondary = Color(0xFF93654D),
    success = Color(0xFF2E9E6B),
    danger = Color(0xFFE0503F),
    trackOff = Color(0x33000000),
    divider = Color(0x14000000)
)

/** Paleta fija de la pantalla de bloqueo: siempre "Liquid Glass noche". */
data class LockPalette(
    val scrimTop: Color = Color(0xFF0F0B08),
    val scrimBottom: Color = Color(0xFF251812),
    val panelFill: Color = Color(0xE64E3B2E),
    val panelBorder: Color = Color(0x22FFFFFF),
    val title: Color = Color(0xFFFDF6F1),
    val subtitle: Color = Color(0xFFC9B9AD),
    val dotOn: Color = Color(0xFFFF8C5A),
    val dotOff: Color = Color(0xFF6B5445),
    val keyBg: Color = Color(0xFF5A4536),
    val keyBorder: Color = Color(0x1AFFFFFF),
    val keyText: Color = Color(0xFFFDF6F1),
    val iconGold: Color = Color(0xFFF5B841),
    val danger: Color = Color(0xFFFF8F80)
)

val lockPalette = LockPalette()

// =====================================================================
//  Fondo y superficies
// =====================================================================

@Composable
fun LokkoBackground(
    palette: LokkoPalette,
    modifier: Modifier = Modifier,
    content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit = {}
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(palette.bgTop, palette.bgBottom)))
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(palette.bgGlow, Color.Transparent),
                    center = Offset(size.width * 0.15f, size.height * 0.12f),
                    radius = size.width * 0.85f
                ),
                radius = size.width * 0.85f,
                center = Offset(size.width * 0.15f, size.height * 0.12f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(palette.accentSoft.copy(alpha = 0.55f), Color.Transparent),
                    center = Offset(size.width * 0.9f, size.height * 0.88f),
                    radius = size.width * 0.75f
                ),
                radius = size.width * 0.75f,
                center = Offset(size.width * 0.9f, size.height * 0.88f)
            )
        }
        content()
    }
}

@Composable
fun LiquidGlassCard(
    palette: LokkoPalette,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 26.dp,
    contentPadding: Dp = 16.dp,
    strong: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(cornerRadius),
        color = if (strong) palette.glassFillStrong else palette.glassFill,
        shadowElevation = if (palette.isNight) 3.dp else 8.dp,
        border = BorderStroke(
            width = 1.1.dp,
            brush = Brush.verticalGradient(
                listOf(palette.glassBorderTop, palette.glassBorderBottom)
            )
        )
    ) {
        Column(modifier = Modifier.padding(contentPadding), content = content)
    }
}

// =====================================================================
//  Cocodrilo animado
// =====================================================================

@Composable
fun AnimatedCrocLogo(
    modifier: Modifier = Modifier.size(72.dp),
    animate: Boolean = true
) {
    val transition = rememberInfiniteTransition(label = "croc")

    val pullAngle by transition.animateFloat(
        initialValue = -7f,
        targetValue = 9f,
        animationSpec = infiniteRepeatable(
            animation = tween(1700, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pull"
    )

    val eyeScale by transition.animateFloat(
        initialValue = 1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = keyframes {
                durationMillis = 4600
                1f at 0
                1f at 4000
                0.06f at 4160
                1f at 4320
            },
            repeatMode = RepeatMode.Restart
        ),
        label = "blink"
    )

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val s = minOf(w, h)
        val scale = s / 100f
        fun x(v: Float) = w * (v / 100f)
        fun y(v: Float) = h * (v / 100f)

        // círculo pastel
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFFFFEAD8), Color(0xFFFFC9A3)),
                center = Offset(w * 0.5f, h * 0.42f),
                radius = s * 0.55f
            ),
            radius = s * 0.49f,
            center = Offset(w * 0.5f, h * 0.5f)
        )

        // cabeza
        val head = Path().apply {
            moveTo(x(16f), y(63f))
            cubicTo(x(15f), y(47f), x(27f), y(36f), x(44f), y(35f))
            cubicTo(x(52f), y(34.5f), x(60f), y(35.5f), x(67f), y(37.5f))
            cubicTo(x(78f), y(40.5f), x(86f), y(47f), x(87f), y(56f))
            lineTo(x(87f), y(66f))
            cubicTo(x(86f), y(74f), x(73f), y(80f), x(52f), y(80f))
            cubicTo(x(31f), y(80f), x(16f), y(74f), x(16f), y(63f))
            close()
        }
        drawPath(
            path = head,
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFF9BE3BC), Color(0xFF58BF8A)),
                start = Offset(x(20f), y(35f)),
                end = Offset(x(70f), y(82f))
            )
        )
        drawPath(head, color = Color(0xFF22684B), style = Stroke(width = s * 0.028f))

        // ojos saltones
        val eyeY = y(32f)
        listOf(x(38f), x(58f)).forEachIndexed { i, cx ->
            val cy = if (i == 0) eyeY else y(31f)
            drawCircle(color = Color(0xFFA9EBC7), radius = s * 0.098f, center = Offset(cx, cy))
            drawCircle(
                color = Color(0xFF22684B),
                radius = s * 0.098f,
                center = Offset(cx, cy),
                style = Stroke(width = s * 0.024f)
            )
            val eyeH = s * 0.12f * eyeScale
            drawOval(
                color = Color.White,
                topLeft = Offset(cx - s * 0.062f, cy - eyeH / 2f),
                size = Size(s * 0.124f, eyeH)
            )
            drawOval(
                color = Color(0xFF15382A),
                topLeft = Offset(cx - s * 0.030f, cy - eyeH * 0.29f),
                size = Size(s * 0.060f, eyeH * 0.58f)
            )
        }

        // nariz
        drawCircle(color = Color(0xFF22684B), radius = s * 0.017f, center = Offset(x(81f), y(45.5f)))
        drawCircle(color = Color(0xFF22684B), radius = s * 0.017f, center = Offset(x(78f), y(49f)))

        // cremallera de la boca
        val mouthY = y(61f)
        drawLine(
            color = Color(0xFF1F5C43),
            start = Offset(x(24f), mouthY + y(1f)),
            end = Offset(x(84f), mouthY - y(1f)),
            strokeWidth = s * 0.03f,
            cap = StrokeCap.Round
        )

        // dientes alternos
        val teeth = listOf(30f, 39f, 48f, 57f, 66f)
        teeth.forEachIndexed { idx, tx ->
            val above = idx % 2 == 0
            val ty = if (above) mouthY - y(6.2f) else mouthY - y(0.4f)
            drawRoundRect(
                color = Color(0xFFFDFDFC),
                topLeft = Offset(x(tx), ty),
                size = Size(s * 0.052f, s * 0.052f),
                cornerRadius = CornerRadius(s * 0.012f)
            )
            drawRoundRect(
                color = Color(0xFF3C4A43),
                topLeft = Offset(x(tx), ty),
                size = Size(s * 0.052f, s * 0.052f),
                cornerRadius = CornerRadius(s * 0.012f),
                style = Stroke(width = s * 0.006f)
            )
        }

        // cursor de la cremallera
        val sliderX = x(72f)
        drawRoundRect(
            color = Color(0xFFFF8C5A),
            topLeft = Offset(sliderX, mouthY - y(8.5f)),
            size = Size(s * 0.10f, s * 0.17f),
            cornerRadius = CornerRadius(s * 0.03f)
        )
        drawRoundRect(
            color = Color(0xFF1F5C43),
            topLeft = Offset(sliderX, mouthY - y(8.5f)),
            size = Size(s * 0.10f, s * 0.17f),
            cornerRadius = CornerRadius(s * 0.03f),
            style = Stroke(width = s * 0.016f)
        )

        // tirador
        rotate(degrees = pullAngle, pivot = Offset(sliderX + s * 0.05f, mouthY + y(9f))) {
            drawRoundRect(
                color = Color(0xFFFFB088),
                topLeft = Offset(sliderX + s * 0.022f, mouthY + y(8f)),
                size = Size(s * 0.058f, s * 0.17f),
                cornerRadius = CornerRadius(s * 0.028f)
            )
            drawRoundRect(
                color = Color(0xFF1F5C43),
                topLeft = Offset(sliderX + s * 0.022f, mouthY + y(8f)),
                size = Size(s * 0.058f, s * 0.17f),
                cornerRadius = CornerRadius(s * 0.028f),
                style = Stroke(width = s * 0.016f)
            )
        }
    }
}

// =====================================================================
//  Piezas de interfaz reutilizables
// =====================================================================

@Composable
fun LokkoSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    palette: LokkoPalette,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(width = 52.dp, height = 30.dp)
            .clip(RoundedCornerShape(50))
            .background(if (checked) palette.accent else palette.trackOff)
            .border(
                width = 1.dp,
                color = if (checked) Color.Transparent else palette.divider,
                shape = RoundedCornerShape(50)
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onCheckedChange(!checked) }
            .padding(3.dp)
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .align(if (checked) Alignment.CenterEnd else Alignment.CenterStart)
                .clip(CircleShape)
                .background(Color.White)
        )
    }
}

@Composable
fun PillTab(
    icon: ImageVector,
    text: String,
    selected: Boolean,
    palette: LokkoPalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg = if (selected) palette.accent else Color.Transparent
    val fg = if (selected) palette.onAccent else palette.textSecondary
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(15.dp))
            .background(bg)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(vertical = 7.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = text,
            tint = fg,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = text,
            color = fg,
            fontSize = 10.sp,
            lineHeight = 11.sp,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold
        )
    }
}

@Composable
fun DisguiseIcon(mode: DisguiseMode, size: Dp = 52.dp, modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(mode.iconRes),
        contentDescription = mode.label,
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.28f))
    )
}

/** Icono real de una app instalada, cargado de forma asíncrona. */
@Composable
fun InstalledAppIcon(packageName: String, size: Dp = 42.dp) {
    val context = LocalContext.current
    val bitmap = androidx.compose.runtime.remember(packageName) {
        runCatching {
            val pm = context.packageManager
            val drawable = pm.getApplicationIcon(packageName)
            drawable.toBitmap(
                width = (size.value * 3).toInt().coerceAtLeast(96),
                height = (size.value * 3).toInt().coerceAtLeast(96)
            ).asImageBitmap()
        }.getOrNull()
    }

    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.28f))
            .background(Color.White.copy(alpha = 0.001f)),
        contentAlignment = Alignment.Center
    ) {
        if (bitmap != null) {
            Image(
                painter = BitmapPainter(bitmap),
                contentDescription = null,
                modifier = Modifier.size(size)
            )
        } else {
            Box(
                modifier = Modifier
                    .size(size)
                    .clip(RoundedCornerShape(size * 0.28f))
                    .background(Color(0xFFD9C7BA)),
                contentAlignment = Alignment.Center
            ) {
                Text("?", color = Color(0xFF6B5445), fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun LabelPair(title: String, subtitle: String, palette: LokkoPalette, titleSize: Int = 13) {
    Column {
        Text(title, color = palette.textPrimary, fontSize = titleSize.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(2.dp))
        Text(subtitle, color = palette.textSecondary, fontSize = (titleSize - 2).sp)
    }
}

@Composable
fun StatusPill(active: Boolean, palette: LokkoPalette, activeLabel: String = "Activo", idleLabel: String = "Inactivo") {
    val bg = if (active) palette.success.copy(alpha = if (palette.isNight) 0.24f else 0.16f) else palette.divider
    val fg = if (active) palette.success else palette.textSecondary
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text = if (active) activeLabel else idleLabel,
            color = fg,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
        )
    }
}
