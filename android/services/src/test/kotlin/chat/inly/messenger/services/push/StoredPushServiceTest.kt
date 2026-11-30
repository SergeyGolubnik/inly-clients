/*
 * StoredPushServiceTest.kt
 * Inly Android · Services · Тесты · Пуши
 *
 * Что делает: проверяет сервис пушей на настоящем DataStore: профиль на сервер (при изменениях и раз в сутки), лист
 * согласия (после онбординга, второй раз через три дня, не больше двух), «Разрешить» с системным запросом через корень,
 * «Не сейчас» (советы остаются включёнными), выключатель в Настройках, отказ системы, флаги запуска и срок ожидания
 * адреса FCM.
 * Зачем: правила те же, что на iOS (PushService.swift): лишний лист раздражает, пропущенный — лишает советов, а профиль
 * с неверным согласием нарушает обещание пользователю (маркетинг — только с согласием).
 * Связи: проверяет StoredPushService с testSettingsStore, FakePushSystem, FakePushBackend, FakeWallClock.
 */

package chat.inly.messenger.services.push

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import chat.inly.messenger.core.constants.StorageKeys
import chat.inly.messenger.core.contracts.LaunchOption
import chat.inly.messenger.core.contracts.LaunchOptions
import chat.inly.messenger.services.backend.BackendError
import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.testing.FakeDispatcherProvider
import chat.inly.messenger.services.testing.FakeWallClock
import chat.inly.messenger.services.testing.testSettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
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

/** Тесты сервиса пушей. */
@OptIn(ExperimentalCoroutinesApi::class)
class StoredPushServiceTest {
    /** Временная папка для файла настроек; удаляется после теста. */
    @get:Rule
    val folder = TemporaryFolder()

    /** Диспетчер теста: на нём идут тест, шаги сервиса и DataStore. */
    private val dispatcher = StandardTestDispatcher()

    /** Область приложения на диспетчере теста (не `backgroundScope`: тест ждёт её задачи, ERR-0010). */
    private val appScope = CoroutineScope(dispatcher + SupervisorJob())

    /** Хранилище настроек теста: общее у сервисов «до» и «после перезапуска». */
    private val store by lazy { testSettingsStore(appScope, folder.root) }

    /** Система: по умолчанию Android 13+, уведомления ещё не разрешены. */
    private val system = FakePushSystem()

    /** Сервер пушей. */
    private val backend = FakePushBackend()

    /** Календарные часы. */
    private val clock = FakeWallClock()

    /** Останавливает DataStore и сервисы теста. */
    @After
    fun tearDown() {
        appScope.cancel()
    }

    /** Запуск: разрешение прочитано, профиль с согласием по умолчанию ушёл один раз; повтор в тот же день — нет. */
    @Test
    fun startSyncsProfileOncePerDay() = runTest(dispatcher) {
        // Дано: сервис после запуска.
        val service = started()

        // Когда: возврат на экран в тот же день, затем через сутки.
        service.refresh()
        advanceUntilIdle()
        val sameDay = backend.profiles.size // профилей после возврата в тот же день
        clock.advanceDays(1)
        service.refresh()
        advanceUntilIdle()

        // Тогда: профиль Android с адресом FCM и согласием по умолчанию; в тот же день — без повтора.
        val first = backend.profiles.first() // первый профиль
        assertEquals("android", first.platform)
        assertEquals(FakePushSystem.FID, first.token)
        assertTrue(first.marketing)
        assertNull(first.consentVersion)
        assertFalse(first.authorized)
        assertEquals(PushTuning.LANGUAGES_LIMIT, first.languages.size)
        assertEquals(system.languages.first(), first.language)
        assertEquals(1, sameDay)
        assertEquals(2, backend.profiles.size)
        assertEquals(PushState(permission = PushPermission.NOT_DETERMINED), service.state.value)
    }

    /** Новый адрес FCM уходит на сервер сразу, не дожидаясь суток. */
    @Test
    fun newAddressSyncsAtOnce() = runTest(dispatcher) {
        // Дано: профиль уже на сервере.
        val service = started()

        // Когда: FCM выдал новый адрес.
        system.address = "dZ9Kq1Ab2Cd3Ef4Gh5Ij6K"
        service.refresh()
        advanceUntilIdle()

        // Тогда: второй профиль — с новым адресом.
        assertEquals(listOf(FakePushSystem.FID, "dZ9Kq1Ab2Cd3Ef4Gh5Ij6K"), backend.profiles.map { it.token })
    }

    /** Адрес FCM не приходит (нет Google Play services): профиль всё равно уходит, без адреса. */
    @Test
    fun hangingAddressStillSyncsProfile() = runTest(dispatcher) {
        // Дано: адрес не придёт никогда.
        system.addressHangs = true

        // Когда: запуск и ожидание дольше срока.
        started()

        // Тогда: профиль ушёл без адреса.
        assertNull(backend.profiles.single().token)
    }

    /** Сеть пропала: профиль уходит снова при следующем возврате, а после удачи — нет. */
    @Test
    fun failedSyncRetriesNextTime() = runTest(dispatcher) {
        // Дано: сервер недоступен при запуске.
        backend.registerResult = BackendResult.Failure(BackendError.Network)
        val service = started() // сервис после запуска

        // Когда: сеть вернулась, два возврата на экран.
        backend.registerResult = BackendResult.Success(Unit)
        service.refresh()
        advanceUntilIdle()
        service.refresh()
        advanceUntilIdle()

        // Тогда: неудача, удача и больше ничего.
        assertEquals(2, backend.profiles.size)
    }

    /** После онбординга лист показывается один раз; событие показа — с номером. */
    @Test
    fun sheetAfterOnboardingOnce() = runTest(dispatcher) {
        // Дано: сервис после запуска.
        val service = started()

        // Когда: онбординг закрыт дважды (второй раз лист уже показывали).
        service.offerAfterOnboarding()
        advanceUntilIdle()
        val shown = service.state.value.isPresented // открыт ли лист после первого предложения
        service.decline()
        advanceUntilIdle()
        service.offerAfterOnboarding()
        advanceUntilIdle()

        // Тогда: лист был открыт один раз.
        assertTrue(shown)
        assertFalse(service.state.value.isPresented)
    }

    /** «Не сейчас»: советы остаются включёнными, согласие не записано; второй лист — через три дня, третьего нет. */
    @Test
    fun declineThenSecondSheetAfterThreeDays() = runTest(dispatcher) {
        // Дано: лист открыт после онбординга.
        val service = started()
        service.offerAfterOnboarding()
        advanceUntilIdle()

        // Когда: «Не сейчас»; возврат через два дня, через три, снова «Не сейчас» и возврат через неделю.
        service.decline()
        advanceUntilIdle()
        val afterDecline = service.state.value // состояние после отказа
        clock.advanceDays(2)
        service.offerIfDue(isBlocked = false, onboardingSeen = true)
        advanceUntilIdle()
        val tooEarly = service.state.value.isPresented // открыт ли лист через два дня
        clock.advanceDays(1)
        service.offerIfDue(isBlocked = false, onboardingSeen = true)
        advanceUntilIdle()
        val secondShown = service.state.value.isPresented // открыт ли лист через три дня
        service.decline()
        clock.advanceDays(7)
        service.offerIfDue(isBlocked = false, onboardingSeen = true)
        advanceUntilIdle()

        // Тогда: советы включены (по умолчанию), согласие не записано; второй лист — ровно через три дня; третьего нет.
        assertEquals(PushState(permission = PushPermission.NOT_DETERMINED, marketing = true), afterDecline)
        assertTrue(backend.profiles.last().marketing)
        assertNull(backend.profiles.last().consentVersion)
        assertFalse(tooEarly)
        assertTrue(secondShown)
        assertFalse(service.state.value.isPresented)
    }

    /** «Разрешить» без разрешения: просьба корню, событие согласия — после ответа системы, профиль с версией текста. */
    @Test
    fun acceptAsksSystemThenRecordsConsent() = runTest(dispatcher) {
        // Дано: лист открыт, система ещё не спрашивала.
        val service = started()
        service.offerAfterOnboarding()
        advanceUntilIdle()

        // Когда: «Разрешить», корень показал системный запрос, пользователь разрешил.
        service.accept()
        advanceUntilIdle()
        val asked = service.state.value // состояние до ответа системы
        service.permissionRequestHandled()
        system.enabled = true
        service.permissionAnswered(granted = true)
        advanceUntilIdle()

        // Тогда: лист закрыт и просит системный запрос; согласие — с ответом системы; профиль с версией текста.
        assertEquals(
            PushState(permission = PushPermission.NOT_DETERMINED, marketing = true, requestsPermission = true),
            asked,
        )
        assertEquals(PushState(permission = PushPermission.GRANTED, marketing = true), service.state.value)
        assertEquals(PushTuning.CONSENT_VERSION, backend.profiles.last().consentVersion)
        assertTrue(backend.profiles.last().authorized)
    }

    /** «Разрешить», когда уведомления уже разрешены: системного запроса нет, согласие — сразу. */
    @Test
    fun acceptWithPermissionSkipsSystemRequest() = runTest(dispatcher) {
        // Дано: уведомления разрешены (например, экраном разговора).
        system.enabled = true
        val service = started() // сервис после запуска

        // Когда: «Разрешить».
        service.accept()
        advanceUntilIdle()

        // Тогда: просьбы нет.
        assertFalse(service.state.value.requestsPermission)
    }

    /** Отказ системы запоминается: после перезапуска разрешение «запрещено», лист больше не предлагается. */
    @Test
    fun systemRefusalBlocksSheetAfterRestart() = runTest(dispatcher) {
        // Дано: «Включить уведомления» в Настройках, система отказала.
        val service = started()
        service.requestPermission()
        advanceUntilIdle()
        service.permissionAnswered(granted = false)
        advanceUntilIdle()

        // Когда: перезапуск (новый сервис на том же диске) и предложение листа.
        val restarted = started() // сервис после перезапуска
        restarted.offerIfDue(isBlocked = false, onboardingSeen = true)
        advanceUntilIdle()

        // Тогда: «запрещено» и без листа — согласия не спрашивали.
        assertEquals(PushPermission.DENIED, restarted.state.value.permission)
        assertFalse(restarted.state.value.isPresented)
    }

    /** «Разрешить», система отказала: профиль — с согласием на советы и без разрешения. */
    @Test
    fun acceptWithSystemRefusal() = runTest(dispatcher) {
        // Дано: «Разрешить», корень показал системный запрос.
        val service = started()
        service.accept()
        advanceUntilIdle()

        // Когда: система отказала.
        service.permissionAnswered(granted = false)
        advanceUntilIdle()

        // Тогда: согласие на советы есть, разрешения нет.
        assertTrue(backend.profiles.last().marketing)
        assertFalse(backend.profiles.last().authorized)
        assertEquals(PushPermission.DENIED, service.state.value.permission)
    }

    /** Выключатель в Настройках: меняется сразу, ответ окончательный; включение без разрешения — системный запрос. */
    @Test
    fun settingsToggleIsFinalAnswer() = runTest(dispatcher) {
        // Дано: сервис после запуска.
        val service = started()

        // Когда: выключили, затем включили.
        service.setTips(false)
        val immediately = service.state.value.marketing // выключатель до записи на диск
        advanceUntilIdle()
        service.offerIfDue(isBlocked = false, onboardingSeen = true)
        advanceUntilIdle()
        val sheetAfterToggle = service.state.value.isPresented // лист после выключателя
        service.setTips(true)
        advanceUntilIdle()

        // Тогда: состояние сменилось сразу, лист больше не предлагается, включение просит системный запрос.
        assertFalse(immediately)
        assertFalse(sheetAfterToggle)
        assertTrue(service.state.value.marketing)
        assertTrue(service.state.value.requestsPermission)
    }

    /** «Включить уведомления»: просьба — только пока система не спрашивала; до Android 13 отключённые — «запрещено». */
    @Test
    fun enableNotificationsAsksOnlyWhenPossible() = runTest(dispatcher) {
        // Дано: Android 12, уведомления выключены в настройках телефона.
        system.canRequest = false
        val service = started() // сервис после запуска

        // Когда: «Включить уведомления» и предложение листа.
        service.requestPermission()
        service.offerIfDue(isBlocked = false, onboardingSeen = true)
        advanceUntilIdle()

        // Тогда: просьбы нет, разрешение «запрещено», листа нет.
        assertEquals(PushState(permission = PushPermission.DENIED), service.state.value)
    }

    /** Лист ждёт, пока экран занят; первым показом у обновлённых — после онбординга, бывшего раньше. */
    @Test
    fun offerWaitsWhileBlocked() = runTest(dispatcher) {
        // Дано: сервис после запуска, онбординг пройден в прошлой версии.
        val service = started()

        // Когда: экран занят, затем свободен.
        service.offerIfDue(isBlocked = true, onboardingSeen = true)
        advanceUntilIdle()
        val whileBlocked = service.state.value.isPresented // лист, пока экран занят
        service.offerIfDue(isBlocked = false, onboardingSeen = true)
        advanceUntilIdle()

        // Тогда: лист — только когда экран свободен.
        assertFalse(whileBlocked)
        assertTrue(service.state.value.isPresented)
    }

    /** Ответ переживает перезапуск: советы, выключенные в Настройках, выключены и у нового сервиса. */
    @Test
    fun answersSurviveRestart() = runTest(dispatcher) {
        // Дано: выключатель «Советы и новости» выключен.
        started().setTips(false)
        advanceUntilIdle()

        // Когда: перезапуск.
        val restarted = started() // сервис после перезапуска

        // Тогда: советы выключены.
        assertFalse(restarted.state.value.marketing)
    }

    /** «Не сейчас» прежней версии записал отказ, выключатель не трогали: после обновления советы снова включены. */
    @Test
    fun legacyLaterNoLongerDisablesTips() = runTest(dispatcher) {
        // Дано: на диске отказ без ответа выключателем — так писал «Не сейчас» до 04.10.
        store.edit { prefs -> prefs[booleanPreferencesKey(StorageKeys.Settings.PUSH_MARKETING)] = false }

        // Когда: запуск новой версии.
        val service = started() // сервис после обновления

        // Тогда: советы включены и на экране, и в профиле на сервере.
        assertTrue(service.state.value.marketing)
        assertTrue(backend.profiles.last().marketing)
    }

    /**
     * «Не сейчас», затем уведомления разрешены не листом, а запросом при старте разговора или перевода: советы
     * включены, профиль — с разрешением и советами (владелец, 04.10).
     */
    @Test
    fun laterThenPermissionKeepsTipsOn() = runTest(dispatcher) {
        // Дано: лист после онбординга, «Не сейчас».
        val service = started()
        service.offerAfterOnboarding()
        advanceUntilIdle()
        service.decline()
        advanceUntilIdle()

        // Когда: уведомления разрешены в системе, экран снова виден.
        system.enabled = true
        service.refresh()
        advanceUntilIdle()

        // Тогда: советы включены, профиль на сервере — с разрешением и советами.
        assertEquals(PushState(permission = PushPermission.GRANTED, marketing = true), service.state.value)
        assertTrue(backend.profiles.last().authorized)
        assertTrue(backend.profiles.last().marketing)
    }

    /** Снимки магазина (`demo`) листа не показывают; `firstLaunch` сбрасывает ответы, как у новой установки. */
    @Test
    fun launchOptionsSuppressOrReset() = runTest(dispatcher) {
        // Дано: в демо-режиме лист не показывается.
        val demo = started(LaunchOptions { it == LaunchOption.DEMO })
        demo.offerAfterOnboarding()
        advanceUntilIdle()
        val demoSheet = demo.state.value.isPresented // лист в демо-режиме
        demo.decline()
        advanceUntilIdle()

        // Когда: запуск «первый раз» и предложение после онбординга.
        val fresh = started(LaunchOptions { it == LaunchOption.FIRST_LAUNCH })
        fresh.offerAfterOnboarding()
        advanceUntilIdle()

        // Тогда: демо без листа; после сброса — советы снова включены, лист показан.
        assertFalse(demoSheet)
        assertTrue(fresh.state.value.marketing)
        assertTrue(fresh.state.value.isPresented)
    }

    /** Сервис над общими хранилищем, системой и сервером теста, запущенный и дочитавший всё. */
    private fun TestScope.started(
        launchOptions: LaunchOptions = LaunchOptions.NONE,
    ): StoredPushService = StoredPushService(
        store = store,
        system = system,
        backend = backend,
        wallClock = clock,
        scope = appScope,
        dispatchers = FakeDispatcherProvider(dispatcher),
        launchOptions = launchOptions,
    ).also { service ->
        service.start()
        advanceUntilIdle()
    }
}
