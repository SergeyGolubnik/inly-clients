/*
 * RecoveryRestoreViewModelTest.kt
 * Inly Android · Тесты · Резервная фраза
 *
 * Что делает: проверяет восстановление по фразе: неполная фраза и несходящаяся сумма не уходят на сервер, отказ
 * `recovery_invalid` показывается своим текстом, успех ведёт к «запишите новую», а итог возврата переписки из копии
 * доходит до состояния экрана.
 * Зачем: на сервер должна уходить только верная фраза, а одноразовую использованную надо объяснить человеку
 * (C-0050, ADR-069); после восстановления переписка возвращается из копии (C-0065, ADR-070).
 * Связи: RecoveryRestoreViewModel, FakeRecovery, FakeChatBackup, RecoveryPhrase (:services).
 */

package chat.inly.messenger.features.recovery

import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.features.backup.FakeChatBackup
import chat.inly.messenger.services.backend.BackendError
import chat.inly.messenger.services.backend.BackendErrorCode
import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.backup.BackupState
import chat.inly.messenger.services.backup.RestoreOutcome
import chat.inly.messenger.services.recovery.RecoveryPhrase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Тесты ViewModel восстановления по фразе. */
@OptIn(ExperimentalCoroutinesApi::class)
class RecoveryRestoreViewModelTest {
    /** Главный диспетчер — диспетчер теста: ViewModel строит состояние в своей области. */
    @Before
    fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
    }

    /** Возвращает главный диспетчер. */
    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    /** Несходящаяся контрольная сумма: сообщение и никакого запроса к серверу. */
    @Test
    fun badChecksumDoesNotRecover() = runTest {
        // Дано: 12 слов из словаря, но сумма не сходится.
        val recovery = FakeRecovery()
        val viewModel = RecoveryRestoreViewModel(recovery)

        // Когда: слова введены и нажато «Восстановить».
        fill(viewModel, List(RecoveryPhrase.WORD_COUNT) { "abandon" })
        viewModel.onRestore()
        advanceUntilIdle()

        // Тогда: сервер не звали, показано «проверьте слова и их порядок».
        assertEquals(0, recovery.recoverCalls)
        assertEquals(UiText.Res(R.string.recovery_restore_badChecksum), viewModel.uiState.value.message)
    }

    /** Фраза из письма: заглавная буква, запятая и перевод строки не мешают (ERR-0394). */
    @Test
    fun pastedPhraseWithSeparatorsRecovers() = runTest {
        // Дано: верная фраза с лишними разделителями.
        val recovery = FakeRecovery()
        val viewModel = RecoveryRestoreViewModel(recovery)
        val words = RecoveryPhrase.generate()

        // Когда: она вставлена и нажато «Восстановить».
        viewModel.onPhraseChange("  " + words.first().uppercase() + ", " + words.drop(1).joinToString(" \n") + " ")
        viewModel.onRestore()
        advanceUntilIdle()

        // Тогда: запрос ушёл, фраза стёрта из состояния.
        assertEquals(1, recovery.recoverCalls)
        assertEquals("", viewModel.uiState.value.phrase)
    }

    /** Аккаунт нашёлся сам: возвращается без фразы, итог о записанных словах не говорит. */
    @Test
    fun foundAccountReturnsWithoutPhrase() = runTest {
        // Дано: на телефоне лежит ключ прежнего аккаунта.
        val recovery = FakeRecovery()
        val auto = FakeAutoRestore()
        val viewModel = RecoveryRestoreViewModel(recovery, auto = auto)
        advanceUntilIdle()
        assertEquals(auto.keys, viewModel.uiState.value.found)

        // Когда: нажато «Вернуть».
        viewModel.onReturn(auto.keys.first())
        advanceUntilIdle()

        // Тогда: аккаунт возвращён, фразой не пользовались.
        assertEquals(true, viewModel.uiState.value.restored)
        assertEquals(true, viewModel.uiState.value.automatic)
        assertEquals(0, recovery.recoverCalls)
    }

    /** Не хватает слова: сообщение, на сервер ничего не ушло. */
    @Test
    fun missingWordIsReported() = runTest {
        // Дано: верная фраза, но без последнего слова.
        val recovery = FakeRecovery()
        val viewModel = RecoveryRestoreViewModel(recovery)

        // Когда: нажато «Восстановить».
        fill(viewModel, RecoveryPhrase.generate().dropLast(1) + "")
        viewModel.onRestore()
        advanceUntilIdle()

        // Тогда: просьба ввести все 12 слов, сервер не звали.
        assertEquals(0, recovery.recoverCalls)
        assertEquals(UiText.Res(R.string.recovery_restore_fillAll), viewModel.uiState.value.message)
    }

    /** `recovery_invalid`: фраза не подходит или уже использована. */
    @Test
    fun invalidPhraseShowsItsReason() = runTest {
        // Дано: верная по словам фраза, которую сервер уже погасил.
        val recovery = FakeRecovery(
            recoverResult = BackendResult.Failure(
                BackendError.Http(status = BAD_REQUEST, code = BackendErrorCode.RECOVERY_INVALID, message = ""),
            ),
        )
        val viewModel = RecoveryRestoreViewModel(recovery)

        // Когда: восстановление отправлено.
        fill(viewModel, RecoveryPhrase.generate())
        viewModel.onRestore()
        advanceUntilIdle()

        // Тогда: свой текст отказа, экран остаётся формой.
        assertEquals(1, recovery.recoverCalls)
        assertEquals(UiText.Res(R.string.recovery_error_invalid), viewModel.uiState.value.message)
        assertFalse(viewModel.uiState.value.restored)
    }

    /** Успех: итог «аккаунт восстановлен» и предложение записать новую фразу. */
    @Test
    fun successOffersNewPhrase() = runTest {
        // Дано: верная фраза и сервер, который её принимает.
        val recovery = FakeRecovery()
        val viewModel = RecoveryRestoreViewModel(recovery)

        // Когда: восстановление прошло.
        fill(viewModel, RecoveryPhrase.generate())
        viewModel.onRestore()
        advanceUntilIdle()

        // Тогда: шаг «аккаунт восстановлен», «Записать новую» открывает поток создания.
        assertTrue(viewModel.uiState.value.restored)
        viewModel.onWriteNew()
        assertNotNull(viewModel.create.state.value)
        assertFalse(viewModel.uiState.value.busy)
    }

    /** Итог возврата переписки из копии доходит до состояния экрана. */
    @Test
    fun restoredChatsReachUiState() = runTest {
        // Дано: ядро копии уже вернуло переписку — 5 сообщений.
        val backup = FakeChatBackup(BackupState(restored = RestoreOutcome.Imported(messages = 5, files = 0)))
        val viewModel = RecoveryRestoreViewModel(FakeRecovery(), backup)

        // Когда: экран собрал состояние.
        advanceUntilIdle()

        // Тогда: экран знает, что переписка вернулась.
        assertEquals(RestoreOutcome.Imported(messages = 5, files = 0), viewModel.uiState.value.backup?.restored)
    }

    /** Вводит [words] через пробел. */
    private fun fill(viewModel: RecoveryRestoreViewModel, words: List<String>) {
        viewModel.onPhraseChange(words.joinToString(" "))
    }

    /** Постоянные. */
    private companion object {
        /** HTTP-статус отказа «неверный запрос». */
        const val BAD_REQUEST = 400
    }
}
