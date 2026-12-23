/*
 * MessagesStore.kt
 * Inly Android · Services · Сообщения
 *
 * Что делает: история чатов на телефоне: сообщения по контактам и курсор ленты сервера. Читает хранилище при
 * создании, сливает ленту, отдаёт состояние потоком, пишет снимок истории с задержкой (несколько изменений подряд —
 * одна запись) и сразу — перед квитанциями серверу.
 * Зачем: сервер хранит тело только до доставки (ADR-0027 iOS), значит, история — только здесь; по квитанции сервер
 * стирает тело, и с отложенной записью сообщение, не успевшее на диск, пропадало навсегда (владелец 19.10, ERR-0265
 * iOS), поэтому квитанции идут после `flush`. Хранилище само откладывает нечитаемую историю и переезжает из JSON.
 * Связи: HistoryStorage (RoomHistoryStorage в бою, MemoryHistoryFile в тестах), AttachmentFiles, MessageMerge,
 * MessagesArchive; операции над историей — MessagesStoreOps; пользуется BackendMessagesService; аналог на iOS —
 * MessagesStore.swift.
 */

package chat.inly.messenger.services.messages

import chat.inly.messenger.models.albums.GroupAlbums
import chat.inly.messenger.models.messages.ChatMessage
import chat.inly.messenger.models.messages.MessageDelivery
import chat.inly.messenger.models.messages.MessagesTuning
import chat.inly.messenger.models.messages.PollAction
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext

/**
 * История сообщений на телефоне.
 *
 * @property history хранилище истории: снимок при создании и запись снимка после изменений.
 * @property files файлы вложений: удаляются вместе с сообщениями; `null` — без файлов (тесты).
 * @property scope область приложения: в ней идёт отложенная запись.
 * @property io диспетчер ввода-вывода.
 * @property saveDelayMillis задержка записи, мс.
 */
internal class MessagesStore(
    private val history: HistoryStorage,
    val files: AttachmentFiles?,
    private val scope: CoroutineScope,
    private val io: CoroutineDispatcher,
    private val saveDelayMillis: Long = MessagesTuning.SAVE_DELAY_MILLIS,
) {
    /** Сообщения по контактам, старые первыми. */
    private val _chats = MutableStateFlow<Map<String, List<ChatMessage>>>(emptyMap())

    /** Сообщения по контактам только для чтения. */
    val chats: StateFlow<Map<String, List<ChatMessage>>> = _chats.asStateFlow()

    /** Замок: изменения истории идут по одному. */
    private val lock = Any()

    /** Курсор ленты сервера. */
    @Volatile
    var cursor: Long = 0
        private set

    /** История стирается целиком: трансляции геопозиции этого телефона забываются (C-0118). */
    @Volatile
    var onErased: (() -> Unit)? = null

    /** Отложенная запись; `null` — ничего не ждёт. */
    private var saveJob: Job? = null

    init {
        // Загрузка синхронная, как прежнее чтение файла, но Room не ходит в главный поток: работа идёт на вводе-выводе.
        runBlocking(io) { load() }
    }

    /** Сообщения чата [contactId], старые первыми. */
    fun messages(contactId: String): List<ChatMessage> = _chats.value[contactId].orEmpty()

    /** Сообщение чата [contactId] по id или `client_id` [key]. */
    fun message(contactId: String, key: String): ChatMessage? = messages(contactId).firstOrNull { it.matches(key) }

    /**
     * Меняет список сообщений чата [contactId]: [change] получает прежний и возвращает новый. Лишние старые
     * сообщения сверх предела чата уходят вместе с файлами вложений.
     */
    fun edit(contactId: String, change: (List<ChatMessage>) -> List<ChatMessage>) {
        synchronized(lock) {
            // Список после изменения и сообщения сверх предела.
            val changed = change(messages(contactId))
            val overflow = changed.count { !it.isGroupData } - MessagesTuning.MAX_MESSAGES_PER_CHAT
            // Фото из альбома остаётся, даже если оно старше предела (ADR-107).
            val album = if (overflow > 0) GroupAlbums.photoIds(changed) else emptySet()
            val excess = changed.filterNot { it.isGroupData || it.id in album }.take(overflow.coerceAtLeast(0))
            removeFiles(excess)
            put(contactId, if (excess.isEmpty()) changed else changed - excess.toSet())
        }
        scheduleSave()
    }

    /**
     * Сливает записи ленты [items], курсор становится не меньше [next]. Возвращает новые чужие сообщения: для квитанций
     * и автоперевода. Новые, но уже истёкшие к [now] и неизвестные сервисные (C-0068) в историю не попадают — их id
     * уходят в [dropped] (квитанция всё равно нужна).
     */
    fun apply(
        items: List<MessageFeedItem>,
        next: Long,
        copies: MutableList<ChatMessage>? = null,
        now: Long? = null,
        dropped: MutableList<String>? = null,
    ): List<ChatMessage> {
        // Новые чужие сообщения этой порции.
        val fresh = mutableListOf<ChatMessage>()
        synchronized(lock) {
            for ((contactId, group) in items.filter { it.contactId != null }.groupBy { it.contactId.orEmpty() }) {
                // Голоса и закрытия опросов (C-0070) строк не дают — применяются к опросам после слияния.
                val (votes, rest) = group.partition { it.pollAction != null }
                votes.mapTo(dropped ?: mutableListOf(), MessageFeedItem::id)
                val current = messages(contactId)
                val (kept, gone) = rest.partition { item -> current.any { it.isFor(item) } || !item.unwanted(now) }
                gone.mapTo(dropped ?: mutableListOf(), MessageFeedItem::id)
                val merged = mergeGroup(messages(contactId), kept, contactId, fresh, copies)
                put(contactId, withPolls(contactId, merged, votes.mapNotNull(MessageFeedItem::pollAction)))
            }
            cursor = maxOf(cursor, next)
        }
        scheduleSave()
        return fresh
    }

    /** Свой голос или закрытие [action] (C-0070) — сразу в опрос чата [contactId], не дожидаясь ленты. */
    fun applyPoll(contactId: String, action: PollAction) {
        synchronized(lock) { put(contactId, withPolls(contactId, messages(contactId), listOf(action))) }
        scheduleSave()
    }

    /** Голоса, пришедшие раньше своего опроса (не расшифрован, ещё не в ленте), по чатам; живут до перезапуска. */
    private val waitingVotes = mutableMapOf<String, List<PollAction>>()

    /**
     * Список [list] чата [contactId] после голосов [actions] и ждавших своего опроса (groups.md § «Опросы»): голос —
     * последний по времени сервера; закрыть может только автор опроса; закрытый, удалённый и отложенный не меняются.
     */
    private fun withPolls(contactId: String, list: List<ChatMessage>, actions: List<PollAction>): List<ChatMessage> {
        val queue = waitingVotes.remove(contactId).orEmpty() + actions
        if (queue.isEmpty()) return list
        val result = list.toMutableList()
        val waiting = mutableListOf<PollAction>()
        for (action in queue) {
            val index = result.indexOfFirst { it.id == action.pollId }
            val target = result.getOrNull(index)
            val poll = target?.poll
            val ballot = action.ballot
            when {
                target == null || (poll == null && !target.deleted) -> waiting += action
                poll == null || target.deleted || target.isUnsent -> Unit
                ballot == null -> if (target.closableBy(action.memberId)) {
                    result[index] = target.copy(poll = poll.copy(closed = true))
                }
                else -> result[index] = target.copy(poll = poll.voted(action.memberId, ballot))
            }
        }
        if (waiting.isNotEmpty()) waitingVotes[contactId] = waiting
        return result
    }

    /** Опрос закрывает автор [memberId]; свой опрос до ленты — ещё без `sender_member_id`. */
    private fun ChatMessage.closableBy(memberId: String): Boolean =
        memberId == senderMemberId || (senderMemberId == null && outgoing)

    /**
     * Перенесённая история (C-0042): сообщения, которых нет (по id и client_id), добавляются; уже пришедшие из ленты
     * без тела получают тело из пакета (C-0066); курсор не меняется.
     */
    fun importHistory(chats: Map<String, List<ChatMessage>>) {
        synchronized(lock) {
            for ((contactId, incoming) in chats) {
                val list = messages(contactId).toMutableList()
                var changed = false
                for (copy in incoming) {
                    val index = list.indexOfFirst {
                        it.id == copy.id || (copy.clientId != null && it.clientId == copy.clientId)
                    }
                    if (index < 0) {
                        list.add(copy)
                        changed = true
                    } else {
                        list[index].filledFrom(copy)?.let { filled ->
                            list[index] = filled
                            changed = true
                        }
                    }
                }
                if (changed) put(contactId, list.sortedBy(ChatMessage::createdAt))
            }
        }
        scheduleSave()
    }

    /** Записывает историю сейчас: уход в фон, квитанции серверу, тесты. */
    suspend fun flush() {
        saveJob?.cancel()
        saveJob = null
        writeNow()
    }

    /** Стирает всю историю («Удалить мои данные»). */
    fun eraseAll() {
        onErased?.invoke()
        synchronized(lock) {
            _chats.value.values.forEach(::removeFiles)
            _chats.value = emptyMap()
            cursor = 0
        }
        scheduleSave()
    }

    /**
     * Список чата после слияния группы записей [group]; новые чужие сообщения добавляются
     * в [fresh], свои с другого моего устройства с телом (C-0042, ADR-056) — в [copies]:
     * по ним нужна квитанция и загрузка файла.
     */
    private fun mergeGroup(
        current: List<ChatMessage>,
        group: List<MessageFeedItem>,
        contactId: String,
        fresh: MutableList<ChatMessage>,
        copies: MutableList<ChatMessage>?,
    ): List<ChatMessage> {
        // Рабочая копия списка.
        val list = current.toMutableList()
        for (item in group) {
            // Своё ищется по client_id (до ответа сервера его id — client_id), чужое — по id.
            val index = list.indexOfFirst { it.isFor(item) }
            if (index >= 0) {
                // Файл вложения до изменения: «удалено у всех» его убирает.
                val old = list[index]
                list[index] = old.merged(item)
                if (old.attachment?.localFile != null && list[index].attachment?.localFile == null) {
                    files?.remove(old.attachment?.localFile.orEmpty())
                }
                // Правка своего с другого устройства пришла с телом — квитанция.
                if (item.outgoing && (item.text != null || item.isGroupData)) copies?.add(list[index])
            } else if (!item.outgoing || item.hasBody) {
                // Новое сообщение; своё с другого моего устройства — с телом или вложением (C-0042), пустое не
                // показываем.
                val message = newMessage(item, contactId)
                list.add(message)
                if (!message.outgoing) fresh.add(message) else copies?.add(message)
            }
        }
        return list.sortedBy(ChatMessage::createdAt)
    }

    /** Запись ленты [item] — об этом сообщении (своё — по `client_id`). */
    private fun ChatMessage.isFor(item: MessageFeedItem): Boolean =
        id == item.id || (item.clientId != null && clientId == item.clientId)

    /** Новая запись не нужна истории: неизвестное сервисное или исчезающее, истёкшее к [now] (C-0068). */
    private fun MessageFeedItem.unwanted(now: Long?): Boolean =
        skipped || (now != null && expiresAt?.let { it <= now } == true)

    /** Кладёт список чата в состояние; пустой убирает чат. */
    private fun put(contactId: String, list: List<ChatMessage>) {
        // После подтверждения удаления достаточно метки. Запоздалое создание её не отменяет.
        val removed = list.mapNotNullTo(mutableSetOf()) { message ->
            message.takeIf { it.delivery == MessageDelivery.SENT }?.groupDataId(removed = true)
        }
        val kept = if (removed.isEmpty()) {
            list
        } else {
            list.filterNot { message ->
                message.delivery == MessageDelivery.SENT &&
                    message.groupDataId(removed = false)?.let { it in removed } == true
            }
        }
        // Копии фото, которых больше нет ни в одном альбоме, уходят вместе с файлами.
        val stale = GroupAlbums.staleCopies(kept)
        removeFiles(stale.toList())
        val rest = if (stale.isEmpty()) kept else kept - stale
        _chats.value = if (rest.isEmpty()) _chats.value - contactId else _chats.value + (contactId to rest)
    }

    /** Удаляет файлы вложений этих сообщений. */
    private fun removeFiles(messages: List<ChatMessage>) {
        messages.mapNotNull { it.attachment?.localFile }.forEach { name -> files?.remove(name) }
    }

    /** Читает снимок истории; `null` — истории нет, она остаётся пустой. */
    private fun load() {
        // Снимок истории из хранилища; `null` — читать нечего или не удалось.
        val archive = history.load() ?: return
        cursor = archive.cursor
        _chats.value = archive.chats.mapValues { (_, list) -> list.map(StoredMessage::toModel) }
    }

    /** Запись через [saveDelayMillis]: несколько изменений подряд — одна запись. */
    private fun scheduleSave() {
        synchronized(lock) {
            saveJob?.cancel()
            saveJob = scope.launch {
                delay(saveDelayMillis)
                writeNow()
            }
        }
    }

    /** Пишет снимок истории в хранилище в потоке ввода-вывода. */
    private suspend fun writeNow() {
        // Снимок: список и курсор на один момент; списки чатов — те же объекты, что в состоянии.
        val archive = synchronized(lock) {
            MessagesArchive(cursor, _chats.value.mapValues { (_, list) -> list.map(StoredMessage::of) })
        }
        withContext(io) { history.save(archive) }
    }
}

/**
 * Id покупки, события или альбома, если строка его удаляет ([removed]) или, наоборот, создаёт либо меняет. Копия фото
 * не в счёт: она принадлежит фото, а оно бывает и в другом альбоме.
 */
private fun ChatMessage.groupDataId(removed: Boolean): String? =
    shop?.takeIf { (it.removed == true) == removed }?.id ?: cal?.takeIf { (it.removed == true) == removed }?.id
        ?: alb?.takeIf { (it.removed == true) == removed && it.copy == null }?.id
