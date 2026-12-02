/*
 * PinEntryContent.kt
 * Inly Android · Блокировка · Подвью
 *
 * Что делает: экран ввода кода: замок, заголовок, точки, сообщение, клавиатура и место для кнопок снизу.
 * Зачем: один вид для экрана блокировки и задания, смены и выключения кода в Настройках (C-0047).
 * Связи: InlyPinDots, InlyPinPad (кит); родители — AppLockScreen, PinFlowDialog.
 */

package chat.inly.messenger.features.lock

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.content.InlyIconImage
import chat.inly.messenger.designsystem.components.lock.InlyPinDots
import chat.inly.messenger.designsystem.components.lock.InlyPinPad
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.services.lock.APP_LOCK_PIN_LENGTH

/**
 * Ввод кода: [title], [filled] введённых цифр, [message] под точками; [enabled] = false — пауза.
 * [footer] — кнопки под клавиатурой.
 */
@Composable
internal fun PinEntryContent(
    title: String,
    filled: Int,
    message: PinMessage?,
    onDigit: (Char) -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    footer: @Composable ColumnScope.() -> Unit = {},
) {
    // Палитра темы.
    val colors = InlyTheme.colors
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.screenBackground)
            .safeDrawingPadding()
            .padding(InlySpacing.screen),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(InlySpacing.l, Alignment.CenterVertically),
    ) {
        InlyIconImage(icon = InlyIcon.LOCK, contentDescription = null, tint = colors.accent, size = InlySize.pinKey)
        InlyText(text = title, style = InlyTheme.typography.sheetTitle, textAlign = TextAlign.Center)
        InlyPinDots(filled = filled, length = APP_LOCK_PIN_LENGTH, error = message != null)
        InlyText(
            text = message?.text().orEmpty(),
            style = InlyTheme.typography.footnote,
            color = colors.error,
            textAlign = TextAlign.Center,
        )
        InlyPinPad(
            onDigit = onDigit,
            onDelete = onDelete,
            deleteDescription = stringResource(R.string.lock_action_delete),
            enabled = enabled,
        )
        footer()
    }
}

@InlyPreviews
@Composable
private fun PinEntryContentPreview() {
    InlyTheme {
        PinEntryContent(
            title = stringResource(R.string.lock_title_enter),
            filled = 2,
            message = PinMessage.Wrong(3),
            onDigit = {},
            onDelete = {},
        )
    }
}
