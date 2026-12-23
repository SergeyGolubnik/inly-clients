/*
 * ChatGeo.kt
 * Inly Android · Features · Общение · Чат
 *
 * Что делает: геопозиция в чате: лист отправки с точкой телефона, разовая отправка, трансляция, остановка и карта.
 * Зачем: точка запрашивается, только пока лист открыт, и уходит лишь по нажатию (C-0118, ADR-105).
 * Связи: LiveLocationService (:services), ChatLocationSheet, ChatLocationViewer, ChatLiveBanner; тест — ChatGeoTest.
 */

package chat.inly.messenger.features.communication.chat

import androidx.compose.runtime.Immutable
import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.services.location.LiveLocationService
import chat.inly.messenger.services.location.LocationAccess
import chat.inly.messenger.services.location.LocationFix
import chat.inly.messenger.services.messages.MessageFailure
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Геопозиция чата.
 *
 * @property ctx основа контроллеров.
 */
@Suppress("TooManyFunctions") // по методу на действие листа и карты
internal class ChatGeo(private val ctx: ChatContext) {
    private val service: LiveLocationService? = ctx.deps.chat.location

    /** Открытые лист и карта. */
    private val ui = MutableStateFlow(ChatUiState.Geo(available = service != null))

    /** Поиск точки для листа. */
    private var search: Job? = null

    /** Всё о геопозиции для экрана. */
    val state: Flow<ChatUiState.Geo> = service?.running
        ?.map { list -> list.firstOrNull { it.contactId == ctx.contactId } }
        ?.combine(ui) { running, geo -> geo.copy(running = running) }
        ?: ui

    /** «Геопозиция» в меню скрепки. */
    fun open() {
        if (service == null || !ctx.canPost()) return
        ui.update { it.copy(sheet = ChatUiState.GeoSheet()) }
        refresh()
    }

    /** Лист закрыт: точка телефона больше не нужна. */
    fun dismiss() {
        pause()
        ui.update { it.copy(sheet = null) }
    }

    /** Разрешение или настройка могли измениться: спрашиваем систему заново. */
    fun refresh() {
        val source = service?.source ?: return
        if (ui.value.sheet == null) return
        val access = source.access()
        edit { it.copy(access = access, enabled = source.isEnabled()) }
        search?.cancel()
        if (access == LocationAccess.NONE) return
        search = ctx.scope.launch {
            source.fixes(PREVIEW_INTERVAL_MILLIS).collect { fix -> edit { it.copy(fix = fix) } }
        }
    }

    /** Экран скрыт: без просьбы человека точки не берём. */
    fun pause() {
        search?.cancel()
        search = null
    }

    /** Отправляет показанную точку [fix] с запасным текстом [text]. */
    fun send(fix: LocationFix, text: String): Unit = post { it.send(ctx.contactId, text, fix) }

    /** Начинает трансляцию на [seconds] секунд с точки [fix]. */
    fun start(fix: LocationFix, text: String, seconds: Int): Unit =
        post { it.start(ctx.contactId, text, fix, seconds) }

    /** Останавливает трансляцию этого чата. */
    fun stop() {
        val service = service ?: return
        service.running.value.filter { it.contactId == ctx.contactId }.forEach { service.stop(it.clientId) }
    }

    /** Открывает карту на сообщении [rowId]. */
    fun show(rowId: String) {
        ui.update { it.copy(viewer = rowId) }
    }

    /** Карта закрыта. */
    fun hide() {
        ui.update { it.copy(viewer = null) }
    }

    /** На телефоне нет карт. */
    fun noMaps(): Unit = ctx.notice(UiText.Res(R.string.chat_location_noMaps))

    /** Одна отправка за раз; лист закрывается сразу: дальше состояние видно в ленте. */
    private fun post(action: suspend (LiveLocationService) -> MessageFailure?) {
        val service = service ?: return
        if (ui.value.sheet?.sending != false || !ctx.canPost()) return
        edit { it.copy(sending = true) }
        ctx.scope.launch {
            val failure = action(service)
            // Без сети сообщение ждёт в ленте: отдельное уведомление лишнее.
            if (failure != null && failure != MessageFailure.NETWORK) {
                ctx.notice(UiText.Res(R.string.chat_location_failed))
            }
        }
        dismiss()
    }

    private fun edit(change: (ChatUiState.GeoSheet) -> ChatUiState.GeoSheet) {
        ui.update { geo -> geo.copy(sheet = geo.sheet?.let(change)) }
    }

    /** Действия геопозиции для экрана. */
    fun intents(): Intents = Intents(::open, ::dismiss, ::refresh, ::send, ::start, ::stop, ::show, ::hide, ::noMaps)

    /**
     * Действия геопозиции.
     *
     * @property open открыть лист отправки.
     * @property dismiss закрыть лист.
     * @property refresh разрешение могло измениться.
     * @property send отправить точку.
     * @property start начать трансляцию.
     * @property stop остановить трансляцию.
     * @property show открыть карту на сообщении.
     * @property hide закрыть карту.
     * @property noMaps приложения с картами нет.
     */
    @Immutable
    class Intents(
        val open: () -> Unit = {},
        val dismiss: () -> Unit = {},
        val refresh: () -> Unit = {},
        val send: (LocationFix, String) -> Unit = { _, _ -> },
        val start: (LocationFix, String, Int) -> Unit = { _, _, _ -> },
        val stop: () -> Unit = {},
        val show: (String) -> Unit = {},
        val hide: () -> Unit = {},
        val noMaps: () -> Unit = {},
    )

    private companion object {
        /** Точка для предпросмотра, мс. */
        const val PREVIEW_INTERVAL_MILLIS = 3_000L
    }
}
