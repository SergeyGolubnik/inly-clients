/*
 * SosViewModelTest.kt
 * Inly Android · Features · Тесты · SOS
 *
 * Что делает: проверяет заголовки SOS, выбор людей и длину отсчёта.
 * Зачем: экран не должен обещать больше, чем подтвердил сервер (C-0117, ADR-108).
 * Связи: SosViewModel, SosUiState.
 */

package chat.inly.messenger.features.communication.sos

import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.models.communication.Contact
import chat.inly.messenger.services.communication.CommunicationPrefs
import chat.inly.messenger.services.communication.CommunicationState
import chat.inly.messenger.services.sos.SosAlert
import chat.inly.messenger.services.sos.SosPlace
import chat.inly.messenger.services.sos.SosRow
import chat.inly.messenger.services.sos.SosService
import chat.inly.messenger.services.sos.SosState
import chat.inly.messenger.services.sos.SosStatus
import chat.inly.messenger.services.sos.SosTexts
import chat.inly.messenger.services.testing.FakeCommunicationPreferences
import chat.inly.messenger.services.testing.FakeCommunicationService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Экран SOS. */
@OptIn(ExperimentalCoroutinesApi::class)
class SosViewModelTest {
    private val sos = Fake()

    /** Главный диспетчер выполняет действия сразу. */
    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    /** Возвращаем диспетчер. */
    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    /** «SOS отправлен» — только когда сервер принял всё. */
    @Test
    fun titlePromisesOnlyConfirmed() {
        fun title(vararg statuses: SosStatus, ended: Boolean = false) =
            SosAlert("i", 1, ended, statuses.map { SosRow(it.name, it) }, SosPlace.NONE).title()
        assertEquals(R.string.sos_stateSending, title(SosStatus.SENDING, SosStatus.SENT))
        assertEquals(R.string.sos_stateSent, title(SosStatus.SENT, SosStatus.READ))
        assertEquals(R.string.sos_statePartial, title(SosStatus.SENT, SosStatus.WAITING))
        assertEquals(R.string.sos_stateOffline, title(SosStatus.WAITING, SosStatus.WAITING))
        assertEquals(R.string.sos_stateFailed, title(SosStatus.FAILED, SosStatus.GONE))
        assertEquals(R.string.sos_ended, title(SosStatus.WAITING, ended = true))
    }

    /** Заблокированный и удалённый не предлагаются; кнопка вне настроек появляется с первым выбранным. */
    @Test
    fun choicesAndAccessibleCountdown() = runTest {
        val communication = FakeCommunicationService()
        communication.mutableState.value = CommunicationState(
            contacts = listOf(Contact("a"), Contact("b", blocked = true), Contact("c", deleted = true)),
            isLoaded = true,
        )
        val preferences = FakeCommunicationPreferences()
        preferences.mutablePrefs.value = CommunicationPrefs(isLoaded = true, labels = mapOf("a" to "Аня"))
        val model = SosViewModel(sos, communication, preferences, source = null)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.uiState.collect {} }
        assertEquals(listOf("a"), model.uiState.value.choices.map { it.id })
        assertFalse(model.uiState.value.isReady)
        sos.state.value = SosState(isLoaded = true, people = listOf("a"), withPlace = true)
        assertTrue(model.uiState.value.isReady && model.uiState.value.placeDenied)
        assertEquals(UiText.Raw("Аня"), model.uiState.value.chosen.single().name)
        model.onHeld(SosTexts("SOS", "P", "L"), accessible = false)
        model.onHeld(SosTexts("SOS", "P", "L"), accessible = true)
        assertEquals(listOf(5, 10), sos.armed)
    }

    /** Кнопка убрана: её нет ни до, ни после SOS, но пока SOS идёт, она видна для отбоя. */
    @Test
    fun hiddenButtonReturnsOnlyWhileActive() {
        val anna = SosUiState.Person("a", UiText.Raw("Anna"), chosen = true)
        val hidden = SosUiState(isLoaded = true, choices = listOf(anna), button = false)
        fun alert(ended: Boolean) = SosUiState.Alert(ended, UiText.Raw(""), false, false, SosPlace.NONE, emptyList())
        assertFalse(hidden.isReady)
        assertTrue(hidden.copy(secondsLeft = 3).isReady)
        assertTrue(hidden.copy(alert = alert(ended = false)).isReady)
        assertFalse(hidden.copy(alert = alert(ended = true)).isReady)
        assertTrue(hidden.copy(button = true).isReady)
    }

    /** Записывает отсчёты. */
    private class Fake : SosService {
        override val state = MutableStateFlow(SosState(isLoaded = true))
        val armed = mutableListOf<Int>()

        override fun choose(contactId: String, chosen: Boolean) = Unit

        override fun setWithPlace(enabled: Boolean) = Unit

        override fun setLive(enabled: Boolean) = Unit

        override fun setButton(shown: Boolean) = Unit

        override fun arm(texts: SosTexts, seconds: Int) {
            armed += seconds
        }

        override fun disarm() = Unit

        override fun standDown(text: String) = Unit

        override fun retry() = Unit

        override fun finish() = Unit
    }
}
