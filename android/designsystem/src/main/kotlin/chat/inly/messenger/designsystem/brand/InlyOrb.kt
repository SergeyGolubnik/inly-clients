/*
 * InlyOrb.kt
 * Inly Android · Кит «Sova» · Бренд
 *
 * Что делает: рисует на Canvas один кадр «шара разговора»: свечение, два пунктирных кольца навстречу друг другу,
 * волну, дугу-радар и ядро.
 * Зачем: образ идущего разговора там, где сова слишком мелка или нужен обезличенный индикатор; анимацию задаёт
 * вызывающий, меняя параметры кадра.
 * Связи: цвет по умолчанию — акцент темы; аналог iOS — InlyOrb.swift (там — экран машины).
 */

@file:Suppress("MagicNumber") // чертёж шара: числа — доли стороны квадрата, как на iOS

package chat.inly.messenger.designsystem.brand

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing

/**
 * Шар разговора (один кадр). `intensity` — яркость 0…1; `rotationDegrees` — поворот внешнего кольца (внутреннее
 * идёт навстречу в полтора раза быстрее); `pulse` — масштаб ядра; `ripple` — волна от ядра к краю 0…1 (`null` —
 * без волны); `sweepDegrees` — положение дуги-радара (`null` — без радара).
 */
@Composable
public fun InlyOrb(
    modifier: Modifier = Modifier,
    tint: Color = InlyTheme.colors.accent,
    size: Dp = InlySize.orb,
    intensity: Float = 1f,
    rotationDegrees: Float = 0f,
    pulse: Float = 1f,
    ripple: Float? = null,
    sweepDegrees: Float? = null,
) {
    // Тёмная подложка кольца: даёт контур на светлой теме.
    val backdrop = InlyTheme.colors.screenBackground
    // Яркость в допустимых пределах: от неё считаются все прозрачности.
    val glow = intensity.coerceIn(0f, 1f)
    Canvas(modifier = modifier.size(size)) {
        // Сторона шара в пикселях.
        val side = size.toPx()
        drawGlowAndRings(side = side, tint = tint, backdrop = backdrop, glow = glow, rotationDegrees = rotationDegrees)
        if (ripple != null) {
            // Волна от ядра: расширяется и гаснет.
            drawCircle(
                color = tint.copy(alpha = ((1 - ripple) * 0.85f * glow).coerceIn(0f, 1f)),
                radius = side * (0.3f + 0.62f * ripple) / 2,
                style = Stroke(width = side * 0.03f),
            )
        }
        if (sweepDegrees != null) {
            // Дуга-радар: пятая часть окружности.
            val diameter = side * 0.67f
            rotate(degrees = sweepDegrees) {
                drawArc(
                    color = tint,
                    startAngle = 0f,
                    sweepAngle = 72f,
                    useCenter = false,
                    topLeft = Offset((side - diameter) / 2, (side - diameter) / 2),
                    size = Size(diameter, diameter),
                    style = Stroke(width = side * 0.05f, cap = StrokeCap.Round),
                )
            }
        }
        drawCore(side = side, tint = tint, glow = glow, pulse = pulse)
    }
}

/** Свечение, подложка и два пунктирных кольца: внешнее повёрнуто на `rotationDegrees`, внутреннее — навстречу. */
private fun DrawScope.drawGlowAndRings(side: Float, tint: Color, backdrop: Color, glow: Float, rotationDegrees: Float) {
    drawCircle(
        brush = Brush.radialGradient(
            0.16f to tint.copy(alpha = 0.55f * glow),
            1f to tint.copy(alpha = 0f),
            radius = side * 0.5f,
        ),
        radius = side * 0.5f,
    )
    drawCircle(color = backdrop.copy(alpha = 0.45f), radius = side * 0.39f, style = Stroke(width = side * 0.06f))
    rotate(degrees = rotationDegrees) {
        drawCircle(
            color = tint.copy(alpha = 0.95f * glow),
            radius = side * 0.39f,
            style = Stroke(
                width = side * 0.035f,
                cap = StrokeCap.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(side * 0.13f, side * 0.06f)),
            ),
        )
    }
    rotate(degrees = -rotationDegrees * 1.5f) {
        drawCircle(
            color = tint.copy(alpha = 0.75f * glow),
            radius = side * 0.28f,
            style = Stroke(
                width = side * 0.018f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(side * 0.04f, side * 0.05f)),
            ),
        )
    }
}

/** Ядро: белая сердцевина, переходящая в цвет шара; `pulse` — масштаб («дыхание»). */
private fun DrawScope.drawCore(side: Float, tint: Color, glow: Float, pulse: Float) {
    // Радиус ядра с учётом «дыхания».
    val radius = side * 0.17f * pulse
    drawCircle(
        brush = Brush.radialGradient(listOf(Color.White, tint, tint.copy(alpha = 0.25f)), radius = radius),
        radius = radius,
        alpha = 0.55f + 0.45f * glow,
    )
}

@InlyPreviews
@Composable
private fun InlyOrbPreview() {
    InlyPreviewSurface {
        Row(horizontalArrangement = Arrangement.spacedBy(InlySpacing.m)) {
            InlyOrb()
            InlyOrb(
                tint = InlyTheme.colors.languageUser,
                intensity = 0.7f,
                rotationDegrees = 40f,
                pulse = 1.2f,
                ripple = 0.5f,
                sweepDegrees = 120f,
            )
        }
    }
}
