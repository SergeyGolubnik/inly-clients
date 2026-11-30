/*
 * LiveCallLauncherTest.kt
 * Inly Android · Services · Тесты · Звонки
 *
 * Что делает: проверяет начало звонков из экранов: заявка контакту и по ссылке — адресат, видео, имя только при
 * «Показывать моё имя», новый ключ на каждый звонок; «Отклонить» ссылку идёт на сервер.
 * Зачем: имя на странице гостя — персональные данные: оно уходит только по явному «Показывать моё имя».
 * Связи: проверяет LiveCallLauncher на FakeCallService, FakeCommunicationPreferences и FakeCallBackend.
 */

package chat.inly.messenger.services.call

import chat.inly.messenger.models.call.CallTarget
import chat.inly.messenger.services.communication.CommunicationPrefs
import chat.inly.messenger.services.testing.FakeCallService
import chat.inly.messenger.services.testing.FakeCommunicationPreferences
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Тесты начала звонков. */
class LiveCallLauncherTest {
    /** Движок звонков. */
    private val calls = FakeCallService()

    /** Данные «Общения» на телефоне. */
    private val preferences = FakeCommunicationPreferences()

    /** Сервер звонков. */
    private val backend = FakeCallBackend()

    /** Счётчик ключей. */
    private var counter = 0

    /** Начало звонков под проверкой. */
    private val launcher = LiveCallLauncher(calls, preferences, backend, { "id-${counter++}" })

    /** Звонок контакту: адресат из выбора; имя уходит только при «Показывать моё имя». */
    @Test
    fun contactCallCarriesChoiceAndOptionalName() = runTest {
        // Дано: имя «Аня», «Показывать моё имя» включено.
        preferences.mutablePrefs.value = CommunicationPrefs(isLoaded = true, displayName = " Аня ", showName = true)

        // Когда: звонок контакту.
        launcher.place(placement(CallTarget.Contact("c1")))

        // Тогда: заявка с адресатом и именем без пробелов.
        val request = calls.calls.single()
        assertEquals(CallTarget.Contact("c1"), request.target)
        assertFalse(request.video)
        assertEquals("Аня", request.label)
        assertTrue(request.previewName)
    }

    /** Видеозвонок: выбор «Видео» доходит до заявки. */
    @Test
    fun videoPlacementReachesRequest() = runTest {
        // Когда: видеозвонок контакту.
        launcher.place(placement(CallTarget.Contact("c1"), video = true))

        // Тогда: заявка помечена видео.
        assertTrue(calls.calls.single().video)
    }

    /** «Показывать моё имя» выключено — имени в заявке нет и в превью ссылки тоже. */
    @Test
    fun nameIsNotSentWhenHidden() = runTest {
        // Дано: имя задано, но показывать его нельзя.
        preferences.mutablePrefs.value = CommunicationPrefs(isLoaded = true, displayName = "Аня", showName = false)

        // Когда: звонок по ссылке.
        launcher.place(placement(CallTarget.Link()))

        // Тогда: ссылка без имени и без имени в превью.
        val request = calls.calls.single()
        assertEquals(CallTarget.Link(), request.target)
        assertNull(request.label)
        assertFalse(request.previewName)
    }

    /** Каждый звонок получает новый ключ идемпотентности. */
    @Test
    fun everyCallHasNewClientId() = runTest {
        // Выбор из листа набора: звонок контакту c1.
        val placement = placement(CallTarget.Contact("c1"))

        // Когда: два звонка подряд.
        launcher.place(placement)
        launcher.place(placement)

        // Тогда: ключи разные.
        assertNotEquals(calls.calls[0].clientId, calls.calls[1].clientId)
    }

    /** «Отклонить» ссылку-звонок уходит на сервер. */
    @Test
    fun declineLinkCallGoesToServer() = runTest {
        // Когда: отклонили ссылку-звонок.
        launcher.declineLinkCall("call-1")

        // Тогда: сервер получил decline.
        assertEquals(listOf("call-1"), backend.declined)
    }

    /** Выбор из листа набора: кому звоним и видеозвонок ли это. */
    private fun placement(target: CallTarget, video: Boolean = false): CallPlacement = CallPlacement(target, video)
}
