/*
 * MessagesSyncer.kt
 * Inly Android · Services · Сообщения
 *
 * Что делает: держит сообщения в актуальном состоянии: забирает ленту порциями, шлёт квитанции «доставлено» (и
 * «прочитано» для открытого чата), запускает автозагрузку вложений и автоперевод входящих, принимает кадры канала
 * устройства («печатает…», «в сети», «забери ленту», смена фото), общий закреп из ленты.
 * Зачем: один долгоживущий источник для списка «Чаты», экрана чата и уведомления (ADR-0009 iOS); квитанция идёт только
 * после записи истории на диск: по ней сервер стирает тело сообщения (ERR-0265 iOS).
 * Связи: реализует MessagesSession; пользуется MessagesCore, DeviceChannel и автозагрузкой
 * AttachmentTransfersImpl; тест — MessagesSyncerTest; аналог на iOS — MessagesService.swift.
 */

package chat.inly.messenger.services.messages

import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.models.groups.GroupChat
import chat.inly.messenger.models.messages.ChatMessage
import chat.inly.messenger.models.messages.MessagesTuning
import chat.inly.messenger.services.backend.BackendResult
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Синхронизация сообщений.
 *
 * @property core общая основа сообщений.
 * @property autoDownload автозагрузка вложений новых входящих.
 * @property cleaner чистильщик исчезающих (C-0068).
 */
@Suppress("TooManyFunctions") // реализует весь MessagesSession: по функции на каждое намерение
internal class MessagesSyncer(
    private val core: MessagesCore,
    private val autoDownload: (List<ChatMessage>) -> Unit,
    private val cleaner: DisappearingCleaner = DisappearingCleaner(core),
) : MessagesSession {
    /** Идёт синхронизация. */
    private val syncing = AtomicBoolean(false)

    /** Пока шла синхронизация, сервер сказал «есть новое» — пройти ещё раз. */
    private val syncAgain = AtomicBoolean(false)

    /** Гашение «печатает…» собеседника без нового сигнала. */
    private val typingExpiry = mutableMapOf<String, Job>()

    /** Состояние сообщений. */
    override val state: StateFlow<MessagesState> = core.state

    init {
        core.channel?.onEvent = ::handle
        core.channel?.onOpen = { core.scope.launch { sync() } }
        // Истёкшие за время, пока приложение было закрыто, — сразу; дальше — будильник.
        cleaner.start()
    }

    /** Приложение на переднем плане: канал и лента. */
    override fun activate() {
        cleaner.purge()
        if (!core.parts.env.isAvailable()) return
        core.channel?.start()
        core.scope.launch { sync() }
    }

    /** Приложение ушло в фон: канал закрыт, «печатает…» погашено, история записана. */
    override fun deactivate() {
        core.channel?.stop()
        synchronized(typingExpiry) {
            typingExpiry.values.forEach(Job::cancel)
            typingExpiry.clear()
        }
        core.updateRuntime { it.copy(typing = emptySet()) }
        core.scope.launch { core.parts.store.flush() }
    }

    /** Лента порциями до конца; параллельный вызов просит ещё один проход. */
    override suspend fun sync() {
        if (!core.parts.env.isAvailable()) return
        if (!syncing.compareAndSet(false, true)) {
            syncAgain.set(true)
            return
        }
        core.updateRuntime { it.copy(isSyncing = true) }
        try {
            do {
                syncAgain.set(false)
                if (!pull()) return
            } while (syncAgain.get())
        } finally {
            cleaner.purge()
            syncing.set(false)
            core.updateRuntime { it.copy(isSyncing = false) }
        }
    }

    /** Открытый чат: его входящие читаются сразу. */
    override fun openChat(contactId: String?) {
        core.openChatId = contactId
        if (contactId != null) cleaner.purge()
        if (contactId != null) core.scope.launch { markRead(contactId) }
    }

    /** «Печатает…» собеседнику не чаще раза в три секунды. */
    override fun userTyped(contactId: String) {
        core.signalTyping(contactId, on = true)
    }

    /** Кадр в канал устройства как есть. */
    override fun sendChannelFrame(frame: String) {
        core.channel?.send(frame)
    }

    /** Очищает чат у себя вместе с данными чата. */
    override fun clearChat(contactId: String) {
        core.parts.store.clear(contactId)
        core.parts.prefs.forget(contactId)
    }

    /** Оставляет чаты контактов [contactIds]. */
    override fun keepOnly(contactIds: Set<String>) {
        // Чаты удалённых контактов.
        val stale = core.parts.store.chats.value.keys - contactIds
        core.parts.store.prune(contactIds)
        stale.forEach(core.parts.prefs::forget)
    }

    /** Размер файлов вложений на телефоне. */
    override fun localFilesSize(): Long = core.parts.store.files?.totalSize() ?: 0L

    /** Удаляет файлы вложений; у сообщений остаётся пузырь без файла. */
    override fun forgetLocalFiles() {
        core.parts.store.forgetLocalFiles()
    }

    /** Папка файлов вложений. */
    override val attachmentFiles: AttachmentFiles? get() = core.parts.store.files

    /** Перенесённая история: слить и сразу на диск. */
    override suspend fun importHistory(chats: Map<String, List<ChatMessage>>) {
        core.parts.store.importHistory(chats)
        cleaner.purge()
        core.parts.store.flush()
    }

    /** Стирает всю историю: сообщения, курсор и файлы вложений. */
    override suspend fun eraseAll() {
        core.parts.store.eraseAll()
        core.parts.store.files?.removeAll()
        core.parts.store.flush()
    }

    /** Забирает порции ленты; `false` — лента не загрузилась. */
    private suspend fun pull(): Boolean {
        // Порций за этот проход и есть ли ещё.
        var pages = 0
        var more = true
        while (more && pages < MessagesTuning.FEED_MAX_PAGES) {
            // Порция ленты после курсора.
            val reply = core.parts.backend.feed(core.parts.store.cursor, MessagesTuning.FEED_PAGE_LIMIT)
            val page = when (reply) {
                is BackendResult.Failure -> {
                    AppLog.note("сообщения: лента не загрузилась (${MessageFailure.from(reply.error).code})")
                    return false
                }
                is BackendResult.Success -> reply.value
            }
            // Новые чужие сообщения порции и свои с другого моего устройства (C-0042).
            val copies = mutableListOf<ChatMessage>()
            // Уже истёкшие и неизвестные сервисные (C-0068): в историю не попали, квитанция — всё равно.
            val dropped = mutableListOf<String>()
            val fresh = core.parts.store.apply(page.items, page.next, copies, core.now(), dropped)
            page.items.filterNot { it.id in dropped }.forEach(::pinFrom)
            received(fresh, page.next)
            mirrored(copies, page.next)
            if (dropped.isNotEmpty()) {
                core.parts.backend.acknowledge(dropped.distinct(), read = false, cursor = page.next)
            }
            more = page.more && page.items.isNotEmpty()
            pages += 1
        }
        return true
    }

    /** Общий закреп из записи ленты: поставлен у меня или у собеседника. */
    private fun pinFrom(item: MessageFeedItem) {
        // Закреп записи и её чат.
        val pinned = item.pinned ?: return
        val contactId = item.contactId ?: return
        // Закрепов в чате несколько (C-0056): запись добавляет или убирает только себя.
        core.parts.prefs.setPinnedMessage(contactId, item.id, pinned)
    }

    /** Новые входящие: вложения, квитанции (открытый чат — сразу «прочитано»), затем автоперевод. */
    private suspend fun received(fresh: List<ChatMessage>, cursor: Long) {
        if (fresh.isEmpty()) return
        AppLog.note("сообщения: новых входящих — ${fresh.size}")
        autoDownload(fresh)
        if (fresh.any { !core.parts.env.knowsContact(it.contactId) }) core.parts.env.onUnknownSender()
        // Открытый чат: его новые читаются сразу.
        val now = core.now()
        val readIds = core.openChatId?.let { core.parts.store.markRead(it, now) }.orEmpty()
        val deliveredIds = fresh.map(ChatMessage::id).filterNot(readIds::contains)
        fresh.forEach { message ->
            core.parts.store.update(message.contactId, message.id) { it.copy(deliveredAt = it.deliveredAt ?: now) }
        }
        // Сначала история на диск, потом квитанции: по квитанции сервер стирает тело (ADR-0027 iOS, ERR-0265).
        core.parts.store.flush()
        if (deliveredIds.isNotEmpty()) core.parts.backend.acknowledge(deliveredIds, read = false, cursor = cursor)
        if (readIds.isNotEmpty()) core.parts.backend.acknowledge(readIds, read = true, cursor = cursor)
    }

    /**
     * Свои сообщения с другого моего устройства: файл — как у входящих, квитанция — сервер
     * стирает копию (C-0042, ADR-056).
     */
    private suspend fun mirrored(copies: List<ChatMessage>, cursor: Long) {
        if (copies.isEmpty()) return
        AppLog.note("сообщения: своих с другого устройства — ${copies.size}")
        autoDownload(copies)
        core.parts.store.flush()
        core.parts.backend.acknowledge(copies.map(ChatMessage::id).distinct(), read = false, cursor = cursor)
    }

    /** Отмечает входящие чата прочитанными и шлёт квитанцию. */
    private suspend fun markRead(contactId: String) {
        // Id прочитанных сейчас.
        val ids = core.parts.store.markRead(contactId, core.now())
        if (ids.isNotEmpty()) core.parts.backend.acknowledge(ids, read = true, cursor = core.parts.store.cursor)
    }

    /** Кадр канала: курсор — синхронизация, «печатает…» — с гашением, «в сети» — в состояние. */
    private fun handle(event: DeviceChannelEvent) {
        when (event) {
            is DeviceChannelEvent.Hello -> {
                core.updateRuntime { it.copy(presence = event.presence) }
                syncIfBehind(event.seq)
                // За время разрыва мог потеряться group_changed, в том числе при исключении из группы.
                val groupId = GroupChat.groupId(core.openChatId)
                groupId?.let(core.parts.env.onGroupChanged)
                core.parts.env.onConnected(groupId)
            }
            is DeviceChannelEvent.Sync -> syncIfBehind(event.seq)
            is DeviceChannelEvent.Typing -> setTyping(event.on, event.contactId)
            is DeviceChannelEvent.Presence -> {
                core.updateRuntime { it.copy(presence = it.presence + (event.contactId to event.presence)) }
                if (!event.presence.online) setTyping(false, event.contactId)
            }
            is DeviceChannelEvent.Profile -> core.parts.env.onProfile(event.contactId, event.avatarVersion)
            is DeviceChannelEvent.Call -> core.parts.env.onCall(event)
            is DeviceChannelEvent.KeysChanged -> core.parts.env.onKeysChanged(event.contactId)
            is DeviceChannelEvent.GroupChanged -> core.parts.env.onGroupChanged(event.groupId)
            is DeviceChannelEvent.ChannelPost -> core.parts.env.onChannelPost(event.groupId)
            is DeviceChannelEvent.ChannelKeyNeeded -> core.parts.env.onChannelKeyNeeded(event.groupId)
            is DeviceChannelEvent.DeviceLinked,
            is DeviceChannelEvent.GroupCall,
            is DeviceChannelEvent.GroupCallEnded,
            is DeviceChannelEvent.DeviceUnlinked,
            is DeviceChannelEvent.CallAnsweredElsewhere,
            is DeviceChannelEvent.LabelsSync,
            is DeviceChannelEvent.LabelsRequest,
            is DeviceChannelEvent.LabelsSet,
            is DeviceChannelEvent.HistoryRequest,
            is DeviceChannelEvent.HistoryReady,
            is DeviceChannelEvent.PhotosRequest,
            is DeviceChannelEvent.PhotosReady,
            DeviceChannelEvent.ContactsChanged,
            -> core.parts.env.onAccount(event)
        }
    }

    /** Лента сервера впереди телефона — забрать её. */
    private fun syncIfBehind(seq: Long) {
        if (seq > core.parts.store.cursor) core.scope.launch { sync() }
    }

    /** «Печатает…» собеседника: включается на шесть секунд, новый сигнал продлевает. */
    private fun setTyping(on: Boolean, contactId: String) {
        synchronized(typingExpiry) {
            typingExpiry.remove(contactId)?.cancel()
            if (on) {
                typingExpiry[contactId] = core.scope.launch {
                    delay(MessagesTuning.TYPING_TIMEOUT_MILLIS)
                    core.updateRuntime { it.copy(typing = it.typing - contactId) }
                }
            }
        }
        core.updateRuntime { it.copy(typing = if (on) it.typing + contactId else it.typing - contactId) }
    }
}
