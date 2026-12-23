/*
 * InlyHoldButton.kt
 * Inly Android · Дизайн-система · Кнопки
 *
 * Что делает: круглая красная кнопка, которая срабатывает только после удержания; кольцо показывает, сколько осталось.
 * Зачем: SOS не должен уйти от касания в кармане (C-0117, ADR-108).
 * Связи: рисует SosScreen; на iOS — SosHoldButton.
 */

package chat.inly.messenger.designsystem.components.buttons

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyRadius
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing
import kotlinx.coroutines.launch

/**
 * Кнопка удержания с надписью [title].
 *
 * @param label название для программы чтения с экрана.
 * @param holdMillis сколько держать.
 * @param onHeld удержали до конца.
 * @param onAccessibleClick двойное касание TalkBack: удержать кнопку с ним нельзя.
 */
@Composable
public fun InlyHoldButton(
    title: String,
    label: String,
    holdMillis: Int,
    onHeld: () -> Unit,
    onAccessibleClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = InlyTheme.colors
    // Доля удержания: кольцо и срабатывание считаются по одному значению.
    val progress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val held by rememberUpdatedState(onHeld)
    Box(
        modifier = modifier
            .size(InlySize.illustrationMin)
            .clip(InlyRadius.circle)
            .background(colors.error)
            .clearAndSetSemantics {
                contentDescription = label
                role = Role.Button
                onClick {
                    onAccessibleClick()
                    true
                }
            }
            .pointerInput(holdMillis) {
                detectTapGestures(
                    onPress = {
                        val fill = scope.launch {
                            progress.snapTo(0f)
                            progress.animateTo(1f, tween(holdMillis, easing = LinearEasing))
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            held()
                        }
                        tryAwaitRelease()
                        // Отпустили раньше: ничего не случилось.
                        fill.cancel()
                        scope.launch { progress.snapTo(0f) }
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val width = InlySpacing.s.toPx()
            drawArc(
                color = colors.onAccentDeep,
                startAngle = TOP,
                sweepAngle = FULL * progress.value,
                useCenter = false,
                topLeft = Offset(width, width),
                size = Size(size.width - width * 2, size.height - width * 2),
                style = Stroke(width, cap = StrokeCap.Round),
            )
        }
        InlyText(
            text = title,
            style = InlyTheme.typography.screenTitle,
            color = colors.onAccentDeep,
            modifier = Modifier.padding(InlySpacing.l),
        )
    }
}

/** Кольцо заполняется с верхней точки. */
private const val TOP = -90f

/** Полный круг. */
private const val FULL = 360f

@InlyPreviews
@Composable
private fun InlyHoldButtonPreview() {
    InlyPreviewSurface {
        InlyHoldButton(stringResource(R.string.sos_title), stringResource(R.string.sos_send), 2_000, {}, {})
    }
}
