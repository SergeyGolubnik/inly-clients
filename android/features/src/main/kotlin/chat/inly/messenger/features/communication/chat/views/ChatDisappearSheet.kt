/*
 * ChatDisappearSheet.kt
 * Inly Android · Features · Общение · Чат · Вид
 *
 * Что делает: лист «Исчезающие сообщения»: пояснение и четыре срока — выкл., 1 день, 7 дней, 30 дней; текущий отмечен
 * галочкой и цветом акцента.
 * Зачем: таймер стирает новые сообщения у всех и виден собеседнику (C-0068, ADR-075), поэтому срок выбирается
 * отдельным листом, а закрытие смахиванием ничего не меняет.
 * Связи: ChatUiState.disappearTimer/canChangeTimer, ChatHeaderActions; кит — InlyBottomSheet, InlyHintText, InlyText,
 * InlyIconImage, InlyQuietButton; сроки и подписи — DisappearLabels. Аналог на iOS — ContactChatView (лист таймера).
 */

package chat.inly.messenger.features.communication.chat.views

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.buttons.InlyQuietButton
import chat.inly.messenger.designsystem.components.content.InlyIconImage
import chat.inly.messenger.designsystem.components.layout.InlyBottomSheet
import chat.inly.messenger.designsystem.components.text.InlyHintText
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.text.resolve
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.features.communication.chat.presentation.DisappearLabels

/**
 * Лист выбора таймера исчезающих сообщений (C-0068).
 *
 * @param current текущий срок чата, секунды; `0` — выключен.
 * @param onPick срок выбран: касание варианта отдаёт его секунды.
 * @param onDismiss лист закрыт без изменений.
 */
@Composable
internal fun ChatDisappearSheet(
    current: Int,
    onPick: (Int) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    InlyBottomSheet(
        title = stringResource(R.string.chat_disappear_title),
        onDismiss = onDismiss,
        modifier = modifier,
        scrolls = true,
    ) {
        InlyHintText(text = stringResource(R.string.chat_disappear_hint))
        DisappearLabels.CHOICES.forEach { seconds ->
            ChoiceRow(seconds = seconds, checked = seconds == current, onPick = onPick)
        }
        InlyQuietButton(
            title = stringResource(R.string.common_action_cancel),
            onClick = onDismiss,
            fullWidth = true,
        )
    }
}

/** Строка срока [seconds]: подпись, у выбранного — галочка и цвет акцента; касание отдаёт срок в [onPick]. */
@Composable
private fun ChoiceRow(seconds: Int, checked: Boolean, onPick: (Int) -> Unit) {
    // Палитра темы: выбранный срок — акцентом, остальные — основным текстом.
    val colors = InlyTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = InlySize.formRow)
            .clickable(role = Role.RadioButton) { onPick(seconds) },
        horizontalArrangement = Arrangement.spacedBy(InlySpacing.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        InlyText(
            text = DisappearLabels.label(seconds).resolve(),
            modifier = Modifier.weight(1f),
            color = if (checked) colors.accent else colors.textPrimary,
        )
        // Место галочки есть у всех сроков: подписи стоят ровно.
        Box(modifier = Modifier.size(InlySize.icon)) {
            if (checked) {
                InlyIconImage(icon = InlyIcon.CHECKMARK, contentDescription = null, tint = colors.accent)
            }
        }
    }
}

@InlyPreviews
@Composable
private fun ChatDisappearSheetPreview() {
    InlyTheme {
        ChatDisappearSheet(current = DisappearLabels.WEEK, onPick = {}, onDismiss = {})
    }
}
