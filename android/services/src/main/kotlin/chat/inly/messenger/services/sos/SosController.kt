/*
 * SosController.kt
 * Inly Android · Services · SOS
 *
 * Что делает: ведёт SOS близким (C-0117, ADR-108): отсчёт, отдельное сообщение каждому, точка следом, отбой.
 * Зачем: до конца отсчёта в очереди ничего нет, а после него отправка не зависит от экрана и переживает перезапуск.
 * Связи: MessageSender.sendSos и sendLocation, история чатов (доставка), SosStore; создаёт MessagesGraph;
 * на iOS — SosService.swift; тест — SosControllerTest.
 */

package chat.inly.messenger.services.sos

import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.models.messages.ChatLocation
import chat.inly.messenger.models.messages.ChatMessage
import chat.inly.messenger.models.messages.MessageDelivery
import chat.inly.messenger.models.messages.SosKind
import chat.inly.messenger.models.messages.SosMark
import chat.inly.messenger.services.location.LocationAccess
import chat.inly.messenger.services.location.LocationFix
import chat.inly.messenger.services.location.LocationSource
import chat.inly.messenger.services.messages.MessageFailure
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.ZoneId
import java.util.UUID

/**
 * Сообщения для SOS: узкая часть сервиса чатов.
 *
 * @property chats история по чатам.
 * @property send SOS или отбой: контакт, текст, отметка.
 * @property sendPlace точка: контакт, текст, точка, её id в очереди.
 * @property startLive трансляция: контакт, текст, точка, её id в очереди.
 * @property stopLive остановить трансляцию по id; законченную не трогает.
 * @property retry повтор: id, контакт.
 * @property remove убрать у себя: id, контакт.
 */
internal class SosMessages(
    val chats: Flow<Map<String, List<ChatMessage>>>,
    val send: suspend (String, String, SosMark) -> MessageFailure?,
    val sendPlace: suspend (String, String, LocationFix, (String) -> Unit) -> MessageFailure?,
    val startLive: suspend (String, String, LocationFix, (String) -> Unit) -> MessageFailure?,
    val stopLive: (String) -> Unit,
    val retry: suspend (String, String) -> MessageFailure?,
    val remove: (String, String) -> Unit,
)

/**
 * SOS этого телефона.
 *
 * @property messages отправка и история.
 * @property store сохранённое.
 * @property source точки телефона.
 * @property allowed кому можно писать; `null` — список контактов ещё не загружен.
 * @property scope область приложения.
 * @property now секунды Unix.
 */
internal class SosController(
    private val messages: SosMessages,
    private val store: SosStore,
    private val source: LocationSource,
    private val allowed: Flow<Set<String>?>,
    private val scope: CoroutineScope,
    private val now: () -> Long,
) : SosService {
    /** Осталось секунд; `null` — отсчёта нет. */
    private val left = MutableStateFlow<Int?>(null)

    /** Поиск точки; после перезапуска не продолжается. */
    private val place = MutableStateFlow(SosPlace.NONE)

    /** Кому сообщение ещё только встаёт в очередь: это «отправляется», а не «удалено». */
    private val leaving = MutableStateFlow<Set<String>>(emptySet())

    /** Идущий отсчёт. */
    private var countdown: Job? = null

    override val state: StateFlow<SosState> =
        combine(
            store.saved,
            messages.chats,
            allowed,
            left,
            place.combine(leaving, ::Pair),
        ) { saved, chats, ids, seconds, live ->
            dropUnsent(saved.alert, chats)
            SosState(
                isLoaded = true,
                people = saved.people.filter { ids == null || it in ids },
                withPlace = saved.place,
                secondsLeft = seconds,
                alert = saved.alert?.view(chats, live.first, live.second),
                button = !saved.hidden,
                live = saved.live,
            )
        }.stateIn(scope, SharingStarted.Eagerly, SosState())

    override fun choose(contactId: String, chosen: Boolean) {
        scope.launch {
            // Удалённые контакты места не занимают.
            val known = allowed.first()
            store.change { saved ->
                val others = saved.people.filter { it != contactId && (known == null || it in known) }
                when {
                    // Повторный выбор не переставляет человека в конец.
                    chosen && contactId in saved.people -> saved
                    chosen && others.size < SosService.MAX_PEOPLE -> saved.copy(people = others + contactId)
                    else -> saved.copy(people = others)
                }
            }
        }
    }

    override fun setWithPlace(enabled: Boolean) {
        scope.launch { store.change { it.copy(place = enabled) } }
    }

    override fun setLive(enabled: Boolean) {
        scope.launch { store.change { it.copy(live = enabled) } }
    }

    override fun setButton(shown: Boolean) {
        scope.launch { store.change { it.copy(hidden = !shown) } }
    }

    override fun arm(texts: SosTexts, seconds: Int) {
        val current = state.value
        val busy = countdown?.isActive == true || current.alert?.ended == false
        if (busy || current.people.isEmpty()) return
        left.value = seconds
        countdown = scope.launch {
            for (rest in seconds downTo 1) {
                left.value = rest
                delay(SECOND)
            }
            left.value = null
            // С этого места отмены нет, есть отбой: disarm останавливает только отсчёт.
            scope.launch { fire(texts, current.people) }
        }
    }

    override fun disarm() {
        countdown?.cancel()
        countdown = null
        left.value = null
    }

    /** Сначала запись о SOS, потом сообщения: после перезапуска отбой найдёт всех. */
    private suspend fun fire(texts: SosTexts, people: List<String>) {
        val alert = SavedAlert(UUID.randomUUID().toString(), now(), people.take(SosService.MAX_PEOPLE))
        val mark = SosMark.at(SosKind.ON, alert.id, alert.at, ZoneId.systemDefault())
        place.value = SosPlace.NONE
        leaving.value = alert.people.toSet()
        store.change { it.copy(alert = alert) }
        AppLog.note("sos: отправка, получателей ${alert.people.size}")
        send(alert.people, texts.alert, mark)
        val saved = store.saved.first()
        when {
            saved.live -> sendPlace(alert, texts.live, live = true)
            saved.place -> sendPlace(alert, texts.place, live = false)
        }
    }

    /** Отдельное сообщение каждому: сбой у одного не держит остальных. */
    private fun send(people: List<String>, text: String, mark: SosMark) {
        leaving.value = people.toSet()
        people.forEach { id ->
            scope.launch {
                try {
                    messages.send(id, text, mark)
                } finally {
                    leaving.update { it - id }
                }
            }
        }
    }

    /** Точка или трансляция [live] ищется уже после SOS и не задерживает его; отбой раньше точки её отменяет. */
    private suspend fun sendPlace(alert: SavedAlert, text: String, live: Boolean) {
        place.value = SosPlace.SEARCHING
        val fix = if (source.access() == LocationAccess.NONE || !source.isEnabled()) null else findPlace()
        val active = store.saved.first().alert?.takeIf { it.id == alert.id && !it.ended }
        place.value = when {
            active == null -> SosPlace.NONE
            fix == null -> SosPlace.MISSING
            live -> SosPlace.LIVE
            else -> SosPlace.ADDED
        }
        if (active == null || fix == null) return
        val start = if (live) messages.startLive else messages.sendPlace
        alert.people.forEach { id ->
            scope.launch { start(id, text, fix) { row -> remember(alert.id, id, row) } }
        }
    }

    /** Точка или трансляция встала в очередь: отбой её уберёт или остановит. Отбой уже был — останавливаем сразу. */
    private fun remember(alertId: String, contactId: String, messageId: String) {
        scope.launch {
            store.change { saved ->
                val alert = saved.alert?.takeIf { it.id == alertId } ?: return@change saved
                saved.copy(alert = alert.copy(places = alert.places + (contactId to messageId)))
            }
            val active = store.saved.first().alert?.takeIf { it.id == alertId && !it.ended }
            if (active == null) messages.stopLive(messageId)
        }
    }

    /** Точная точка сразу, иначе лучшая за [SEARCH_MILLIS]. */
    private suspend fun findPlace(): LocationFix? {
        // Лучшая из полученных.
        var best: LocationFix? = null
        withTimeoutOrNull(SEARCH_MILLIS) {
            source.fixes(SECOND)
                .onEach { fix -> if (best == null || radius(fix) <= radius(best)) best = fix }
                .firstOrNull { radius(it) <= GOOD_METERS }
        }
        return best
    }

    override fun standDown(text: String) {
        scope.launch {
            val alert = store.saved.first().alert?.takeIf { !it.ended } ?: return@launch
            leaving.value = alert.people.toSet()
            store.change { it.copy(alert = (it.alert ?: alert).copy(ended = true)) }
            // Отбой идёт и тем, кому SOS «не отправлен»: ответ сервера мог потеряться (ADR-108).
            val mark = SosMark.at(SosKind.OFF, alert.id, now(), ZoneId.systemDefault())
            send(alert.people, text, mark)
        }
    }

    /** После отбоя трансляции кончаются, а неотправленное убирается, иначе оно ушло бы при появлении сети. */
    private fun dropUnsent(alert: SavedAlert?, chats: Map<String, List<ChatMessage>>) {
        if (alert?.ended != true) return
        alert.places.values.forEach(messages.stopLive)
        alert.people.forEach { id ->
            val place = chats[id]?.firstOrNull { it.outgoing && it.id == alert.places[id] }
            listOfNotNull(chats[id]?.message(alert.id, SosKind.ON), place)
                .filter { it.delivery == MessageDelivery.FAILED }
                .forEach { messages.remove(it.id, id) }
        }
    }

    override fun retry() {
        scope.launch {
            val alert = store.saved.first().alert ?: return@launch
            val kind = if (alert.ended) SosKind.OFF else SosKind.ON
            val chats = messages.chats.first()
            alert.people.forEach { id ->
                chats[id]?.message(alert.id, kind)?.takeIf { it.delivery == MessageDelivery.FAILED }
                    ?.let { message -> scope.launch { messages.retry(message.id, id) } }
            }
        }
    }

    override fun finish() {
        scope.launch { store.change { if (it.alert?.ended == true) it.copy(alert = null) else it } }
    }

    internal companion object {
        /** Срок трансляции при SOS, секунды: самый долгий, раньше её кончает отбой. */
        val LIVE_SECONDS = ChatLocation.DURATIONS.last()

        private const val SECOND = 1_000L

        /** Дольше точку не ищем, мс. */
        private const val SEARCH_MILLIS = 30_000L

        /** С такой точностью больше не ждём, метры. */
        private const val GOOD_METERS = 100

        /** Точка без точности — хуже любой известной. */
        private fun radius(fix: LocationFix?): Int = fix?.accuracy ?: Int.MAX_VALUE
    }
}

/** Моё сообщение SOS [id] вида [kind]. */
private fun List<ChatMessage>.message(id: String, kind: SosKind): ChatMessage? =
    lastOrNull { it.outgoing && it.displaySos?.id == id && it.displaySos?.kind == kind }

/** Доставка каждому по истории чатов. */
private fun SavedAlert.view(chats: Map<String, List<ChatMessage>>, place: SosPlace, leaving: Set<String>): SosAlert {
    // После отбоя важна доставка отбоя.
    val kind = if (ended) SosKind.OFF else SosKind.ON
    val rows = people.map { person ->
        val status = statusOf(chats[person]?.message(id, kind))
        SosRow(person, if (status == SosStatus.GONE && person in leaving) SosStatus.SENDING else status)
    }
    return SosAlert(id, at, ended, rows, place)
}

/** Состояние по сообщению. */
private fun statusOf(message: ChatMessage?): SosStatus = when (message?.delivery) {
    null -> SosStatus.GONE
    MessageDelivery.SENDING -> SosStatus.SENDING
    MessageDelivery.FAILED ->
        if (message.failureCode == MessageFailure.NETWORK.code) SosStatus.WAITING else SosStatus.FAILED
    MessageDelivery.SENT -> when {
        message.readAt != null -> SosStatus.READ
        message.deliveredAt != null -> SosStatus.DELIVERED
        else -> SosStatus.SENT
    }
}
