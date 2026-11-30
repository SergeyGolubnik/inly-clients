/*
 * InviteListViewModelTest.kt
 * Inly Android · Тесты · Общение
 *
 * Что делает: проверяет лист «Мои приглашения»: загрузку при открытии, пустое состояние, отказ загрузки с «Повторить»,
 * отзыв кода (строка исчезает и экран «Мой QR» узнаёт об отзыве) и отказ отзыва (строка остаётся).
 * Зачем: лишний живой код нужно убрать, не дожидаясь срока; ошибка здесь — пустой список без причины или код,
 * который «отозван» только на экране.
 * Связи: InviteListViewModel; фейк — FakeCommunicationService.
 */

package chat.inly.messenger.features.communication

import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.features.communication.invite.InviteListViewModel
import chat.inly.messenger.models.communication.ActiveInvite
import chat.inly.messenger.services.communication.CommunicationFailure
import chat.inly.messenger.services.testing.FakeCommunicationService
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Тесты ViewModel листа «Мои приглашения». */
@OptIn(ExperimentalCoroutinesApi::class)
class InviteListViewModelTest {
    /** Контакты и приглашения. */
    private val communication = FakeCommunicationService()

    /** Коды, о чьём отзыве узнал экран «Мой QR». */
    private val revoked = mutableListOf<String>()

    /** Список загружается при каждом открытии: строки и порядок сервера. */
    @Test
    fun loadsInvitesOnAppear() = runTest {
        // Дано: у устройства два живых кода, новые сверху.
        communication.activeInvites = invites()
        // Модель списка под проверкой.
        val viewModel = open()

        // Когда: лист открыт.
        viewModel.onAppear()
        runCurrent()

        // Тогда: обе строки на месте, загрузка закончена, вызов один.
        val state = viewModel.uiState.value
        assertEquals(listOf("CODE0001", "CODE0002"), state.items.map { it.code })
        assertTrue(state.isLoaded)
        assertFalse(state.isLoading)
        assertNull(state.error)
        assertEquals(listOf("invites"), communication.calls)
    }

    /** Действующих кодов нет: после загрузки лист говорит «нет», а не «загружаем». */
    @Test
    fun emptyListShowsEmptyState() = runTest {
        // Дано: живых кодов нет.
        communication.activeInvites = emptyList()
        // Модель списка под проверкой.
        val viewModel = open()

        // Когда: лист открыт.
        viewModel.onAppear()
        runCurrent()

        // Тогда: загружено и пусто, ошибки нет.
        val state = viewModel.uiState.value
        assertTrue(state.isLoaded)
        assertTrue(state.items.isEmpty())
        assertNull(state.error)
    }

    /** Отказ загрузки: текст ошибки; «Повторить» загружает снова, и строки появляются. */
    @Test
    fun loadFailureShowsReasonAndRetryLoads() = runTest {
        // Дано: сети нет.
        communication.failure = CommunicationFailure.NETWORK
        // Модель списка под проверкой.
        val viewModel = open()

        // Когда: лист открыт.
        viewModel.onAppear()
        runCurrent()

        // Тогда: подсказка про интернет, списка нет.
        assertEquals(UiText.Res(R.string.common_error_noInternet), viewModel.uiState.value.error)
        assertTrue(viewModel.uiState.value.items.isEmpty())

        // Когда: «Повторить», и связь вернулась.
        communication.failure = null
        communication.activeInvites = invites()
        viewModel.onRetry()
        runCurrent()

        // Тогда: строки на месте, ошибки нет.
        assertEquals(2, viewModel.uiState.value.items.size)
        assertNull(viewModel.uiState.value.error)
        assertEquals(listOf("invites", "invites"), communication.calls)
    }

    /** Отзыв: сперва вопрос, после «Отозвать» код уходит с сервера, строка исчезает, экран «Мой QR» узнаёт. */
    @Test
    fun revokeConfirmationRemovesRow() = runTest {
        // Дано: две строки загружены.
        communication.activeInvites = invites()
        // Модель списка под проверкой.
        val viewModel = open()
        viewModel.onAppear()
        runCurrent()

        // Когда: «Отозвать» у первого кода.
        viewModel.onRevokeClick("CODE0001")

        // Тогда: вопрос задан, отзыва ещё не было.
        assertEquals("CODE0001", viewModel.uiState.value.confirmRevoke)
        assertTrue(communication.calls.none { it.startsWith("revokeInvite") })

        // Когда: отзыв подтверждён.
        viewModel.onRevokeConfirm()
        runCurrent()

        // Тогда: отозван серверу, строка исчезла, вопрос закрыт, экран «Мой QR» получил код.
        assertTrue("revokeInvite CODE0001" in communication.calls)
        assertEquals(listOf("CODE0002"), viewModel.uiState.value.items.map { it.code })
        assertNull(viewModel.uiState.value.confirmRevoke)
        assertFalse(viewModel.uiState.value.isRevoking)
        assertEquals(listOf("CODE0001"), revoked)
    }

    /** Отказ отзыва: текст ошибки, строка остаётся (код на сервере жив), экран «Мой QR» не трогают. */
    @Test
    fun revokeFailureShowsReasonAndKeepsRow() = runTest {
        // Дано: строка загружена.
        communication.activeInvites = invites()
        // Модель списка под проверкой.
        val viewModel = open()
        viewModel.onAppear()
        runCurrent()

        // Когда: сеть пропала и отзыв подтверждён.
        communication.failure = CommunicationFailure.NETWORK
        viewModel.onRevokeClick("CODE0001")
        viewModel.onRevokeConfirm()
        runCurrent()

        // Тогда: подсказка про интернет, обе строки на месте, вопрос закрыт.
        assertEquals(UiText.Res(R.string.common_error_noInternet), viewModel.uiState.value.error)
        assertEquals(2, viewModel.uiState.value.items.size)
        assertNull(viewModel.uiState.value.confirmRevoke)
        assertFalse(viewModel.uiState.value.isRevoking)
        assertTrue(revoked.isEmpty())
    }

    /** Отказ от вопроса: кода не трогали, строка остаётся, ошибки нет. */
    @Test
    fun revokeDismissKeepsRow() = runTest {
        // Дано: две строки загружены.
        communication.activeInvites = invites()
        // Модель списка под проверкой.
        val viewModel = open()
        viewModel.onAppear()
        runCurrent()

        // Когда: «Отозвать» и «Отмена».
        viewModel.onRevokeClick("CODE0001")
        viewModel.onRevokeDismiss()

        // Тогда: вопроса нет, строки на месте, сервер не трогали.
        assertNull(viewModel.uiState.value.confirmRevoke)
        assertEquals(2, viewModel.uiState.value.items.size)
        assertTrue(communication.calls.none { it.startsWith("revokeInvite") })
    }

    /** Модель списка на открытом листе. */
    private fun TestScope.open(): InviteListViewModel =
        // Модель под проверкой: область корутин — тест, отзыв сообщается списку [revoked]. Загрузку начинает onAppear.
        InviteListViewModel(communication = communication, scope = this, onRevoked = revoked::add)

    /** Два живых кода образца: новый без имени и старый с именем «Work». */
    private fun invites(): List<ActiveInvite> = listOf(
        ActiveInvite(
            code = "CODE0001",
            displayCode = "CODE-0001",
            url = "https://inly.chat/c/CODE0001",
            createdAt = NOW,
            expiresAt = NOW + DAY,
        ),
        ActiveInvite(
            code = "CODE0002",
            displayCode = "CODE-0002",
            url = "https://inly.chat/c/CODE0002",
            createdAt = NOW - DAY,
            expiresAt = NOW + 2 * DAY,
            label = "Work",
        ),
    )

    /** Значения тестов. */
    private companion object {
        /** Время выдачи кода образца, секунды Unix. */
        const val NOW = 1_790_172_800L

        /** Сутки, секунды. */
        const val DAY = 86_400L
    }
}
