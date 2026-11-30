/*
 * BackendCommunicationServiceTest.kt
 * Inly Android · Services · Тесты · Общение
 *
 * Что делает: проверяет сервис «Общения»: список контактов после погашения, удаления и блока, причины отказов
 * (`invite.error.*`), имя и язык в приглашении, входящая ссылка из интента.
 * Зачем: ошибка здесь — контакт, которого нет в списке, или чужой текст отказа (ERR-0204, ERR-0235 iOS).
 * Связи: проверяет BackendCommunicationService с FakeCommunicationBackend и настоящим CommunicationPreferences.
 */

package chat.inly.messenger.services.communication

import chat.inly.messenger.models.communication.Contact
import chat.inly.messenger.services.backend.BackendError
import chat.inly.messenger.services.backend.BackendErrorCode
import chat.inly.messenger.services.testing.testSettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Тесты сервиса контактов и приглашений. */
@OptIn(ExperimentalCoroutinesApi::class)
class BackendCommunicationServiceTest {
    /** Временная папка для файла настроек. */
    @get:Rule
    val folder = TemporaryFolder()

    /** Диспетчер теста. */
    private val dispatcher = StandardTestDispatcher()

    /** Область приложения на диспетчере теста. */
    private val appScope = CoroutineScope(dispatcher + SupervisorJob())

    /** Сервер в памяти. */
    private val backend = FakeCommunicationBackend()

    /** Останавливает DataStore теста. */
    @After
    fun tearDown() {
        appScope.cancel()
    }

    /** Погашение добавляет контакт в список, а имя пригласившего возвращается один раз. */
    @Test
    fun redeemRefreshesContacts() = runTest(dispatcher) {
        // Дано: сервис с пустым списком.
        val service = service()

        // Когда: погашен чужой код.
        val result = service.redeem("7K2M9QXA")

        // Тогда: «Аня» из ответа, контакт в списке, список загружен.
        val done = result as CommunicationResult.Done
        assertEquals("Аня", done.value.fromLabel)
        assertEquals(listOf("new-contact"), service.state.value.contacts.map { it.id })
        assertTrue(service.state.value.isLoaded)
    }

    /** Коды отказов сервера сводятся к причинам с готовыми текстами. */
    @Test
    fun failuresMapToReasons() = runTest(dispatcher) {
        // Дано: сервис.
        val service = service()

        // Когда/тогда: каждый код — своя причина.
        assertEquals(CommunicationFailure.OWN_INVITE, redeemFailure(service, 400, BackendErrorCode.OWN_INVITE))
        assertEquals(CommunicationFailure.EXPIRED, redeemFailure(service, 410, BackendErrorCode.INVITE_EXPIRED))
        assertEquals(CommunicationFailure.EXPIRED, redeemFailure(service, 410, BackendErrorCode.INVITE_USED))
        assertEquals(CommunicationFailure.UNREACHABLE, redeemFailure(service, 409, BackendErrorCode.CALLEE_UNREACHABLE))
        assertEquals(CommunicationFailure.NOT_FOUND, redeemFailure(service, 404, null))
        assertEquals(CommunicationFailure.RATE_LIMITED, redeemFailure(service, 429, BackendErrorCode.RATE_LIMITED))
        assertEquals(CommunicationFailure.OTHER, redeemFailure(service, 500, null))
        backend.failure = BackendError.Network
        assertEquals(CommunicationResult.Failed(CommunicationFailure.NETWORK), service.redeem("7K2M9QXA"))
    }

    /** Удаление контакта убирает и метку «Как записать?». */
    @Test
    fun deleteContactClearsLabel() = runTest(dispatcher) {
        // Дано: контакт с меткой.
        backend.contacts = listOf(Contact(id = "c1"), Contact(id = "c2"))
        // Локальные данные под тестом.
        val preferences = preferences()
        advanceUntilIdle()
        // Сервис под тестом.
        val service = service(preferences)
        service.refresh()
        preferences.setLabel("c1", "Аня")
        advanceUntilIdle()
        assertEquals("Аня", preferences.prefs.value.label("c1"))

        // Когда: контакт удалён.
        service.deleteContact("c1")

        // Тогда: он и метка исчезли, второй остался.
        assertEquals(listOf("c2"), service.state.value.contacts.map { it.id })
        assertNull(preferences.prefs.value.label("c1"))
    }

    /** Блок обновляет список: контакт остаётся, но заблокирован. */
    @Test
    fun blockUpdatesList() = runTest(dispatcher) {
        // Дано: один контакт.
        backend.contacts = listOf(Contact(id = "c1"))
        // Сервис под тестом.
        val service = service()

        // Когда: контакт заблокирован.
        service.setBlocked("c1", blocked = true)

        // Тогда: в списке он помечен.
        assertTrue(service.state.value.contacts.single().blocked)
    }

    /** Неудачная загрузка списка хранит причину и не стирает прежний список. */
    @Test
    fun failedRefreshKeepsContactsAndReason() = runTest(dispatcher) {
        // Дано: список загружен.
        backend.contacts = listOf(Contact(id = "c1"))
        // Сервис под тестом.
        val service = service()
        service.refresh()

        // Когда: сети нет.
        backend.failure = BackendError.Network
        service.refresh()

        // Тогда: список на месте, причина — сеть, загрузка закончена.
        assertEquals(listOf("c1"), service.state.value.contacts.map { it.id })
        assertEquals(CommunicationFailure.NETWORK, service.state.value.failure)
        assertTrue(!service.state.value.isLoading)
    }

    /** В приглашение уходят имя из настроек и свой язык (интерфейса, если не задан). */
    @Test
    fun inviteCarriesNameAndLanguage() = runTest(dispatcher) {
        // Дано: имя задано.
        val preferences = preferences()
        advanceUntilIdle()
        preferences.setDisplayName("  Аня   Иванова ")
        advanceUntilIdle()
        // Сервис под тестом.
        val service = service(preferences)

        // Когда: создан код контакта.
        service.createInvite()

        // Тогда: язык интерфейса и очищенное имя.
        assertEquals("ru" to "Аня Иванова", backend.lastInvite)
    }

    /** Код входящей ссылки хранится до показа и гасится. */
    @Test
    fun incomingCodeIsHeldUntilHandled() {
        // Дано: ящик без ссылки.
        val links = MemoryIncomingLinks()
        assertNull(links.code.value)

        // Когда: открыта ссылка, затем показан экран.
        links.receive("7K2M9QXA")
        assertEquals("7K2M9QXA", links.code.value)
        links.handled()

        // Тогда: просьба погашена.
        assertNull(links.code.value)
    }

    /** Хранилище локальных данных на временной папке. */
    private fun preferences(): CommunicationPreferences =
        StoredCommunicationPreferences(testSettingsStore(appScope, folder.root), appScope, dispatcher)

    /** Сервис на сервере в памяти; язык интерфейса — русский. */
    private fun service(preferences: CommunicationPreferences = preferences()): BackendCommunicationService =
        BackendCommunicationService(backend, preferences, interfaceLanguage = { "ru" })

    /** Причина отказа погашения при отказе сервера [status] с кодом [code]. */
    private suspend fun redeemFailure(
        service: BackendCommunicationService,
        status: Int,
        code: BackendErrorCode?,
    ): CommunicationFailure {
        backend.failure = BackendError.Http(status, code, message = "")
        return (service.redeem("7K2M9QXA") as CommunicationResult.Failed).failure
    }
}
