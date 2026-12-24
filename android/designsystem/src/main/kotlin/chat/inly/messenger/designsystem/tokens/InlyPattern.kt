/*
 * InlyPattern.kt
 * Inly · Кит · Токены · Фирменный фон
 *
 * Что делает: рисует фон экрана, два мягких пятна акцента по углам и узор «Контур» бесшовной плиткой.
 * Зачем: один фон у Android и десктопа; на iOS тот же рисунок — InlyBackdrop.swift.
 * Связи: плитка drawable/inly_pattern.xml, её собирает design/pattern/build.py. Без Android API: файл компилирует и
 * десктоп.
 */

package chat.inly.messenger.designsystem.tokens

import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.DrawResult
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.painter.Painter
import kotlin.math.roundToInt

/** Насколько виден узор: в чате ярче, на экранах со списками и формами тише, чтобы не спорить с текстом. */
public enum class InlyPattern(internal val alpha: Float) {
    /** Списки, формы, настройки. */
    SCREEN(0.07f),

    /** Переписка и канал. */
    CHAT(0.13f),
}

/** Готовая плитка: одна на приложение, перерисовывается только при смене темы или плотности экрана. */
private object PatternTile {
    private var key: Any? = null
    private var brush: ShaderBrush? = null

    /** Кисть с плиткой [painter] цвета [ink]. */
    fun brush(scope: CacheDrawScope, painter: Painter, ink: Color): ShaderBrush {
        val wanted = Triple(scope.density, ink, painter.intrinsicSize)
        brush?.takeIf { key == wanted }?.let { return it }
        // Целое число пикселей: иначе на стыке плиток видна щель.
        val width = painter.intrinsicSize.width.roundToInt()
        val height = painter.intrinsicSize.height.roundToInt()
        val image = ImageBitmap(width, height)
        val size = Size(width.toFloat(), height.toFloat())
        CanvasDrawScope().draw(scope, scope.layoutDirection, Canvas(image), size) {
            with(painter) { draw(size, colorFilter = ColorFilter.tint(ink)) }
        }
        return ShaderBrush(ImageShader(image, TileMode.Repeated, TileMode.Repeated)).also {
            key = wanted
            brush = it
        }
    }
}

/** Фон [background] с пятнами и узором цвета [ink]; [tile] — плитка узора. */
public fun CacheDrawScope.drawInlyBackdrop(
    tile: Painter,
    background: Color,
    ink: Color,
    pattern: InlyPattern,
): DrawResult {
    // Пятна: в тёмной теме чуть ярче, чтобы их было видно.
    val glow = if (background.luminance() < DARK_LUMINANCE) GLOW_DARK else GLOW_LIGHT
    val radius = (maxOf(size.width, size.height) * GLOW_RADIUS).coerceAtLeast(1f)
    val top = Brush.radialGradient(listOf(ink.copy(alpha = glow), Color.Transparent), Offset.Zero, radius)
    val bottom = Brush.radialGradient(
        colors = listOf(ink.copy(alpha = glow * GLOW_BOTTOM), Color.Transparent),
        center = Offset(size.width, size.height),
        radius = radius,
    )
    val lines = PatternTile.brush(this, tile, ink)
    return onDrawBehind {
        drawRect(background)
        drawRect(top)
        drawRect(bottom)
        drawRect(lines, alpha = pattern.alpha)
    }
}

private const val DARK_LUMINANCE = 0.5f
private const val GLOW_DARK = 0.12f
private const val GLOW_LIGHT = 0.07f
private const val GLOW_BOTTOM = 0.7f
private const val GLOW_RADIUS = 0.6f
