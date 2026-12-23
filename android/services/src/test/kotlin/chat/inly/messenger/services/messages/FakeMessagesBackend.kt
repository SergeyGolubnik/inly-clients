/*
 * FakeMessagesBackend.kt
 * Inly Android · Services · Тесты · Сообщения
 *
 * Что делает: сервер сообщений в памяти: лента порциями, отправка с ответом теста, квитанции, правка, удаление,
 * реакция, закреп, перевод, жалоба; каждый вызов запоминается, отказ задаётся полем.
 * Зачем: проверять сервис сообщений без сети: что ушло на сервер и в каком порядке.
 * Связи: подменяет MessagesBackend в тестах BackendMessagesService.
 */

package chat.inly.messenger.services.messages

import chat.inly.messenger.models.messages.ChatMention
import chat.inly.messenger.models.messages.LinkPreview
import chat.inly.messenger.services.backend.BackendError
import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.backend.dto.EnvelopeOutDto

/** Сервер сообщений для тестов. */
internal class FakeMessagesBackend : MessagesBackend {
    /**
     * Квитанция.
     *
     * @property ids id сообщений.
     * @property read ещё и прочитано.
     * @property cursor курсор ленты.
     */
    data class Ack(val ids: List<String>, val read: Boolean, val cursor: Long?)

    /** Порции ленты по очереди. */
    val pages: ArrayDeque<MessageFeedPage> = ArrayDeque()

    /** Курсоры, с которыми просили ленту. */
    val feedRequests: MutableList<Long> = mutableListOf()

    /** Отказ ленты; `null` — отвечает. */
    var feedFailure: BackendError? = null

    /** Отправленные сообщения. */
    val sent: MutableList<OutgoingMessage> = mutableListOf()

    /** Отказ отправки; `null` — принимает. */
    var sendFailure: BackendError? = null

    /** Ответ на отправку по сообщению. */
    var sendResult: (OutgoingMessage) -> SentMessage =
        { SentMessage("server-${it.clientId}", seq = 1, targetLanguage = "en") }

    /** Квитанции по порядку. */
    val acks: MutableList<Ack> = mutableListOf()

    /** Что делать в момент квитанции (проверить порядок записи истории). */
    var onAck: () -> Unit = {}

    /** Отказ любого из действий (правка, удаление, реакция, закреп, жалоба, квитанция); `null` — удаются. */
    var actionFailure: BackendError? = null

    /** Правки: id → текст. */
    val edits: MutableList<Pair<String, String>> = mutableListOf()

    /** Отказ правке по её конвертам; `null` — принята. */
    var sealedEditFailure: (List<EnvelopeOutDto>) -> BackendError? = { null }

    /** Удалённые у всех id. */
    val deletes: MutableList<String> = mutableListOf()

    /** Реакции: id → реакция. */
    val reactions: MutableList<Pair<String, String?>> = mutableListOf()

    /** Закрепы: id → закреплено. */
    val pins: MutableList<Pair<String, Boolean>> = mutableListOf()

    /** Переносы отложенных (C-0069): id → время (`null` — сейчас). */
    val schedules: MutableList<Pair<String, Long?>> = mutableListOf()

    /** Ответ на перенос; по умолчанию — то же время, «сейчас» — создано в 900. */
    var scheduleResult: (String, Long?) -> SentMessage =
        { id, at -> SentMessage(id, seq = 9, targetLanguage = null, createdAt = 900, deliverAt = at) }

    /** Перенос отложенного. */
    override suspend fun schedule(id: String, deliverAt: Long?): BackendResult<SentMessage> {
        schedules.add(id to deliverAt)
        actionFailure?.let { return BackendResult.Failure(it) }
        return BackendResult.Success(scheduleResult(id, deliverAt))
    }

    /** Лента. */
    override suspend fun feed(since: Long, limit: Int): BackendResult<MessageFeedPage> {
        feedRequests.add(since)
        feedFailure?.let { return BackendResult.Failure(it) }
        return BackendResult.Success(pages.removeFirstOrNull() ?: MessageFeedPage(emptyList(), since, more = false))
    }

    /** Отправка. */
    override suspend fun send(message: OutgoingMessage): BackendResult<SentMessage> {
        sent.add(message)
        sendFailure?.let { return BackendResult.Failure(it) }
        return BackendResult.Success(sendResult(message))
    }

    /** Квитанция. */
    override suspend fun acknowledge(ids: List<String>, read: Boolean, cursor: Long?): BackendResult<Unit> {
        onAck()
        acks.add(Ack(ids, read, cursor))
        return action()
    }

    /** Правка. */
    override suspend fun edit(
        id: String,
        text: String,
        contactId: String,
        mentions: List<ChatMention>,
        linkPreview: LinkPreview?,
        requireSealed: Boolean,
    ): BackendResult<Unit> {
        edits.add(id to text)
        return action()
    }

    /** Правки конвертами: id → конверты. */
    val sealedEdits: MutableList<Pair<String, List<EnvelopeOutDto>>> = mutableListOf()

    /** Правка зашифрованной. */
    override suspend fun editSealed(id: String, envelopes: List<EnvelopeOutDto>): BackendResult<Unit> {
        sealedEdits.add(id to envelopes)
        sealedEditFailure(envelopes)?.let { return BackendResult.Failure(it) }
        return action()
    }

    /** Обновления трансляций (C-0118). */
    val locations: MutableList<LocationUpdate> = mutableListOf()

    /** Точка или конец трансляции. */
    override suspend fun updateLocation(update: LocationUpdate): BackendResult<Unit> {
        locations.add(update)
        return action()
    }

    /** Удаление у всех. */
    override suspend fun deleteForEveryone(id: String): BackendResult<Unit> {
        deletes.add(id)
        return action()
    }

    /** Реакция. */
    override suspend fun react(id: String, emoji: String?): BackendResult<Unit> {
        reactions.add(id to emoji)
        return action()
    }

    /** Закреп. */
    override suspend fun pin(id: String, pinned: Boolean): BackendResult<Unit> {
        pins.add(id to pinned)
        return action()
    }

    /** Итог действия: отказ теста или успех. */
    private fun action(): BackendResult<Unit> =
        actionFailure?.let { BackendResult.Failure(it) } ?: BackendResult.Success(Unit)
}
