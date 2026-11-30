/*
 * InlyChatConfirmBar.kt
 * Inly Android · Кит «Sova» · Компоненты · Общение
 *
 * Что делает: полоса над полем ввода, когда Inly подготовила звонок или черновик: имя адресата, кнопка действия
 * («Позвонить» / «Открыть черновик») и «Отмена».
 * Зачем: звонок и сообщение выполняются только после «да»; в чате «да» — нажатие кнопки, а не фраза (владелец 16.10,
 * ADR-0041 iOS).
 * Связи: используют экран чата Inly; аналог на iOS — InlyChatConfirmBar.swift.
 */
package chat.inly.messenger.designsystem.components.communication

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import chat.inly.messenger.designsystem.components.buttons.InlyButtonSize
import chat.inly.messenger.designsystem.components.buttons.InlyPrimaryButton
import chat.inly.messenger.designsystem.components.buttons.InlyQuietButton
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlySpacing

/**
 * Полоса подтверждения: [subject] — кому, [confirmTitle] и [cancelTitle] — подписи кнопок, [icon] — значок действия,
 * [onConfirm] и [onCancel] — нажатия.
 */
@Composable
public fun InlyChatConfirmBar(
    subject: String,
    confirmTitle: String,
    cancelTitle: String,
    icon: InlyIcon,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = InlySpacing.l, vertical = InlySpacing.s),
        horizontalArrangement = Arrangement.spacedBy(InlySpacing.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        InlyText(
            text = subject,
            modifier = Modifier.weight(1f),
            style = InlyTheme.typography.subheadline,
            maxLines = 1,
        )
        InlyQuietButton(title = cancelTitle, onClick = onCancel)
        InlyPrimaryButton(title = confirmTitle, onClick = onConfirm, icon = icon, size = InlyButtonSize.COMPACT)
    }
}

@InlyPreviews
@Composable
private fun InlyChatConfirmBarPreview() {
    InlyPreviewSurface {
        InlyChatConfirmBar(
            subject = "Anna Novak",
            confirmTitle = "Call",
            cancelTitle = "Cancel",
            icon = InlyIcon.CALL,
            onConfirm = {},
            onCancel = {},
        )
    }
}
