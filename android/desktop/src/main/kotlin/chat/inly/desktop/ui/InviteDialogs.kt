/*
 * InviteDialogs.kt
 * Inly · Десктоп · Чаты · Диалоги
 *
 * Что делает: три диалога «Чатов» десктопа: «Пригласить» (ссылка, её QR и «Скопировать» в буфер обмена),
 * «Ввести код» (поле кода, «Готово», ошибка «Код не подошёл») и «Имя контакта» (C-0042: «Как записать?»).
 * Зачем: на телефоне приглашение — отдельный экран с QR, на десктопе хватает диалога; ссылку формирует сервер,
 * приложение её не собирает (ADR-041); QR — та же картинка, что на экране привязки (C-0042).
 * Связи: вызывают DesktopApp, ChatPane и DesktopAppState.createInvite/redeem/setLabel; строки — DesktopStrings.
 */
package chat.inly.desktop.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import chat.inly.desktop.InlyDesktop
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.designsystem.tokens.InlyTextStyle
import chat.inly.messenger.services.communication.CommunicationPreferences

/**
 * Диалог «Пригласить»: ссылка приглашения [url] (`null` — ещё создаётся), её QR и кнопка «Скопировать»
 * в буфер обмена.
 */
@Composable
fun InviteDialog(url: String?, onDismiss: () -> Unit) {
    // Палитра кита и буфер обмена системы.
    val colors = InlyDesktop.colors
    val clipboard = LocalClipboardManager.current
    // Ссылка уже скопирована: подпись кнопки это подтверждает.
    var copied by remember(url) { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceCard,
        title = {
            Text(
                text = DesktopStrings.inviteTitle,
                style = InlyDesktop.typography.style(InlyTextStyle.SHEET_TITLE),
                color = colors.textPrimary,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(InlySpacing.s)) {
                Text(
                    text = url ?: DesktopStrings.loading,
                    style = InlyDesktop.typography.style(InlyTextStyle.BODY),
                    color = if (url == null) colors.textSecondary else colors.textPrimary,
                )
                // QR той же ссылки: друг наводит камеру телефона и сразу попадает в Inly (C-0042).
                if (url != null) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(InlySpacing.s),
                    ) {
                        QrImage(url)
                        Text(
                            text = DesktopStrings.inviteQrHint,
                            style = InlyDesktop.typography.style(InlyTextStyle.FOOTNOTE),
                            color = colors.textSecondary,
                        )
                    }
                }
                if (copied) {
                    Text(
                        text = DesktopStrings.copied,
                        style = InlyDesktop.typography.style(InlyTextStyle.FOOTNOTE),
                        color = colors.accent,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (url != null) {
                    clipboard.setText(AnnotatedString(url))
                    copied = true
                }
            }, enabled = url != null) {
                Text(
                    text = DesktopStrings.copy,
                    style = InlyDesktop.typography.style(InlyTextStyle.CALLOUT),
                    color = colors.accent,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = DesktopStrings.close,
                    style = InlyDesktop.typography.style(InlyTextStyle.CALLOUT),
                    color = colors.textSecondary,
                )
            }
        },
    )
}

/**
 * Диалог «Ввести код»: поле [code] (правит [onCodeChange]), [error] — код не подошёл, [onSubmit] — «Готово»
 * (Enter отправляет так же).
 */
@Composable
fun CodeDialog(
    code: String,
    error: Boolean,
    onCodeChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onDismiss: () -> Unit,
) {
    // Палитра кита.
    val colors = InlyDesktop.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceCard,
        title = {
            Text(
                text = DesktopStrings.codeTitle,
                style = InlyDesktop.typography.style(InlyTextStyle.SHEET_TITLE),
                color = colors.textPrimary,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(InlySpacing.s)) {
                TextField(
                    value = code,
                    onValueChange = onCodeChange,
                    modifier = Modifier.fillMaxWidth().onPreviewKeyEvent { event ->
                        // Enter отправляет код, не закрывая поле.
                        val sends = event.type == KeyEventType.KeyDown && event.key == Key.Enter
                        if (sends) onSubmit()
                        sends
                    },
                    placeholder = {
                        Text(
                            text = DesktopStrings.codeHint,
                            style = InlyDesktop.typography.style(InlyTextStyle.BODY),
                            color = colors.textSecondary,
                        )
                    },
                    textStyle = InlyDesktop.typography.style(InlyTextStyle.BODY),
                    singleLine = true,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = colors.surfaceCard,
                        unfocusedContainerColor = colors.surfaceCard,
                        focusedIndicatorColor = if (error) colors.error else colors.accent,
                        unfocusedIndicatorColor = if (error) colors.error else colors.surfaceCardStroke,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary,
                        cursorColor = colors.accent,
                    ),
                )
                if (error) {
                    Text(
                        text = DesktopStrings.codeRejected,
                        style = InlyDesktop.typography.style(InlyTextStyle.FOOTNOTE),
                        color = colors.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onSubmit, enabled = code.isNotBlank()) {
                Text(
                    text = DesktopStrings.done,
                    style = InlyDesktop.typography.style(InlyTextStyle.CALLOUT),
                    color = colors.accent,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = DesktopStrings.close,
                    style = InlyDesktop.typography.style(InlyTextStyle.CALLOUT),
                    color = colors.textSecondary,
                )
            }
        },
    )
}

/**
 * Диалог имени контакта (C-0042): [title] — заголовок («Как записать?»), [initial] — записанное имя (пусто —
 * имени ещё нет), [onSave] — «Сохранить» или Enter, [onDismiss] — «Отмена». Тот же диалог открывают шапка чата
 * и сразу после ввода кода приглашения.
 */
@Composable
fun NameDialog(title: String, initial: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    // Палитра кита.
    val colors = InlyDesktop.colors
    // Введённое имя: начинается с записанного, длиннее предела имени в профиле не принимается.
    var value by remember(initial) { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceCard,
        title = {
            Text(
                text = title,
                style = InlyDesktop.typography.style(InlyTextStyle.SHEET_TITLE),
                color = colors.textPrimary,
            )
        },
        text = {
            TextField(
                value = value,
                onValueChange = { text -> value = text.take(CommunicationPreferences.MAX_NAME_LENGTH) },
                modifier = Modifier.fillMaxWidth().onPreviewKeyEvent { event ->
                    // Enter записывает имя, как кнопка «Сохранить».
                    val saves = event.type == KeyEventType.KeyDown && event.key == Key.Enter
                    if (saves) onSave(value.trim())
                    saves
                },
                textStyle = InlyDesktop.typography.style(InlyTextStyle.BODY),
                singleLine = true,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = colors.surfaceCard,
                    unfocusedContainerColor = colors.surfaceCard,
                    focusedIndicatorColor = colors.accent,
                    unfocusedIndicatorColor = colors.surfaceCardStroke,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary,
                    cursorColor = colors.accent,
                ),
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(value.trim()) }) {
                Text(
                    text = DesktopStrings.save,
                    style = InlyDesktop.typography.style(InlyTextStyle.CALLOUT),
                    color = colors.accent,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = DesktopStrings.cancel,
                    style = InlyDesktop.typography.style(InlyTextStyle.CALLOUT),
                    color = colors.textSecondary,
                )
            }
        },
    )
}
