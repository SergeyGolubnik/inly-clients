/*
 * ChatContext.kt
 * Inly Android · Features · Общение · Чат
 *
 * Что делает: общая основа контроллеров чата: контакт, сервисы, окружение, область корутин и локальное состояние;
 * помощники — найти сообщение, показать уведомление, поставить просьбу экрану, имя собеседника.
 * Зачем: ViewModel чата делится на небольшие контроллеры (предел класса в detekt), но все меняют одно локальное
 * состояние.
 * Связи: создаёт ChatViewModel; пользуются ChatComposer, ChatMessageMenu, ChatMessageDialogs, ChatAttachments,
 * ChatVoice, ChatSearch.
 */

package chat.inly.messenger.features.communication.chat

import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.features.communication.chat.model.ChatNotice
import chat.inly.messenger.features.communication.chat.model.ChatRequest
import chat.inly.messenger.features.communication.chat.presentation.noticeText
import chat.inly.messenger.features.communication.presentation.nameOf
import chat.inly.messenger.models.messages.ChatMessage
import chat.inly.messenger.services.messages.MessageFailure
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/**
 * Основа контроллеров чата.
 *
 * @property contactId контакт чата.
 * @property deps сервисы.
 * @property env окружение.
 * @property scope область корутин ViewModel.
 * @property state локальное состояние экрана.
 */
internal class ChatContext(
    val contactId: String,
    val deps: ChatDependencies,
    val env: ChatEnvironment,
    val scope: CoroutineScope,
    val state: MutableStateFlow<ChatLocal>,
) {
    /** Локальное состояние сейчас. */
    val local: ChatLocal get() = state.value

    /** Меняет локальное состояние. */
    fun update(change: (ChatLocal) -> ChatLocal) {
        state.update(change)
    }

    /** Сообщение этого чата по id или `client_id`. */
    fun message(id: String): ChatMessage? =
        deps.messages.state.value.messages(contactId).firstOrNull { it.matches(id) }

    /** Имя собеседника: метка пользователя или «Контакт Inly». */
    fun peerName(): UiText = nameOf(deps.preferences.prefs.value.label(contactId))

    /** Уведомление над композером. */
    fun notice(text: UiText, opensSettings: Boolean = false) {
        update { it.copy(notice = ChatNotice(text, opensSettings)) }
    }

    /** Уведомление об отказе сообщения. */
    fun failed(failure: MessageFailure) {
        notice(failure.noticeText())
    }

    /** Просьба к экрану: окно выбора, разрешение, копирование. */
    fun request(request: ChatRequest) {
        update { it.copy(request = request) }
    }
}
