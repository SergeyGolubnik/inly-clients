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

import chat.inly.messenger.models.messages.ChatLocation
import chat.inly.messenger.models.messages.ChatMention
import chat.inly.messenger.models.messages.LinkPreview
import chat.inly.messenger.services.backend.BackendError
import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.backend.dto.EnvelopeOutDto
import chat.inly.messenger.services.backend.dto.RetryRequestDto
import chat.inly.messenger.services.backend.dto.RetryTargetDto

/** Сообщения на сервере. */
@Suppress("TooManyFunctions") // по функции на маршрут сообщений protocol/openapi.yaml
internal interface MessagesBackend {
    /** Порция ленты после курсора [since], не больше [limit] записей. */
    suspend fun feed(since: Long, limit: Int): BackendResult<MessageFeedPage>

    /** Отправляет сообщение [message]; повтор с тем же `client_id` сервер не дублирует. */
    suspend fun send(message: OutgoingMessage): BackendResult<SentMessage>

    /** Квитанция: [ids] доставлены ([read] — и прочитаны); [cursor] — курсор ленты, до которого тело можно стереть. */
    suspend fun acknowledge(ids: List<String>, read: Boolean, cursor: Long?): BackendResult<Unit>

    /** Меняет текст своего сообщения [id] в чате [contactId]; [mentions] — упоминания группы (C-0052). */
    suspend fun edit(
        id: String,
        text: String,
        contactId: String,
        mentions: List<ChatMention> = emptyList(),
        linkPreview: LinkPreview? = null,
        requireSealed: Boolean = false,
    ): BackendResult<Unit>

    /** Новая точка или конец трансляции [update] вместо прежнего содержимого (C-0118, ADR-105); только в конвертах. */
    suspend fun updateLocation(update: LocationUpdate): BackendResult<Unit> = unsupported()

    /** Правка зашифрованной: конверты [envelopes] вместо текста (C-0049). */
    suspend fun editSealed(id: String, envelopes: List<EnvelopeOutDto>): BackendResult<Unit> =
        BackendResult.Failure(BackendError.Http(status = 501, code = null, message = "sealed edit unsupported"))

    /** Переносит своё отложенное [id] на [deliverAt]; `null` — отправить сейчас (C-0069, ADR-076). */
    suspend fun schedule(id: String, deliverAt: Long?): BackendResult<SentMessage> = unsupported()

    /** Удаляет своё сообщение [id] у всех. */
    suspend fun deleteForEveryone(id: String): BackendResult<Unit>

    /** Ставит реакцию [emoji] на сообщение [id]; `null` — снимает. */
    suspend fun react(id: String, emoji: String?): BackendResult<Unit>

    /** Закрепляет ([pinned] = `true`) или открепляет сообщение [id]: закреп общий для пары. */
    suspend fun pin(id: String, pinned: Boolean): BackendResult<Unit>

    /** Конверт [id] не расшифровался — попросить отправителя переотправить (C-0064). `true` — запрос принят. */
    suspend fun requestRetry(id: String): BackendResult<Boolean> = unsupported()

    /** Просьбы переотправить, адресованные этому устройству. */
    suspend fun retries(): BackendResult<List<RetryRequestDto>> = BackendResult.Success(emptyList())

    /** Ответ на просьбу: новые конверты [envelopes]; [skip] — переотправить нечем. */
    suspend fun reseal(id: String, envelopes: List<EnvelopeOutDto>, skip: List<RetryTargetDto>): BackendResult<Unit> =
        unsupported()
}

/** Маршрута нет у этой реализации (фейки тестов). */
private fun <T> unsupported(): BackendResult<T> =
    BackendResult.Failure(BackendError.Http(status = 501, code = null, message = "unsupported"))

/**
 * Обновление трансляции.
 *
 * @property id id сообщения на сервере.
 * @property clientId ключ идемпотентности исходной отправки.
 * @property contactId чат.
 * @property text запасной текст без координат.
 * @property location новая точка или завершение.
 * @property members состав группы при начале; `null` — личный чат.
 */
internal data class LocationUpdate(
    val id: String,
    val clientId: String,
    val contactId: String,
    val text: String,
    val location: ChatLocation,
    val members: Set<String>?,
)
