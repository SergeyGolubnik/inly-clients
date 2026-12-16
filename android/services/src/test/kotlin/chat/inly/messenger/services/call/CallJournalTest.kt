/*
 * CallJournalTest.kt
 * Inly Android · Services · Тесты · Звонки
 *
 * Что делает: проверяет журнал звонков: запись по концу звонка с контактом (исходящий, входящий, пропущенный), пропуск
 * ссылок и проверки связи, второй раз тот же звонок не пишется, хранение переживает перезапуск, очистка по контакту.
 * Зачем: лента чата показывает звонки из журнала; пропущенный входящий не доходит до экрана конца (Idle) — запись
 * должна писаться по переходу «идёт → не идёт».
 * Связи: проверяет CallJournalWatcher, StoredCallJournal.
 */

package chat.inly.messenger.services.call

import chat.inly.messenger.models.call.CallEndReason
import chat.inly.messenger.models.call.CallJournalEntry
import chat.inly.messenger.models.call.CallPhase
import chat.inly.messenger.models.call.CallRole
import chat.inly.messenger.services.testing.testSettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Тесты журнала звонков. */
@OptIn(ExperimentalCoroutinesApi::class)
class CallJournalTest {
    /** Временная папка для файла настроек. */
    @get:Rule
    val folder = TemporaryFolder()

    /** Диспетчер теста. */
    private val dispatcher = StandardTestDispatcher()

    /** Область приложения на диспетчере теста. */
    private val appScope = CoroutineScope(dispatcher + SupervisorJob())

    /** Останавливает DataStore теста. */
    @After
    fun tearDown() {
        appScope.cancel()
    }

    /** Исходящий звонок контакту с разговором: запись с длительностью. */
    @Test
    fun answeredOutgoingCallBecomesEntry() {
        // Дано: закончившийся исходящий звонок контакту, 65 с разговора.
        val state = ended(CallRole.CALLER).copy(answeredAtMillis = 1_000L, endedAtMillis = 66_000L)

        // Когда: строится запись.
        val entry = CallJournalWatcher.entryOf(state, endedAt = 1_800L)

        // Тогда: исходящий, 65 секунд.
        assertEquals("call-1", entry?.id)
        assertTrue(entry?.outgoing == true)
        assertEquals(65, entry?.durationSeconds)
        assertEquals(1_800L, entry?.endedAt)
    }

    /** Звонок по ссылке и проверка связи в журнал не попадают; без callId id локальный. */
    @Test
    fun linkAndTestCallsAreSkipped() {
        assertNull(CallJournalWatcher.entryOf(ended(CallRole.CALLER).copy(peerContactId = null), 1L))
        assertNull(CallJournalWatcher.entryOf(ended(CallRole.CALLER).copy(isTest = true), 1L))
        // Звонок без id сервера.
        val local = ended(CallRole.CALLEE).copy(callId = null, serial = 7)
        assertEquals("local-7-9", CallJournalWatcher.entryOf(local, 9L)?.id)
    }

    /** Пропущенный входящий уходит в Idle минуя «конец», но запись всё равно пишется — без длительности. */
    @Test
    fun missedIncomingCallIsRecordedOnTransitionToIdle() = runTest(dispatcher) {
        // Дано: журнал и наблюдатель за состоянием, звонок входящий звонит.
        val journal = StoredCallJournal(testSettingsStore(appScope, folder.root), appScope, dispatcher)
        val state = MutableStateFlow(ended(CallRole.CALLEE).copy(phase = CallPhase.Incoming))
        CallJournalWatcher(journal, { 5_000L }).watch(state, appScope)
        advanceUntilIdle()

        // Когда: звонок закончился без ответа (Idle) и состояние ещё раз выдано тем же звонком.
        state.value = state.value.copy(phase = CallPhase.Idle, endedAtMillis = 9_000L)
        advanceUntilIdle()

        // Тогда: одна запись, входящая и без длительности.
        val entry = journal.entries.value.single()
        assertFalse(entry.outgoing)
        assertNull(entry.durationSeconds)
        assertFalse(entry.answered)
    }

    /** Записи переживают перезапуск, повтор id не дублирует, очистка по контакту стирает его звонки. */
    @Test
    fun entriesSurviveReopeningAndForgetByContact() = runTest(dispatcher) {
        // Дано: две записи разных контактов и повтор первой.
        val store = testSettingsStore(appScope, folder.root)
        val first = StoredCallJournal(store, appScope, dispatcher)
        advanceUntilIdle()
        // Два звонка разных контактов.
        val a = CallJournalWatcher.entryOf(ended(CallRole.CALLER), 100L)!!
        // Входящий второго контакта.
        val b = CallJournalWatcher.entryOf(
            ended(CallRole.CALLEE).copy(callId = "call-2", peerContactId = "other"),
            200L,
        )!!
        first.record(a)
        first.record(b)
        first.record(a)
        advanceUntilIdle()

        // Когда: журнал открыт заново.
        val second = StoredCallJournal(store, appScope, dispatcher)
        advanceUntilIdle()

        // Тогда: две записи по времени.
        assertEquals(listOf("call-1", "call-2"), second.entries.value.map { it.id })

        // Когда: чат первого контакта удалён.
        second.forget("c1")
        advanceUntilIdle()

        // Тогда: остался только второй.
        assertEquals(listOf("call-2"), second.entries.value.map { it.id })
    }

    /** Повторный пропущенный и перезапуск не должны отменять поздний вход в комнату. */
    @Test
    fun lateGroupJoinReplacesMissedEvenAcrossRestart() = runTest(dispatcher) {
        // Хранилище телефона.
        val store = testSettingsStore(appScope, folder.root)
        // Системный звон истёк, комната ещё жива.
        val missed = CallJournalEntry("room", "g:group", false, 100L, null)
        // Участник позже вошёл и поговорил.
        val attended = missed.copy(endedAt = 160L, durationSeconds = 12)
        StoredCallJournal(store, appScope, dispatcher).record(missed)
        advanceUntilIdle()
        // Восстановление с диска и запись могут пересечься при запуске.
        val journal = StoredCallJournal(store, appScope, dispatcher)
        journal.record(attended)
        advanceUntilIdle()
        journal.record(missed)
        advanceUntilIdle()
        assertEquals(listOf(attended), journal.entries.value)
        // Ещё один запуск должен восстановить длительность.
        val reopened = StoredCallJournal(store, appScope, dispatcher)
        advanceUntilIdle()
        assertEquals(listOf(attended), reopened.entries.value)
    }

    /** Закончившийся звонок контакту `c1` роли [role]. */
    private fun ended(role: CallRole): CallState = CallState(
        phase = CallPhase.Ended(CallEndReason.HANGUP_CALLER),
        role = role,
        serial = 1,
        callId = "call-1",
        peerContactId = "c1",
    )
}
