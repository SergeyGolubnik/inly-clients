/*
 * ChatGeoTest.kt
 * Inly Android · Features · Тесты
 *
 * Что делает: проверяет геопозицию на экране чата: лист, разрешение, отправку, трансляцию, карту и подписи карточек.
 * Зачем: без открытого листа и нажатия точка не запрашивается и не уходит (C-0118).
 * Связи: ChatGeo, ChatCards, ChatRig.
 */

package chat.inly.messenger.features.communication.chat

import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.features.communication.chat.ChatRig.Companion.CHAT
import chat.inly.messenger.features.communication.chat.views.shownPlaces
import chat.inly.messenger.models.communication.Contact
import chat.inly.messenger.models.messages.ChatLocation
import chat.inly.messenger.models.messages.ChatMessage
import chat.inly.messenger.services.location.LiveLocationService
import chat.inly.messenger.services.location.LiveShare
import chat.inly.messenger.services.location.LocationAccess
import chat.inly.messenger.services.location.LocationFix
import chat.inly.messenger.services.location.LocationSource
import chat.inly.messenger.services.messages.MessageFailure
import chat.inly.messenger.services.messages.MessagesState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Геопозиция в чате. */
@OptIn(ExperimentalCoroutinesApi::class)
class ChatGeoTest {
    private val rig = ChatRig()
    private val service = Service()

    /** Главный диспетчер выполняет действия сразу. */
    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    /** Возвращаем диспетчер. */
    @After
    fun tearDown() = Dispatchers.resetMain()

    /** Точка ищется только при открытом листе и уходит один раз. */
    @Test
    fun pointNeedsOpenSheetAndTap() = runTest {
        val model = open()
        assertTrue(model.uiState.value.geo.available)
        assertEquals(0, service.listeners)
        model.geo.open()
        assertEquals(LocationAccess.NONE, model.uiState.value.geo.sheet?.access)
        assertEquals(0, service.listeners)
        // Разрешили: появляется точка.
        service.access = LocationAccess.APPROXIMATE
        model.geo.refresh()
        service.points.emit(FIX)
        assertEquals(FIX, model.uiState.value.geo.sheet?.fix)
        assertTrue(service.sent.isEmpty())
        repeat(2) { model.geo.send(FIX, "Point") }
        assertEquals(listOf("point:$CHAT"), service.sent)
        assertNull(model.uiState.value.geo.sheet)
        assertEquals(0, service.listeners)
        // Свёрнутое приложение точку не ищет.
        model.geo.open()
        assertEquals(1, service.listeners)
        model.onDisappear()
        assertEquals(0, service.listeners)
    }

    /** Трансляция видна в чате и останавливается; заблокированному не уходит. */
    @Test
    fun liveIsVisibleAndStops() = runTest {
        service.access = LocationAccess.PRECISE
        val model = open()
        model.geo.open()
        model.geo.start(FIX, "Live", 900)
        assertEquals(listOf("live:$CHAT:900"), service.sent)
        assertTrue(model.uiState.value.geo.isRunning("k"))
        model.geo.stop()
        assertNull(model.uiState.value.geo.running)
        rig.setContact(Contact(id = CHAT, blocked = true))
        model.geo.open()
        assertNull(model.uiState.value.geo.sheet)
        model.onDisappear()
    }

    /** Карта: разовая точка — одна, трансляция — со всеми идущими; карточка говорит о конце словами. */
    @Test
    fun mapAndCards() = runTest {
        val model = open()
        val live = ChatLocation(1.0, 1.0, 12, 100, 900, until = 1_000)
        show(
            rig.incoming("a", "Live").copy(location = live),
            rig.outgoing("b", "Live").copy(location = live),
            rig.incoming("c", "Point").copy(location = ChatLocation(2.0, 2.0, null, 100)),
            rig.incoming("d", "Live").copy(location = live.finished(), editedAt = 5),
        )
        val state = model.uiState.value
        assertEquals(setOf("a", "b"), state.shownPlaces("a").map { it.id }.toSet())
        assertEquals(listOf("c"), state.shownPlaces("c").map { it.id })
        val ended = rig.row(model, "d")
        assertEquals(listOf(UiText.Res(R.string.chat_location_ended)), ended.location?.details)
        assertTrue(ended.meta is UiText.Raw)
        assertFalse(ended.canForward || ended.canEdit)
        assertNull(ended.copyText)
        assertEquals(3, rig.row(model, "a").location?.details?.size)
        model.onDisappear()
    }

    private fun show(vararg messages: ChatMessage) {
        rig.messages.mutableState.value = MessagesState(chats = mapOf(CHAT to messages.toList()))
    }

    private fun TestScope.open(): ChatViewModel {
        val model = rig.model(location = service)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.uiState.collect {} }
        model.onAppear()
        return model
    }

    /** Служба геопозиции теста. */
    private class Service : LiveLocationService, LocationSource {
        val points = MutableSharedFlow<LocationFix>()
        val sent = mutableListOf<String>()
        var access = LocationAccess.NONE
        val listeners: Int get() = points.subscriptionCount.value
        override val source: LocationSource get() = this
        override val running = MutableStateFlow(emptyList<LiveShare>())

        override fun access() = access

        override fun isEnabled() = true

        override fun fixes(intervalMillis: Long): Flow<LocationFix> = points

        override suspend fun send(contactId: String, text: String, fix: LocationFix): MessageFailure? {
            sent += "point:$contactId"
            return null
        }

        override suspend fun start(contactId: String, text: String, fix: LocationFix, seconds: Int): MessageFailure? {
            sent += "live:$contactId:$seconds"
            running.value = listOf(LiveShare("k", contactId, text, seconds, 1_000))
            return null
        }

        override fun stop(clientId: String) {
            running.value = emptyList()
        }

        override fun stopAll() = stop("")

        override fun onForeground() = Unit
    }

    private companion object {
        val FIX = LocationFix(1.0, 1.0, 10, 100)
    }
}
