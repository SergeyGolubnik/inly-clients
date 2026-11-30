/*
 * LiveAudioPipelineTest.kt
 * Inly Android · Services · Тесты · Звук
 *
 * Что делает: проверяет порядок шагов и решения конвейера на фейках: выбор гарнитуры или телефона, отказы системы,
 * переключение маршрута, звонок, отключение гарнитуры и потерю фокуса.
 * Зачем: на телефоне проверяется звук, а не логика; ошибка в порядке шагов стоит дорого — разговор молчит или идёт
 * не туда.
 * Связи: проверяет LiveAudioPipeline вместе с LiveAudioRouter; фейки — FakeAudioFocusController, FakeAudioRouting,
 * FakeCommunicationDeviceController.
 */

package chat.inly.messenger.services.audio

import chat.inly.messenger.services.audio.route.AudioEndpoint
import chat.inly.messenger.services.audio.route.CommunicationDeviceController
import chat.inly.messenger.services.testing.FakeAudioEndpoints
import chat.inly.messenger.services.testing.FakeAudioRouting
import chat.inly.messenger.services.testing.FakeDispatcherProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Тесты конвейера на фейках; управление виртуальным временем — экспериментальный API. */
@OptIn(ExperimentalCoroutinesApi::class)
class LiveAudioPipelineTest {
    /** Устройства телефона: по умолчанию подключены AirPods. */
    private val routing = FakeAudioRouting()

    /** Устройство связи: тест может запретить отдельные выходы. */
    private val controller = SelectiveController()

    /** Фокус звука. */
    private val focus = FakeAudioFocusController()

    /** Уведомления «набор устройств изменился», которые присылает тест. */
    private val deviceChanges = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** События конвейера, собранные за тест. */
    private val events = mutableListOf<AudioPipelineEvent>()

    /** Область конвейера на диспетчере теста; отменяется после теста (ERR-0010). */
    private var pipelineScope: CoroutineScope? = null

    /** Отменяет слежение конвейера, оставшееся после теста. */
    @After
    fun tearDown() {
        pipelineScope?.cancel()
    }

    /** Звонок идёт за гарнитурой: фокус → маршрут гарнитуры; состояние называет её вход и выход. */
    @Test
    fun startPrefersHeadset() = runTest {
        // Когда: звук запущен с предпочтением гарнитуры.
        val pipeline = pipeline()
        assertNull(pipeline.start(AudioInputPreference.HEADSET_FIRST))

        // Тогда: включён выход AirPods, запись — с их микрофона.
        assertEquals(listOf(FakeAudioEndpoints.airPodsOutput), controller.selected)
        assertEquals(1, focus.requestCount)
        // Состояние идущего разговора.
        val state = pipeline.state.value
        assertTrue(state.isRunning)
        assertEquals(FakeAudioEndpoints.airPodsOutput, state.output)
        assertEquals(FakeAudioEndpoints.airPods, state.headset)
    }

    /** Переводчик «один телефон» остаётся на динамике, даже когда гарнитура подключена. */
    @Test
    fun phonePreferenceIgnoresHeadset() = runTest {
        // Когда: звук запущен с предпочтением телефона.
        val pipeline = pipeline()
        assertNull(pipeline.start(AudioInputPreference.PHONE))

        // Тогда: включён динамик, запись — со встроенного микрофона; гарнитура видна, но не используется.
        val state = pipeline.state.value
        assertEquals(listOf(FakeAudioEndpoints.speaker), controller.selected)
        assertEquals(FakeAudioEndpoints.bottomMicrophone, state.input)
        assertEquals(FakeAudioEndpoints.airPods, state.headset)
    }

    /** Гарнитура не включилась — разговор идёт на телефоне, а не срывается. */
    @Test
    fun refusedHeadsetFallsBackToPhone() = runTest {
        // Дано: система отказывает в выходе гарнитуры.
        controller.refused += FakeAudioEndpoints.airPodsOutput

        // Когда: звук запущен с предпочтением гарнитуры.
        val pipeline = pipeline()
        assertNull(pipeline.start(AudioInputPreference.HEADSET_FIRST))

        // Тогда: после отказа выбран динамик телефона.
        assertEquals(listOf(FakeAudioEndpoints.airPodsOutput, FakeAudioEndpoints.speaker), controller.selected)
        assertEquals(FakeAudioEndpoints.speaker, pipeline.state.value.output)
    }

    /** Идёт звонок — фокус не дан: маршрут не трогается. */
    @Test
    fun deniedFocusStopsStartBeforeRouting() = runTest {
        // Дано: система не даёт фокус.
        focus.grants = false

        // Когда и тогда: отказ; маршрут не запрашивался, фокус не возвращался.
        val pipeline = pipeline()
        assertEquals(AudioPipelineError.FOCUS_DENIED, pipeline.start())
        assertTrue(controller.selected.isEmpty())
        assertEquals(0, controller.clearCount)
        assertEquals(0, focus.abandonCount)
        assertFalse(pipeline.state.value.isRunning)
    }

    /** Фокус держит система (звонок Telecom): конвейер его не просит, не слушает потерю и не возвращает. */
    @Test
    fun systemOwnedFocusIsNeitherRequestedNorAbandoned() = runTest {
        // Дано: система фокус не отдала бы — но и просить его не нужно.
        focus.grants = false
        // Конвейер без запуска.
        val pipeline = pipeline()

        // Когда: звук запущен без собственного фокуса, потом «система» шлёт потерю, потом звук остановлен.
        assertNull(pipeline.start(ownsFocus = false))
        runCurrent()
        focus.lose()
        runCurrent()
        assertTrue(pipeline.state.value.isRunning)
        pipeline.stop()

        // Тогда: фокус не просили и не возвращали, потеря звук не остановила.
        assertEquals(0, focus.requestCount)
        assertEquals(0, focus.abandonCount)
        assertTrue(events.isEmpty())
    }

    /** Маршрут не включился: всё занятое возвращается системе. */
    @Test
    fun failedRouteReleasesEverything() = runTest {
        // Дано: система отказывает и в гарнитуре, и в динамике.
        controller.refused += listOf(FakeAudioEndpoints.airPodsOutput, FakeAudioEndpoints.speaker)
        // Конвейер под проверкой.
        val pipeline = pipeline()

        // Когда и тогда: маршрута нет — фокус и режим звука возвращены.
        assertEquals(AudioPipelineError.NO_OUTPUT, pipeline.start())
        assertEquals(1, controller.clearCount)
        assertEquals(1, focus.abandonCount)
        assertFalse(pipeline.state.value.isRunning)
    }

    /** Второй запуск идущего звука — «занято»; остановка возвращает всё системе и безопасна повторно. */
    @Test
    fun secondStartIsBusyAndStopIsIdempotent() = runTest {
        // Дано: звук запущен.
        val pipeline = startedPipeline()

        // Когда и тогда: второй запуск отклонён; остановка — один раз, сколько бы её ни вызывали.
        assertEquals(AudioPipelineError.BUSY, pipeline.start())
        pipeline.stop()
        pipeline.stop()
        assertFalse(pipeline.state.value.isRunning)
        assertEquals(1, controller.clearCount)
        assertEquals(1, focus.abandonCount)
    }

    /** Звонок забрал фокус: звук остановлен и возвращён системе, движок получает причину. */
    @Test
    fun focusLossInterruptsConversation() = runTest {
        // Дано: идёт разговор.
        val pipeline = startedPipeline()

        // Когда: система забрала фокус.
        focus.lose()
        advanceUntilIdle()

        // Тогда: звук остановлен, причина — система.
        assertFalse(pipeline.state.value.isRunning)
        assertEquals(1, controller.clearCount)
        assertEquals(
            listOf<AudioPipelineEvent>(AudioPipelineEvent.Interrupted(AudioInterruption.SYSTEM)),
            events,
        )
    }

    /** Гарнитуру отключили посреди разговора: он продолжается на телефоне; подключили — возвращается. */
    @Test
    fun conversationFollowsHeadset() = runTest {
        // Дано: разговор идёт в AirPods.
        val pipeline = startedPipeline()

        // Когда: AirPods отключились.
        routing.headsetValue = null
        deviceChanges.tryEmit(Unit)
        advanceTimeBy(ROUTE_SETTLE_MILLIS * 2)

        // Тогда: разговор идёт на динамике телефона.
        assertTrue(pipeline.state.value.isRunning)
        assertEquals(FakeAudioEndpoints.speaker, pipeline.state.value.output)
        assertNull(pipeline.state.value.headset)

        // Когда: AirPods подключились снова.
        routing.headsetValue = FakeAudioEndpoints.airPods
        deviceChanges.tryEmit(Unit)
        advanceTimeBy(ROUTE_SETTLE_MILLIS * 2)

        // Тогда: разговор вернулся в гарнитуру.
        assertEquals(FakeAudioEndpoints.airPodsOutput, pipeline.state.value.output)
        assertEquals(
            listOf(FakeAudioEndpoints.airPodsOutput, FakeAudioEndpoints.speaker, FakeAudioEndpoints.airPodsOutput),
            controller.selected,
        )
    }

    /** Уведомление о тех же устройствах ничего не переключает: маршрут просится у системы один раз. */
    @Test
    fun unchangedDevicesDoNotReroute() = runTest {
        // Дано: разговор идёт в AirPods.
        startedPipeline()

        // Когда: система прислала уведомление, а набор устройств прежний.
        deviceChanges.tryEmit(Unit)
        advanceTimeBy(ROUTE_SETTLE_MILLIS * 2)

        // Тогда: просьба о маршруте была одна — при старте.
        assertEquals(listOf(FakeAudioEndpoints.airPodsOutput), controller.selected)
    }

    /** Звонок без гарнитуры идёт «у уха» — в разговорный динамик, а не в громкий. */
    @Test
    fun callPreferenceUsesEarpieceWhenThereIsNoHeadset() = runTest {
        // Дано: телефон без гарнитуры, но с разговорным динамиком.
        routing.headsetValue = null
        routing.earpiece = FakeAudioEndpoints.earpiece
        // Конвейер без запуска.
        val pipeline = pipeline()

        // Когда: звонок запущен.
        assertNull(pipeline.start(AudioInputPreference.CALL))
        runCurrent()

        // Тогда: система просили включить разговорный динамик, а не громкий.
        assertEquals(listOf(FakeAudioEndpoints.earpiece), controller.selected)
        assertEquals(FakeAudioEndpoints.earpiece, pipeline.state.value.output)
    }

    /** У планшета нет разговорного динамика — звонок идёт в громкий. */
    @Test
    fun callPreferenceFallsBackToSpeakerWithoutEarpiece() = runTest {
        // Дано: ни гарнитуры, ни разговорного динамика.
        routing.headsetValue = null
        // Конвейер без запуска.
        val pipeline = pipeline()

        // Когда: звонок запущен.
        assertNull(pipeline.start(AudioInputPreference.CALL))
        runCurrent()

        // Тогда: громкий динамик.
        assertEquals(listOf(FakeAudioEndpoints.speaker), controller.selected)
    }

    /** Гарнитура выигрывает у разговорного динамика, если не просили «Телефон» явно. */
    @Test
    fun callPreferencePrefersHeadsetButEarpiecePreferenceDoesNot() = runTest {
        // Дано: AirPods подключены и разговорный динамик есть.
        routing.earpiece = FakeAudioEndpoints.earpiece
        // Конвейер без запуска.
        val pipeline = pipeline()

        // Когда: звонок запущен как обычно.
        assertNull(pipeline.start(AudioInputPreference.CALL))
        runCurrent()
        // Тогда: AirPods.
        assertEquals(FakeAudioEndpoints.airPodsOutput, pipeline.state.value.output)

        // Когда: пользователь выбрал «Телефон» — гарнитура подключена, но звук у уха.
        assertTrue(pipeline.changeRoute(AudioInputPreference.EARPIECE))
        // Тогда: разговорный динамик.
        assertEquals(FakeAudioEndpoints.earpiece, pipeline.state.value.output)
    }

    /** Переключение маршрута на лету: динамик, затем обратно за гарнитурой; отказ системы оставляет прежний. */
    @Test
    fun changeRouteSwitchesRunningAudioAndKeepsOldOneOnRefusal() = runTest {
        // Дано: звонок в AirPods.
        val pipeline = startedPipeline()

        // Когда: «Динамик».
        assertTrue(pipeline.changeRoute(AudioInputPreference.PHONE))
        // Тогда: громкий динамик.
        assertEquals(FakeAudioEndpoints.speaker, pipeline.state.value.output)

        // Когда: система не включает AirPods.
        controller.refused += FakeAudioEndpoints.airPodsOutput
        // Тогда: переключение отвергнуто и звук не ушёл ни на какой запасной выход, остался динамик.
        assertFalse(pipeline.changeRoute(AudioInputPreference.HEADSET_FIRST))
        assertEquals(FakeAudioEndpoints.speaker, pipeline.state.value.output)
    }

    /** Без запущенного звука маршрут не переключается. */
    @Test
    fun changeRouteDoesNothingWhenAudioIsStopped() = runTest {
        // Дано: конвейер без запуска.
        val pipeline = pipeline()

        // Тогда: переключать нечего.
        assertFalse(pipeline.changeRoute(AudioInputPreference.PHONE))
        assertTrue(controller.selected.isEmpty())
    }

    /** Конвейер на фейках и диспетчере теста; его события собираются в [events]. */
    private fun TestScope.pipeline(): LiveAudioPipeline {
        // Диспетчер теста: слежение конвейера идёт по виртуальному времени.
        val dispatcher = StandardTestDispatcher(testScheduler)
        // Своя область, а не backgroundScope: её задачи дожидается advanceUntilIdle (ERR-0010).
        val scope = CoroutineScope(dispatcher + SupervisorJob()).also { pipelineScope = it }
        // Конвейер под проверкой.
        val pipeline = LiveAudioPipeline(
            router = LiveAudioRouter(routing, controller),
            focus = focus,
            devices = { deviceChanges },
            scope = scope,
            dispatchers = FakeDispatcherProvider(dispatcher),
        )
        scope.launch { pipeline.events.collect { events += it } }
        runCurrent()
        return pipeline
    }

    /** Конвейер с уже запущенным звуком. */
    private suspend fun TestScope.startedPipeline(): LiveAudioPipeline {
        // Конвейер и его запуск с предпочтением по умолчанию.
        val pipeline = pipeline()
        assertNull(pipeline.start())
        runCurrent()
        return pipeline
    }

    /** Устройство связи, которое отказывает в выбранных выходах. */
    private class SelectiveController : CommunicationDeviceController {
        /** Выходы, в которых «система» отказывает. */
        val refused = mutableListOf<AudioEndpoint>()

        /** Выходы, которые просили включить, по порядку. */
        val selected = mutableListOf<AudioEndpoint>()

        /** Сколько раз звук возвращали системе. */
        var clearCount = 0
            private set

        /** Запоминает просьбу; отказывает, если выход в списке отказов. */
        override suspend fun select(endpoint: AudioEndpoint): Boolean {
            selected += endpoint
            return endpoint !in refused
        }

        /** Считает возвраты звука системе. */
        override fun clear() {
            clearCount += 1
        }
    }

    /** Данные тестов. */
    private companion object {
        /** Пауза после смены набора устройств, мс (как в конвейере). */
        const val ROUTE_SETTLE_MILLIS = 300L
    }
}
