/*
 * InlyMark.kt
 * Inly Android · Кит «Sova» · Бренд
 *
 * Что делает: рисует знак Inly «Диалог» — два облачка сообщения внахлёст с зазором между ними (ADR-035).
 * Зачем: знак Inly стоит там, где раньше была сова Совы: шапка листа уведомлений, галерея кита. Цвет — акцент темы,
 * зазор вырезается из знака, поэтому он всегда цветом фона экрана и не зависит от темы.
 * Связи: геометрия — drawable/inly_mark.xml (копия путей значка приложения); использует PushConsentHeader.
 */

@file:Suppress("MagicNumber") // чертёж знака: числа — координаты в сетке 1024 × 1024 из значка приложения

package chat.inly.messenger.designsystem.brand

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import chat.inly.messenger.designsystem.R
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlySize

/** Сторона сетки знака: координаты путей — из значка приложения 1024 × 1024. */
private const val MARK_GRID = 1024f

/** Второе облачко в сетке: левый край. */
private const val SECOND_CLOUD_LEFT = 372f

/** Второе облачко в сетке: верхний край. */
private const val SECOND_CLOUD_TOP = 438f

/** Второе облачко в сетке: ширина. */
private const val SECOND_CLOUD_WIDTH = 452f

/** Второе облачко в сетке: высота. */
private const val SECOND_CLOUD_HEIGHT = 238f

/** Второе облачко в сетке: радиус скругления прямоугольника. */
private const val SECOND_CLOUD_RADIUS = 104f

/** Толщина зазора вокруг второго облачка: та же, что обводка фона у значка приложения. */
private const val GAP_WIDTH = 88f

/** Хвостик второго облачка в сетке (путь из значка приложения). */
private val SECOND_TAIL = floatArrayOf(610.663f, 658.454f, 732.854f, 780.444f, 707.044f, 609.722f)

/**
 * Знак Inly: `size` — сторона квадрата знака, `color` — цвет облачков (по умолчанию акцент темы). Знак декоративный:
 * имя приложения рядом читает текст, TalkBack знак пропускает.
 */
@Composable
public fun InlyMark(
    modifier: Modifier = Modifier,
    size: Dp = InlySize.markHeader,
    color: Color = InlyTheme.colors.accent,
) {
    Box(
        modifier = modifier
            .size(size)
            // Свой слой: вырез зазора чистит только знак, а не фон экрана под ним.
            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
            .clearAndSetSemantics { },
    ) {
        Image(
            painter = painterResource(R.drawable.inly_mark),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            colorFilter = ColorFilter.tint(color),
        )
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Масштаб сетки знака к его стороне на экране.
            val k = this.size.width / MARK_GRID
            // Второе облачко поверх знака: зазор режется по его контуру и потом закрывается заливкой.
            val cloudTopLeft = Offset(SECOND_CLOUD_LEFT * k, SECOND_CLOUD_TOP * k)
            val cloudSize = Size(SECOND_CLOUD_WIDTH * k, SECOND_CLOUD_HEIGHT * k)
            val cloudRadius = CornerRadius(SECOND_CLOUD_RADIUS * k)
            // Обводка цветом фона: половина ширины уходит наружу — это и есть зазор между облачками.
            drawRoundRect(
                color = Color.Black,
                topLeft = cloudTopLeft,
                size = cloudSize,
                cornerRadius = cloudRadius,
                style = Stroke(width = GAP_WIDTH * k),
                blendMode = BlendMode.Clear,
            )
            // Своё облачко целиком: срезанная половина обводки возвращается на место.
            drawRoundRect(color = color, topLeft = cloudTopLeft, size = cloudSize, cornerRadius = cloudRadius)
            // Хвостик второго облачка: он лежит поверх зазора, как в значке приложения.
            val points = SECOND_TAIL
            drawPath(
                path = Path().apply {
                    moveTo(points[0] * k, points[1] * k)
                    lineTo(points[2] * k, points[3] * k)
                    lineTo(points[4] * k, points[5] * k)
                    close()
                },
                color = color,
            )
        }
    }
}

@InlyPreviews
@Composable
private fun InlyMarkPreview() {
    InlyPreviewSurface {
        InlyMark()
        InlyMark(size = InlySize.markIllustration)
    }
}
