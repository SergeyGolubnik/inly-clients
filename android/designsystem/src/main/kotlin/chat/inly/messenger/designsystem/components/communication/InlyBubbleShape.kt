/*
 * InlyBubbleShape.kt
 * Inly Android · Кит «Sova» · Компоненты · Общение
 *
 * Что делает: контур пузыря сообщения «как в WhatsApp»: скруглённое тело и хвостик у верхнего угла со своей стороны
 * (своё — в конце строки, чужое — в начале); без хвостика — то же поле под него, чтобы пузыри стояли ровно.
 * Зачем: владелец 16.10 (iOS) — «сделай в сообщениях хвостики, они как раз ещё отодвинут пузыри от края». Один
 * замкнутый контур: полупрозрачная заливка своего пузыря не даёт шва между телом и хвостиком.
 * Связи: InlyMessageBubble; InlySize.bubbleTail и bubbleTailHeight, InlyRadius.banner. Аналог на iOS —
 * InlyBubbleShape.swift.
 */

package chat.inly.messenger.designsystem.components.communication

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyOpacity
import chat.inly.messenger.designsystem.tokens.InlyRadius
import chat.inly.messenger.designsystem.tokens.InlySize

/** Доля высоты хвостика, на которой стоит управляющая точка изгиба (как на iOS, 0,4). */
private const val TAIL_CURVE = 0.4f

/**
 * Контур пузыря с хвостиком.
 *
 * @property isMine своё сообщение: хвостик в конце строки (справа в LTR); чужое — в начале.
 * @property hasTail рисовать хвостик (первый пузырь подряд с этой стороны); без него остаётся поле под хвостик.
 */
public class InlyBubbleShape(private val isMine: Boolean, private val hasTail: Boolean = true) : Shape {
    /** Контур в поле [size]; в языках справа налево стороны меняются местами. */
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        // Хвостик справа на экране: своё в LTR или чужое в RTL.
        val onRight = isMine != (layoutDirection == LayoutDirection.Rtl)
        // Размеры хвостика и угла в пикселях.
        val tail = with(density) { InlySize.bubbleTail.toPx() }
        val tailHeight = with(density) { InlySize.bubbleTailHeight.toPx() }
        val corner = with(density) { InlyRadius.banner.toPx() }
        // Тело пузыря без поля хвостика: поле — справа, если хвостик справа, иначе слева.
        val bodyWidth = (size.width - tail).coerceAtLeast(0f)
        val body = if (onRight) Rect(0f, 0f, bodyWidth, size.height) else Rect(tail, 0f, size.width, size.height)
        // Радиус углов (не больше половины тела) и знак направления от тела к хвостику.
        val radius = minOf(corner, body.height / 2, body.width / 2)
        val sign = if (onRight) 1f else -1f
        // Бок тела со стороны хвостика, противоположный бок и острие хвостика в верхнем углу поля.
        val near = if (onRight) body.right else body.left
        val far = if (onRight) body.left else body.right
        val tip = if (onRight) size.width else 0f
        // Низ хвостика на боку тела.
        val tailBottom = minOf(body.top + tailHeight, body.bottom - radius)
        val path = Path()
        path.moveTo(far + sign * radius, body.top)
        if (hasTail) {
            path.lineTo(tip, 0f)
            path.quadraticTo(near + sign * tail * TAIL_CURVE, body.top + tailHeight * TAIL_CURVE, near, tailBottom)
        } else {
            path.lineTo(near - sign * radius, body.top)
            path.quadraticTo(near, body.top, near, body.top + radius)
        }
        path.lineTo(near, body.bottom - radius)
        path.quadraticTo(near, body.bottom, near - sign * radius, body.bottom)
        path.lineTo(far + sign * radius, body.bottom)
        path.quadraticTo(far, body.bottom, far, body.bottom - radius)
        path.lineTo(far, body.top + radius)
        path.quadraticTo(far, body.top, far + sign * radius, body.top)
        path.close()
        return Outline.Generic(path)
    }
}

@InlyPreviews
@Composable
private fun InlyBubbleShapePreview() {
    InlyPreviewSurface {
        // Три контура: своё с хвостиком, своё без хвостика, чужое с хвостиком.
        val mine = InlyTheme.colors.accent.copy(alpha = InlyOpacity.bannerFill)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Spacer(Modifier.size(width = 200.dp, height = 60.dp).background(mine, InlyBubbleShape(isMine = true)))
            Spacer(
                Modifier.size(width = 200.dp, height = 60.dp).background(mine, InlyBubbleShape(true, hasTail = false)),
            )
            Spacer(
                Modifier
                    .size(width = 200.dp, height = 60.dp)
                    .background(InlyTheme.colors.surfaceCard, InlyBubbleShape(isMine = false)),
            )
        }
    }
}
