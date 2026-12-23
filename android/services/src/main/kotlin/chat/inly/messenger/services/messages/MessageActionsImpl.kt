/*
 * MessageActionsImpl.kt
 * Inly Android · Services · Сообщения
 *
 * Что делает: действия с сообщением: изменить и удалить у всех (только своё, только отправленное), удалить у
 * себя, реакция с откатом при отказе, общий закреп.
 * Зачем: экран чата только пересылает намерения; изменить и удалить у всех можно в любой момент (вопрос 25 iOS);
 * закреп на телефоне стоит сразу, сервер — следом (старый сервер без закрепа не мешает).
 * Связи: реализует MessageActions; пользуется MessagesCore и MessagesBackend; тест — MessageActionsTest; аналог на
 * iOS — MessagesService+Actions.
 */

package chat.inly.messenger.services.messages

import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.models.albums.AlbumChange
import chat.inly.messenger.models.albums.GroupAlbums
import chat.inly.messenger.models.messages.ChatMention
import chat.inly.messenger.models.messages.LinkPreview
import chat.inly.messenger.models.messages.MessageDelivery
import chat.inly.messenger.services.backend.BackendResult

/**
 * Действия с сообщением.
 *
 * @property core общая основа сообщений.
 */
internal class MessageActionsImpl(
    private val core: MessagesCore,
    private val changeAlbum: suspend (String, AlbumChange) -> Unit = { _, _ -> },
) : MessageActions {
    /** Правка своего отправленного сообщения: новый текст вместо прежнего. */
    override suspend fun edit(messageId: String, contactId: String, text: String): MessageFailure? {
        // Новый текст и сообщение, которое можно менять.
        val trimmed = text.trim()
        val message = core.parts.store.message(contactId, messageId)
        val editable = message != null && message.outgoing && !message.deleted &&
            message.delivery == MessageDelivery.SENT && message.arrivalMark == null &&
            message.location == null && message.sos == null
        if (trimmed.isEmpty() || !editable || trimmed == message.text) return null
        // Упоминания переезжают в новый текст, если их «@Имя» в нём осталось (C-0052).
        val mentions = ChatMention.carried(message.text, trimmed, message.mentions)
        // Превью остаётся, только если первая ссылка та же (C-0053): правка вложение не меняет.
        val preview = message.linkPreview?.takeIf { LinkPreview.firstLink(trimmed) == it.url }
        // Если связки больше недоступны, не отправлять отредактированную фразу открыто.
        val reply = core.parts.backend.edit(message.id, trimmed, contactId, mentions, preview, message.arrival)
        return when (reply) {
            is BackendResult.Failure -> MessageFailure.from(reply.error)
            is BackendResult.Success -> {
                core.parts.store.update(contactId, messageId) {
                    it.copy(text = trimmed, editedAt = core.now(), mentions = mentions, linkPreview = preview)
                }
                null
            }
        }
    }

    /** Удаление только у себя (в том числе «не отправлено»). */
    override fun deleteForMe(messageId: String, contactId: String) {
        core.parts.store.remove(contactId, messageId)
    }

    /** Удаление своего отправленного сообщения у всех. */
    override suspend fun deleteForEveryone(messageId: String, contactId: String): MessageFailure? {
        // Сообщение, которое можно удалить у всех.
        val message = core.parts.store.message(contactId, messageId)
        if (message == null || !message.outgoing || message.delivery != MessageDelivery.SENT) return null
        // Альбомы с этим фото: у новичков лежит копия, её убирает отдельное изъятие (ADR-107).
        val drops = GroupAlbums.dropEverywhere(core.parts.store.messages(contactId), message.id)
        return when (val reply = core.parts.backend.deleteForEveryone(message.id)) {
            is BackendResult.Failure -> MessageFailure.from(reply.error)
            is BackendResult.Success -> {
                core.parts.store.update(contactId, messageId) {
                    it.copy(
                        deleted = true,
                        text = null,
                        attachment = null,
                        arrivalMark = null,
                        location = null,
                        sos = null,
                    )
                }
                drops.forEach { changeAlbum(contactId, it) }
                null
            }
        }
    }

    /** Реакция: та же ещё раз — снять; отказ сервера возвращает прежнюю. */
    override suspend fun react(messageId: String, contactId: String, emoji: String) {
        // Сообщение, на которое можно реагировать.
        val message = core.parts.store.message(contactId, messageId)
        if (message == null || message.delivery != MessageDelivery.SENT || message.deleted) return
        // Новая реакция (повтор той же — снять) и прежняя.
        val value = if (message.reactionMine == emoji) null else emoji
        val previous = message.reactionMine
        core.parts.store.update(contactId, messageId) { it.copy(reactionMine = value) }
        if (core.parts.backend.react(message.id, value) is BackendResult.Failure) {
            core.parts.store.update(contactId, messageId) { it.copy(reactionMine = previous) }
        }
    }

    /** Общий закреп: на телефоне сразу, сервер — следом; сбой сервера только в журнал. */
    override suspend fun pin(messageId: String, contactId: String, pinned: Boolean) {
        // Id сообщения на сервере.
        val id = core.parts.store.message(contactId, messageId)?.id ?: messageId
        core.parts.prefs.setPinnedMessage(contactId, id, pinned)
        if (core.parts.backend.pin(id, pinned) is BackendResult.Failure) {
            AppLog.note("сообщения: закреп не ушёл на сервер")
        }
    }

    /** «Открепить все»: на телефоне сразу, на сервере — по одному (отдельного маршрута нет, ADR-061). */
    override suspend fun unpinAll(contactId: String) {
        // Закреплённые сейчас.
        val ids = core.parts.prefs.prefs.value.pinnedMessages[contactId].orEmpty()
        core.parts.prefs.clearPinnedMessages(contactId)
        // Сколько не ушло на сервер.
        val failed = ids.count { core.parts.backend.pin(it, false) is BackendResult.Failure }
        if (failed > 0) AppLog.note("сообщения: открепление не ушло на сервер ($failed)")
    }
}
