/*
 * MessagesBackend.kt
 * Inly Android · Services · Сообщения · Сервер
 *
 * Что делает: описывает маршруты сообщений сервера: лента, отправка, квитанции, правка, удаление у всех, реакция,
 * закреп, перевод за свой счёт и жалоба. Вложения — отдельный интерфейс AttachmentsBackend.
 * Зачем: BackendMessagesService работает с интерфейсом, а тесты — с фейком; HTTP, токен устройства и повтор после
 * 401 остаются в HttpBackendClient.
 * Связи: реализует HttpMessagesBackend; контракт — GlassesVoice `backend/API.md`, «Сообщения»; аналог на iOS —
 * MessagesBackendProviding.
 */

package chat.inly.messenger.services.messages

import chat.inly.messenger.services.backend.BackendError
import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.backend.dto.EnvelopeOutDto

/** Сообщения на сервере. */
internal interface MessagesBackend {
    /** Порция ленты после курсора [since], не больше [limit] записей. */
    suspend fun feed(since: Long, limit: Int): BackendResult<MessageFeedPage>

    /** Отправляет сообщение [message]; повтор с тем же `client_id` сервер не дублирует. */
    suspend fun send(message: OutgoingMessage): BackendResult<SentMessage>

    /** Квитанция: [ids] доставлены ([read] — и прочитаны); [cursor] — курсор ленты, до которого тело можно стереть. */
    suspend fun acknowledge(ids: List<String>, read: Boolean, cursor: Long?): BackendResult<Unit>

    /** Меняет текст своего сообщения [id] в чате [contactId]. */
    suspend fun edit(id: String, text: String, contactId: String): BackendResult<Unit>

    /** Правка зашифрованной: конверты [envelopes] вместо текста (C-0049). */
    suspend fun editSealed(id: String, envelopes: List<EnvelopeOutDto>): BackendResult<Unit> =
        BackendResult.Failure(BackendError.Http(status = 501, code = null, message = "sealed edit unsupported"))

    /** Удаляет своё сообщение [id] у всех. */
    suspend fun deleteForEveryone(id: String): BackendResult<Unit>

    /** Ставит реакцию [emoji] на сообщение [id]; `null` — снимает. */
    suspend fun react(id: String, emoji: String?): BackendResult<Unit>

    /** Закрепляет ([pinned] = `true`) или открепляет сообщение [id]: закреп общий для пары. */
    suspend fun pin(id: String, pinned: Boolean): BackendResult<Unit>
}
