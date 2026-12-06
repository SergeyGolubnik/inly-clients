/*
 * InlyVoiceHoldButton.kt
 * Inly Android · Кит «Sova» · Компоненты · Общение
 *
 * Что делает: кнопка записи: микрофон голосового или камера видеокружка (C-0054); палец лёг — запись началась; влево
 * дальше порога — отмена; вверх дальше порога — замок; отпустили — отправка (если не отмена и не замок).
 * Зачем: «удержать, чтобы записать» как в WhatsApp (ADR-0037 iOS); запись начинается с касания, а не после жеста, —
 * иначе короткое удержание не засчитывалось (ERR-0237 iOS).
 * Связи: рисует InlyComposer; данные — InlyVoiceControl.
 */

package chat.inly.messenger.designsystem.components.communication

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import chat.inly.messenger.designsystem.components.content.InlyIconImage
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlyRadius
import chat.inly.messenger.designsystem.tokens.InlySize

/** Дальность жеста «влево — отмена», dp. */
private val cancelDistance = 80.dp

/** Дальность жеста «вверх — замок», dp. */
private val lockDistance = 64.dp

/** Кнопка записи: голосовое или видеокружок ([voice], [InlyVoiceControl.videoMode]); жесты и команды — [voice]. */
@Composable
public fun InlyVoiceHoldButton(voice: InlyVoiceControl, modifier: Modifier = Modifier) {
    // Актуальные команды: жест живёт дольше одной перекомпоновки.
    val current by rememberUpdatedState(voice)
    val colors = InlyTheme.colors
    Box(
        modifier = modifier
            .size(InlySize.touchTarget)
            .background(if (voice.isRecording) colors.accent else colors.surfaceCard, InlyRadius.circle)
            .pointerInput(Unit) {
                // Пороги в пикселях.
                val cancelPx = cancelDistance.toPx()
                val lockPx = lockDistance.toPx()
                awaitEachGesture { holdOnce({ current }, cancelPx, lockPx) }
            },
        contentAlignment = Alignment.Center,
    ) {
        InlyIconImage(
            icon = if (voice.videoMode) InlyIcon.VIDEO else InlyIcon.TALK,
            contentDescription = label(voice),
            tint = if (voice.isRecording) colors.onAccent else colors.textSecondary,
        )
    }
}

/** Подпись кнопки для TalkBack: что записывает и как переключить режим. */
private fun label(voice: InlyVoiceControl): String =
    listOf(voice.recordLabel, voice.modeLabel).filter(String::isNotBlank).joinToString(". ")

/** Одно удержание: касание начинает запись, жест решает её судьбу, отпускание — отправка. */
private suspend fun AwaitPointerEventScope.holdOnce(current: () -> InlyVoiceControl, cancelPx: Float, lockPx: Float) {
    // Касание, с которого началась запись.
    val down = awaitFirstDown(requireUnconsumed = false)
    current().onStart()
    // Жест уже закончился отменой или замком.
    var handled = false
    do {
        // Событие, его палец и смещение от точки касания.
        val event = awaitPointerEvent(PointerEventPass.Main)
        val change = event.changes.first()
        val dx = change.position.x - down.position.x
        val dy = change.position.y - down.position.y
        if (!handled && dx < -cancelPx) {
            handled = true
            current().onCancel()
        } else if (!handled && dy < -lockPx) {
            handled = true
            current().onLock()
        }
        change.consume()
    } while (event.changes.any { it.pressed })
    if (!handled) current().onFinish()
}

@InlyPreviews
@Composable
private fun InlyVoiceHoldButtonPreview() {
    // Команды образца для превью.
    val idle = InlyVoiceControl("Record", "Slide to cancel", "Lock", "Delete", "Send", {}, {}, {}, {})
    InlyPreviewSurface {
        InlyVoiceHoldButton(idle)
        InlyVoiceHoldButton(idle.copy(isRecording = true, elapsed = "0:07"))
    }
}
