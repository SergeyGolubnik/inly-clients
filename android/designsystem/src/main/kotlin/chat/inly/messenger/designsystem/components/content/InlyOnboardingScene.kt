/*
 * InlyOnboardingScene.kt
 * Inly Android · Кит «Sova» · Компоненты · Содержимое
 *
 * Что делает: рисует сцену страницы онбординга в поле 300 × 300 dp: двое внутри незамкнутого круга, QR-код со
 * звеном ссылки, устройство с замком в кольце, окно видео со звуковой волной.
 * Зачем: иллюстрации собраны из тех же токенов и иконок, что и интерфейс, и следуют теме; растровых картинок нет,
 * совы и цветов языков в сценах нет (B «Контур»).
 * Связи: сцены — InlyOnboardingSceneKind; в нужный размер сцену вписывает InlyOnboardingArtwork; аналог iOS —
 * InlyOnboardingScene.swift.
 */

@file:Suppress("MagicNumber") // чертёж сцены: числа — координаты и размеры в поле 300 × 300, как на макетах

package chat.inly.messenger.designsystem.components.content

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlySize

/** Сторона поля сцены в координатах чертежа, dp. */
private const val SCENE_SIDE = 300f

/** Толщина линии чертежа, dp. */
private const val LINE = 5f

/** Пиксели поля на единицу чертежа: поле сцены всегда 300 × 300 dp. */
private val DrawScope.unit: Float
    get() = size.minDimension / SCENE_SIDE

/** Точка чертежа ([x], [y]) от левого верхнего угла поля. */
private fun DrawScope.at(x: Float, y: Float): Offset = Offset(x * unit, y * unit)

/** Длина чертежа в пикселях поля. */
private fun DrawScope.span(value: Float): Float = value * unit

/** Иллюстрация страницы онбординга в поле 300 × 300 dp. Украшение: TalkBack её не читает. */
@Composable
public fun InlyOnboardingScene(scene: InlyOnboardingSceneKind, modifier: Modifier = Modifier) {
    // Сцена — рисунок на координатах: в языках справа налево она не зеркалится (интерфейс вокруг неё зеркалится).
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(modifier = modifier.size(InlySize.illustrationCanvas), contentAlignment = Alignment.Center) {
            when (scene) {
                InlyOnboardingSceneKind.PEOPLE -> PeopleScene()
                InlyOnboardingSceneKind.INVITE -> InviteScene()
                InlyOnboardingSceneKind.PRIVACY -> PrivacyScene()
                InlyOnboardingSceneKind.VIDEO -> VideoScene()
            }
        }
    }
}

/** Свои рядом: двое внутри незамкнутого круга. */
@Composable
private fun PeopleScene() {
    // Палитра темы: круг и двое своих.
    val colors = InlyTheme.colors
    Canvas(modifier = Modifier.size(InlySize.illustrationCanvas)) {
        // Незамкнутый круг: разрыв вверху справа, концы штриха скруглены.
        drawArc(
            color = colors.accent,
            startAngle = 300f,
            sweepAngle = 325f,
            useCenter = false,
            topLeft = at(40f, 40f),
            size = Size(span(220f), span(220f)),
            style = Stroke(width = span(LINE), cap = StrokeCap.Round),
        )
        // Двое внутри: первый акцентом, второй — вторичным цветом.
        person(color = colors.accent, centerX = 112f, centerY = 126f)
        person(color = colors.textSecondary, centerX = 188f, centerY = 126f)
    }
}

/** Без номера: карточка с QR-кодом и звеном ссылки рядом. */
@Composable
private fun InviteScene() {
    // Палитра темы: карточка, угловые узоры QR и звено ссылки.
    val colors = InlyTheme.colors
    Box(contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(InlySize.illustrationCanvas)) {
            // Карточка: заливка поверхности и обводка, как у плитки в интерфейсе.
            drawRoundRect(
                color = colors.surfaceCard,
                topLeft = at(38f, 54f),
                size = Size(span(150f), span(150f)),
                cornerRadius = CornerRadius(span(18f)),
            )
            drawRoundRect(
                color = colors.surfaceCardStroke,
                topLeft = at(38f, 54f),
                size = Size(span(150f), span(150f)),
                cornerRadius = CornerRadius(span(18f)),
                style = Stroke(width = span(2f)),
            )
            // Три угловых узора QR: акцентом, с полем цвета карточки внутри.
            qrFinder(finder = colors.accent, hole = colors.surfaceCard, x = 58f, y = 74f)
            qrFinder(finder = colors.accent, hole = colors.surfaceCard, x = 138f, y = 74f)
            qrFinder(finder = colors.accent, hole = colors.surfaceCard, x = 58f, y = 154f)
            // Поле точек: шаблон без случайности — рисунок одинаков на всех запусках.
            for (row in 0 until 13) {
                for (column in 0 until 13) {
                    // Точка ставится только в клетке данных: три крайние строки и столбца заняты узорами.
                    val isData = row > 2 && column > 2 && (row * 3 + column * 5) % 7 < 3
                    if (isData) {
                        drawRect(
                            color = colors.textSecondary,
                            topLeft = at(58f + column * 8f + 1.5f, 74f + row * 8f + 1.5f),
                            size = Size(span(5f), span(5f)),
                        )
                    }
                }
            }
        }
        // Звено ссылки — иконкой кита под наклоном, как знак ссылки в интерфейсе.
        InlyIconImage(
            icon = InlyIcon.LINK,
            contentDescription = null,
            modifier = Modifier
                .offset(x = 90.dp, y = 82.dp)
                .rotate(-45f),
            tint = colors.accent,
            size = 64.dp,
        )
    }
}

/** Переписка у вас: устройство в кольце с замком на плашке акцента. */
@Composable
private fun PrivacyScene() {
    // Палитра темы: кольцо, устройство и знак замка.
    val colors = InlyTheme.colors
    Box(contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(InlySize.illustrationCanvas)) {
            // Кольцо вокруг устройства: тонкая замкнутая обводка.
            drawCircle(
                color = colors.surfaceCardStroke,
                radius = span(112f),
                center = at(150f, 150f),
                style = Stroke(width = span(6f)),
            )
            // Корпус устройства: поверхность с обводкой и скруглением, как телефон.
            drawRoundRect(
                color = colors.surfaceCard,
                topLeft = at(92f, 48f),
                size = Size(span(112f), span(200f)),
                cornerRadius = CornerRadius(span(24f)),
            )
            drawRoundRect(
                color = colors.surfaceCardStroke,
                topLeft = at(92f, 48f),
                size = Size(span(112f), span(200f)),
                cornerRadius = CornerRadius(span(24f)),
                style = Stroke(width = span(2f)),
            )
            // Переписка на экране устройства: реплики слева и справа, свои — акцентом.
            messageBubble(color = colors.textSecondary, left = 110f, top = 92f, width = 64f)
            messageBubble(color = colors.accent, left = 134f, top = 116f, width = 52f)
            messageBubble(color = colors.textSecondary, left = 110f, top = 140f, width = 58f)
            // Замок на плашке: акцентная плитка в правом нижнем углу устройства.
            drawRoundRect(
                color = colors.accent,
                topLeft = at(166f, 186f),
                size = Size(span(68f), span(68f)),
                cornerRadius = CornerRadius(span(20f)),
            )
        }
        // Знак замка — иконкой кита, цвет подписи на акценте.
        InlyIconImage(
            icon = InlyIcon.LOCK,
            contentDescription = null,
            modifier = Modifier.offset(x = 50.dp, y = 70.dp),
            tint = colors.onAccent,
            size = 36.dp,
        )
    }
}

/** Голос и видео: окно видео с треугольником и звуковая волна под ним. */
@Composable
private fun VideoScene() {
    // Палитра темы: окно кадра, треугольник «играть» и волна.
    val colors = InlyTheme.colors
    // Высоты столбиков звуковой волны, dp чертежа: ритм, а не ровный ряд.
    val wave = floatArrayOf(18f, 34f, 50f, 38f, 56f, 28f, 16f)
    Canvas(modifier = Modifier.size(InlySize.illustrationCanvas)) {
        // Окно видео: поверхность с обводкой акцента, скруглённая.
        drawRoundRect(
            color = colors.surfaceCard,
            topLeft = at(52f, 52f),
            size = Size(span(196f), span(132f)),
            cornerRadius = CornerRadius(span(16f)),
        )
        drawRoundRect(
            color = colors.accent,
            topLeft = at(52f, 52f),
            size = Size(span(196f), span(132f)),
            cornerRadius = CornerRadius(span(16f)),
            style = Stroke(width = span(4f)),
        )
        // Вершины треугольника «играть» в пикселях поля.
        val left = span(133f)
        val right = span(179f)
        val top = span(92f)
        val middle = span(118f)
        val bottom = span(144f)
        drawPath(
            path = Path().apply {
                moveTo(left, top)
                lineTo(right, middle)
                lineTo(left, bottom)
                close()
            },
            color = colors.accent,
        )
        // Звуковая волна: столбики разной высоты, середины на одной линии.
        wave.forEachIndexed { index, height ->
            drawRoundRect(
                color = colors.accent,
                topLeft = at(86f + index * 20f, 225f - height / 2f),
                size = Size(span(8f), span(height)),
                cornerRadius = CornerRadius(span(4f)),
            )
        }
    }
}

/** Силуэт человека чертежа: голова-круг и туловище под ней внахлёст. */
private fun DrawScope.person(color: Color, centerX: Float, centerY: Float) {
    drawCircle(color = color, radius = span(22f), center = at(centerX, centerY))
    drawRoundRect(
        color = color,
        topLeft = at(centerX - 37f, centerY + 18f),
        size = Size(span(74f), span(68f)),
        cornerRadius = CornerRadius(span(26f)),
    )
}

/** Угловой узор QR: квадрат [finder] с полем [hole] внутри. */
private fun DrawScope.qrFinder(finder: Color, hole: Color, x: Float, y: Float) {
    drawRect(color = finder, topLeft = at(x, y), size = Size(span(24f), span(24f)))
    drawRect(color = hole, topLeft = at(x + 4.5f, y + 4.5f), size = Size(span(15f), span(15f)))
}

/** Реплика переписки на экране устройства: плашка [width] × 16 dp цвета [color]. */
private fun DrawScope.messageBubble(color: Color, left: Float, top: Float, width: Float) {
    drawRoundRect(
        color = color,
        topLeft = at(left, top),
        size = Size(span(width), span(16f)),
        cornerRadius = CornerRadius(span(8f)),
    )
}

@InlyPreviews
@Composable
private fun InlyOnboardingScenePreview() {
    InlyPreviewSurface {
        InlyOnboardingScene(scene = InlyOnboardingSceneKind.PEOPLE)
        InlyOnboardingScene(scene = InlyOnboardingSceneKind.INVITE)
        InlyOnboardingScene(scene = InlyOnboardingSceneKind.PRIVACY)
        InlyOnboardingScene(scene = InlyOnboardingSceneKind.VIDEO)
    }
}
