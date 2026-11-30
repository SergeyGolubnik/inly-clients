/*
 * ChatDeleteCandidate.kt
 * Inly Android · Общение · Чаты · Модель
 *
 * Что делает: описывает чат, который пользователь хочет удалить: идентификатор и имя для вопроса «Удалить чат с …?».
 * Зачем: вопрос показывается до удаления, поэтому состояние вкладки хранит выбранный чат.
 * Связи: хранит ChatsUiState; задаёт ChatsViewModel; читает ChatsScreen.
 */

package chat.inly.messenger.features.communication.chats

import androidx.compose.runtime.Immutable
import chat.inly.messenger.core.l10n.UiText

/**
 * Чат, ожидающий ответа на вопрос об удалении.
 *
 * @property id идентификатор контакта.
 * @property title имя в вопросе.
 */
@Immutable
public data class ChatDeleteCandidate(val id: String, val title: UiText)
