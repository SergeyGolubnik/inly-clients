/*
 * DisappearingMessages.kt
 * Inly Android · Services · Сообщения
 *
 * Что делает: исчезающие сообщения (C-0068, ADR-075): таймер чата (личный — по последней сервисной строке `svc: "dt"`,
 * группа — открытое `disappear_s`), локальная строка о смене таймера группы и чистильщик — стирает истёкшие
 * сообщения целиком (текст, файл вложения, закреп) при старте, при открытии чата, после ленты и будильником на
 * ближайшее истечение.
 * Зачем: срок у каждого сообщения свой (`dt` в содержимом), отсчёт от `created_at` сервера; сервер раньше не стирает —
 * стирают устройства, и делать это нужно и без сети, и пока приложение открыто.
 * Связи: пользуются MessagesSyncer (чистильщик), MessageSenderImpl (таймер чата), графы (строка таймера группы);
 * аналог на iOS — Ф4 C-0068.
 */

package chat.inly.messenger.services.messages

import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.models.groups.GroupChat
import chat.inly.messenger.models.messages.ChatLocation
import chat.inly.messenger.models.messages.ChatMessage
import chat.inly.messenger.models.messages.MessageDelivery
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Смена таймера группы, замеченная после `GET /v1/groups/{id}` (protocol/groups.md § «Исчезающие сообщения»).
 *
 * @property groupId группа.
 * @property seconds новый таймер, `0` — выключен.
 * @property byMemberId кто менял (`disappear_by`); `null` — неизвестно.
 * @property mine менял я (с этого или другого моего устройства).
 */
internal data class GroupTimerChange(val groupId: String, val seconds: Int, val byMemberId: String?, val mine: Boolean)

/** Таймер чата [contactId] сейчас: группа — [groupTimer], личный — `dt` последней сервисной строки; `0` — выкл. */
internal fun MessagesStore.chatTimer(contactId: String, groupTimer: (String) -> Int): Int {
    GroupChat.groupId(contactId)?.let { return groupTimer(it) }
    return messages(contactId)
        .filter(ChatMessage::isService)
        .maxWithOrNull(compareBy<ChatMessage>({ it.createdAt }, { it.seq ?: Long.MAX_VALUE }))
        ?.disappearSet ?: 0
}

/** Строка «таймер группы изменён» в ленту группы в момент [now] (локальная: сервер её не знает). */
internal fun MessagesStore.noteGroupTimer(change: GroupTimerChange, now: Long) {
    val id = "dt-${UUID.randomUUID()}"
    insert(
        ChatMessage(
            id = id,
            clientId = null,
            contactId = GroupChat.key(change.groupId),
            outgoing = change.mine,
            createdAt = now,
            readAt = now,
            delivery = MessageDelivery.SENT,
            senderMemberId = change.byMemberId,
            disappearSet = change.seconds,
        ),
    )
}

/**
 * Стирает сообщения, истёкшие к [now], целиком: строку, файл вложения и перевода. Возвращает id стёртых по чатам —
 * для снятия закрепа.
 */
internal fun MessagesStore.purgeExpired(now: Long): Map<String, List<String>> {
    val gone = mutableMapOf<String, List<String>>()
    for ((contactId, list) in chats.value) {
        val expired = list.filter { it.isExpired(now) }
        if (expired.isEmpty()) continue
        expired.forEach { message ->
            listOfNotNull(message.attachment?.localFile, message.attachment?.translatedFile)
                .forEach { name -> files?.remove(name) }
        }
        edit(contactId) { messages -> messages.filterNot { it.isExpired(now) } }
        gone[contactId] = expired.map(ChatMessage::id)
    }
    return gone
}

/** Завершает трансляции, чей срок вышел к [now]: координаты стираются, карточка остаётся (C-0118, ADR-105). */
internal fun MessagesStore.finishOverdue(now: Long) {
    for ((contactId, list) in chats.value) {
        if (list.none { it.location?.isOverdue(now) == true }) continue
        edit(contactId) { messages ->
            messages.map { message ->
                val place = message.location
                if (place?.isOverdue(now) == true) message.copy(location = place.finished()) else message
            }
        }
    }
}

/** Ближайшее истечение по всей истории — исчезающего или трансляции, секунды Unix; `null` — ждать нечего. */
internal fun MessagesStore.nextExpiry(): Long? = chats.value.values.asSequence().flatten()
    .flatMap { sequenceOf(it.expiresAt, it.location?.takeUnless(ChatLocation::ended)?.until) }
    .filterNotNull()
    .minOrNull()

/**
 * Чистильщик исчезающих: [purge] — сейчас; будильник — корутина до ближайшего истечения, переставляется при каждом
 * изменении истории. Сон телефона может задержать будильник — поэтому ещё при старте, выходе на передний план и
 * открытии чата.
 *
 * @property core общая основа сообщений.
 */
internal class DisappearingCleaner(private val core: MessagesCore) {
    /** Будильник; `null` — не запущен. */
    private var alarm: Job? = null

    /** Стирает истёкшие сейчас, снимает их закреп и завершает трансляции, чей срок вышел. */
    fun purge() {
        core.parts.store.finishOverdue(core.now())
        val gone = core.parts.store.purgeExpired(core.now())
        if (gone.isEmpty()) return
        for ((contactId, ids) in gone) {
            ids.forEach { id -> core.parts.prefs.setPinnedMessage(contactId, id, pinned = false) }
        }
        AppLog.note("сообщения: исчезли — ${gone.values.sumOf { it.size }}")
    }

    /** Запускает будильник (один раз): ждёт ближайшего истечения, стирает, ждёт следующего. */
    fun start() {
        if (alarm != null) return
        purge()
        alarm = core.scope.launch {
            core.parts.store.chats.map { core.parts.store.nextExpiry() }.distinctUntilChanged().collectLatest {
                // Часы телефона могут отставать от задержки: ждать, пока ближайшее и правда не истечёт.
                while (true) {
                    val next = core.parts.store.nextExpiry() ?: break
                    val wait = (next - core.now()) * MILLIS_PER_SECOND
                    if (wait > 0) delay(wait) else purge()
                }
            }
        }
    }

    /** Значения чистильщика. */
    private companion object {
        /** Миллисекунд в секунде. */
        const val MILLIS_PER_SECOND = 1_000L
    }
}
