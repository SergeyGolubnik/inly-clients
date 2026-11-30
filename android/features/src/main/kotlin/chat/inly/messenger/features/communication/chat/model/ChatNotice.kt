/*
 * ChatNotice.kt
 * Inly Android · Features · Общение · Чат
 *
 * Что делает: короткое уведомление над композером: файл нельзя отправить, микрофон запрещён; у некоторых — кнопка
 * «Открыть настройки».
 * Зачем: ошибки действий не открывают отдельных окон (владелец 15.10, iOS): полоса над композером с крестиком.
 * Связи: поле ChatUiState; создают контроллеры чата; рисует ChatBottomBar.
 */

package chat.inly.messenger.features.communication.chat.model

import androidx.compose.runtime.Immutable
import chat.inly.messenger.core.l10n.UiText

/**
 * Уведомление чата.
 *
 * @property text текст.
 * @property opensSettings кнопка полосы ведёт в системные настройки приложения (микрофон, камера).
 */
@Immutable
public data class ChatNotice(
    val text: UiText,
    val opensSettings: Boolean = false,
)
