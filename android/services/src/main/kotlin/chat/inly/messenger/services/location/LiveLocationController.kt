/*
 * LiveLocationController.kt
 * Inly Android · Services · Геопозиция
 *
 * Что делает: ведёт трансляции этого телефона: берёт точки, решает, когда их слать, и завершает передачу по кнопке,
 * сроку, выходу из группы, удалению сообщения или чата, блокировке и отзыву разрешения.
 * Зачем: правила приватности и расхода батареи в одном месте и под тестом (C-0118, ADR-105).
 * Связи: MessageSender.sendLocation (начало), MessagesBackend.updateLocation (точки и конец), LiveJournal,
 * LocationSource; создаёт MessagesGraph; на iOS — LiveLocationController.swift; тест — LiveLocationControllerTest.
 */

package chat.inly.messenger.services.location

import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.models.groups.GroupChat
import chat.inly.messenger.models.messages.ChatLocation
import chat.inly.messenger.models.messages.MessageDelivery
import chat.inly.messenger.services.backend.BackendError
import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.messages.LocationUpdate
import chat.inly.messenger.services.messages.MessageFailure
import chat.inly.messenger.services.messages.MessageSender
import chat.inly.messenger.services.messages.MessagesParts
import chat.inly.messenger.services.messages.update
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Кому сейчас можно передавать точку.
 *
 * @property allows чат ещё доступен: контакт не удалён и не заблокирован, я в группе.
 * @property members состав группы по ключу чата без меня; `null` — личный чат.
 */
internal class LiveAudience(val allows: (String) -> Boolean, val members: (String) -> Set<String>?)

/**
 * Трансляции этого телефона.
 *
 * @property parts история, сервер и часы сообщений.
 * @property sender отправка первого сообщения.
 * @property source точки телефона.
 * @property journal журнал на диске.
 * @property audience доступность чатов; новое значение — повод проверить идущие.
 * @property scope область приложения.
 */
@Suppress("TooManyFunctions") // по функции на причину начала, обновления и остановки
internal class LiveLocationController(
    private val parts: MessagesParts,
    private val sender: MessageSender,
    override val source: LocationSource,
    private val journal: LiveJournal,
    private val audience: Flow<LiveAudience>,
    private val scope: CoroutineScope,
) : LiveLocationService {
    /** Все записи журнала: идущие и ждущие отправки конца. */
    private val shares = MutableStateFlow(journal.read())

    /** Начато при этом запуске или приложение уже открывали: до этого система точек в фоне не даёт. */
    private val resumed = MutableStateFlow(false)

    override val running: StateFlow<List<LiveShare>> = combine(shares, resumed) { list, ready ->
        if (ready) list.filterNot(LiveShare::stopped) else emptyList()
    }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    /** Последняя точка телефона. */
    @Volatile
    private var latest: LocationFix? = null

    /** Последнее известное о доступности чатов. */
    @Volatile
    private var access: LiveAudience? = null

    /** Что и когда ушло последним по каждой трансляции. */
    private val sent = ConcurrentHashMap<String, Sent>()

    /** Одна отправка за раз: точки и конец не обгоняют друг друга. */
    private val lock = Mutex()

    /** Последняя отправленная точка [fix] и время попытки [at]. */
    private data class Sent(val fix: LocationFix?, val at: Long)

    init {
        // Данные аккаунта стёрты: сообщать о конце некому и не от кого.
        parts.store.onErased = { change { emptyList() } }
        scope.launch {
            combine(shares, parts.store.chats, audience) { _, _, current -> current }.collect { current ->
                access = current
                reconcile()
            }
        }
        scope.launch { running.map { it.isNotEmpty() }.distinctUntilChanged().collectLatest { if (it) broadcast() } }
        scope.launch {
            shares.map { list -> list.any(LiveShare::stopped) }.distinctUntilChanged().collectLatest { pending ->
                while (pending) {
                    finishStopped()
                    delay(RETRY_MILLIS)
                }
            }
        }
    }

    override suspend fun send(contactId: String, text: String, fix: LocationFix): MessageFailure? =
        sender.sendLocation(text, contactId, point(fix))

    override suspend fun start(
        contactId: String,
        text: String,
        fix: LocationFix,
        seconds: Int,
    ): MessageFailure? = start(contactId, text, fix, seconds) {}

    /** То же; [onQueued] получает id трансляции до отправки: по нему её останавливает отбой SOS. */
    suspend fun start(
        contactId: String,
        text: String,
        fix: LocationFix,
        seconds: Int,
        onQueued: (String) -> Unit,
    ): MessageFailure? {
        if (seconds !in ChatLocation.DURATIONS) return MessageFailure.REJECTED
        shares.value.filter { it.contactId == contactId && !it.stopped }.forEach { stop(it.clientId) }
        latest = fix
        val until = parts.wallClock.nowEpochSeconds() + seconds
        val location = point(fix).copy(liveSeconds = seconds, until = until)
        return sender.sendLocation(text, contactId, location) { clientId ->
            sent[clientId] = Sent(fix, parts.wallClock.nowEpochSeconds())
            change { it + LiveShare(clientId, contactId, text, seconds, until) }
            resumed.value = true
            onQueued(clientId)
        }
    }

    override fun stop(clientId: String) {
        val share = shares.value.firstOrNull { it.clientId == clientId && !it.stopped } ?: return
        // Сначала журнал: даже если процесс умрёт сейчас, конец уйдёт после запуска.
        change { list -> list.map { if (it.clientId == clientId) it.copy(stopped = true) else it } }
        parts.store.update(share.contactId, clientId) { it.copy(location = it.location?.finished()) }
        AppLog.note("геопозиция: трансляция остановлена")
    }

    override fun stopAll() {
        shares.value.filterNot(LiveShare::stopped).forEach { stop(it.clientId) }
    }

    override fun onForeground() {
        if (shares.value.any { !it.stopped } && source.access() == LocationAccess.NONE) stopAll()
        resumed.value = true
        scope.launch { finishStopped() }
    }

    /** Меняет журнал и пишет его на диск. */
    private fun change(edit: (List<LiveShare>) -> List<LiveShare>) {
        synchronized(journal) {
            val before = shares.value
            shares.update(edit)
            if (shares.value != before) journal.write(shares.value)
        }
    }

    /** Сверяет трансляции с историей и составом: причина исчезла — передача прекращается. */
    private fun reconcile() {
        val now = parts.wallClock.nowEpochSeconds()
        for (share in shares.value.filterNot(LiveShare::stopped)) {
            val row = parts.store.message(share.contactId, share.clientId)
            val alive = row != null && !row.deleted && row.location?.isRunning(now) == true &&
                access?.allows?.invoke(share.contactId) != false
            when {
                !alive -> stop(share.clientId)
                share.messageId == null && row.delivery == MessageDelivery.SENT -> accepted(share, row.id)
            }
        }
    }

    /** Сервер принял начало: запоминаем id и состав группы — новичкам точка не уходит. */
    private fun accepted(share: LiveShare, id: String) {
        val members = share.contactId.takeIf(GroupChat::isGroup)?.let { access?.members?.invoke(it).orEmpty() }
        change { list ->
            list.map { if (it.clientId == share.clientId) it.copy(messageId = id, members = members) else it }
        }
    }

    /** Пока есть трансляции: точки телефона и проверка сроков. */
    private suspend fun broadcast() = coroutineScope {
        launch {
            source.fixes(FIX_INTERVAL_MILLIS).collect { fix ->
                latest = fix
                offerAll()
            }
        }
        while (true) {
            delay(TICK_MILLIS)
            if (source.access() == LocationAccess.NONE) stopAll()
            reconcile()
            offerAll()
        }
    }

    private suspend fun offerAll() = lock.withLock {
        for (share in running.value) offer(share)
    }

    /** Отправляет последнюю точку [share], если пора. */
    @Suppress("ReturnCount") // выходы — причины ничего не слать: рано, строки нет, уже завершена, ещё в очереди
    private suspend fun offer(share: LiveShare) {
        val fix = latest ?: return
        val now = parts.wallClock.nowEpochSeconds()
        if (!isDue(sent[share.clientId]?.fix, sent[share.clientId]?.at, fix, now)) return
        val row = parts.store.message(share.contactId, share.clientId) ?: return
        val next = row.location?.updatedBy(point(fix).copy(liveSeconds = share.seconds)) ?: return
        if (next.ended) return
        sent[share.clientId] = Sent(sent[share.clientId]?.fix, now)
        val id = share.messageId
        if (id == null) {
            // Начало ещё в очереди: когда сеть вернётся, уйдёт свежая точка.
            sent[share.clientId] = Sent(fix, now)
            show(share, next)
            return
        }
        when (val reply = parts.backend.updateLocation(update(share, id, next))) {
            is BackendResult.Success -> {
                sent[share.clientId] = Sent(fix, now)
                show(share, next)
            }
            is BackendResult.Failure -> if (reply.error.isFinal) {
                AppLog.note("геопозиция: сервер отказал, трансляция завершена")
                change { list -> list.filterNot { it.clientId == share.clientId } }
                parts.store.update(share.contactId, share.clientId) { it.copy(location = it.location?.finished()) }
            }
        }
    }

    /** Своя карточка показывает то, что видят собеседники. Остановленную не оживляем. */
    private fun show(share: LiveShare, next: ChatLocation) {
        parts.store.update(share.contactId, share.clientId) { it.copy(location = it.location?.updatedBy(next)) }
    }

    /** Сообщает собеседникам о конце остановленных; без сети остаётся в журнале до следующей попытки. */
    private suspend fun finishStopped() = lock.withLock {
        val now = parts.wallClock.nowEpochSeconds()
        for (share in shares.value.filter(LiveShare::stopped)) {
            val row = parts.store.message(share.contactId, share.clientId)
            val id = share.messageId ?: row?.takeIf { it.delivery == MessageDelivery.SENT }?.id
            val done = when {
                // Начало не принято: строки уже нет или она уйдёт из очереди сразу завершённой.
                id == null -> row == null || share.until <= now
                row?.deleted == true || now > share.until + KEEP_SECONDS -> true
                else -> {
                    val members = share.members ?: access?.members?.invoke(share.contactId)
                    val end = ChatLocation(null, null, null, now, share.seconds, ended = true)
                    val reply = parts.backend.updateLocation(update(share.copy(members = members), id, end))
                    reply is BackendResult.Success || (reply as BackendResult.Failure).error.isFinal
                }
            }
            if (done) {
                sent.remove(share.clientId)
                change { list -> list.filterNot { it.clientId == share.clientId } }
            }
        }
    }

    private fun update(share: LiveShare, id: String, location: ChatLocation) =
        LocationUpdate(id, share.clientId, share.contactId, share.text, location, share.members)

    /** Правила отправки. */
    internal companion object {
        /** Как часто просим точку у системы, мс. */
        const val FIX_INTERVAL_MILLIS = 20_000L

        /** Проверка срока и «пульса», мс. */
        const val TICK_MILLIS = 15_000L

        /** Повтор отправки конца без сети, мс. */
        const val RETRY_MILLIS = 30_000L

        /** Чаще этого точки не уходят, с. */
        const val MIN_GAP_SECONDS = 15L

        /** Без движения точка подтверждается раз в столько секунд. */
        const val PULSE_SECONDS = 120L

        /** Сдвиг, заметный на карте, м. */
        const val MIN_SHIFT_METERS = 20.0

        /** Сколько пытаться сообщить о конце после срока, с: получатель завершает показ сам. */
        const val KEEP_SECONDS = 86_400L
        private const val EARTH_RADIUS_METERS = 6_371_000.0

        /** Точка [fix] в виде разовой геопозиции: координаты округлены. */
        fun point(fix: LocationFix): ChatLocation = ChatLocation(
            latitude = ChatLocation.rounded(fix.latitude),
            longitude = ChatLocation.rounded(fix.longitude),
            accuracy = fix.accuracy?.coerceIn(0, ChatLocation.MAX_ACCURACY),
            at = fix.at,
        )

        /** Пора ли слать [fix] после точки [last], отправленной в [at]. */
        fun isDue(last: LocationFix?, at: Long?, fix: LocationFix, now: Long): Boolean {
            val gap = now - (at ?: return true)
            return when {
                gap < MIN_GAP_SECONDS -> false
                last == null -> true
                // Новой точки нет — повторять старую незачем: получатель видит её возраст.
                fix.at <= last.at -> false
                else -> gap >= PULSE_SECONDS || distance(last, fix) >= MIN_SHIFT_METERS
            }
        }

        /** Расстояние между точками, м. */
        fun distance(from: LocationFix, to: LocationFix): Double {
            val lat = Math.toRadians(to.latitude - from.latitude)
            val lon = Math.toRadians(to.longitude - from.longitude)
            val a = sin(lat / 2).pow(2) +
                cos(Math.toRadians(from.latitude)) * cos(Math.toRadians(to.latitude)) * sin(lon / 2).pow(2)
            return 2 * EARTH_RADIUS_METERS * asin(sqrt(a.coerceIn(0.0, 1.0)))
        }
    }
}

/** Повтор не поможет: сообщения или доступа больше нет. Сеть, перегрузка и смена устройств — временное. */
private val BackendError.isFinal: Boolean
    get() = this is BackendError.Http && status in FINAL_STATUSES

/** Неверный запрос, нет доступа, нет сообщения, удалено. */
@Suppress("MagicNumber") // коды HTTP
private val FINAL_STATUSES = setOf(400, 403, 404, 410)
