/*
 * CallHarness.kt
 * Inly Android · Services · Тесты · Звонки
 *
 * Что делает: собирает движок звонка на фейках (сервер, сокет реле, звук, система) и часах виртуального времени
 * теста.
 * Зачем: все тесты движка начинаются одинаково; часы идут по виртуальному времени, поэтому темп отправки звука
 * проверяется без ожидания.
 * Связи: используют тесты LiveCallEngine*; фейки — FakeCallBackend, FakeCallSignalTransport, FakeCallSystem,
 * FakeAudioPipeline.
 */

package chat.inly.messenger.services.call

import chat.inly.messenger.core.util.Clock
import chat.inly.messenger.services.audio.FakeAudioPipeline
import chat.inly.messenger.services.call.video.FakeVideoMediaProvider
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope

/**
 * Движок звонка на фейках.
 *
 * @param testScope область теста: из неё берутся виртуальное время и фоновая область движка.
 * @property video «железо» видео; `null` — видеозвонков нет.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class CallHarness(testScope: TestScope, val video: FakeVideoMediaProvider? = null) {
    /** Сервер. */
    val backend = FakeCallBackend()

    /** Сокет реле. */
    val transport = FakeCallSignalTransport()

    /** Звук. */
    val audio = FakeAudioPipeline()

    /** Система: запоминает, сколько раз был остановлен звук к концу звонка. */
    val system = FakeCallSystem { audio.stopCount }

    /** Разрешение на микрофон выдано. */
    var microphoneGranted = true

    /** Часы по виртуальному времени теста. */
    val clock = object : Clock {
        /** Наносекунды виртуального времени. */
        override fun nowNanos(): Long = testScope.testScheduler.currentTime * Clock.NANOS_IN_MILLI
    }

    /** Движок под проверкой. */
    val engine = LiveCallEngine(
        backend = backend,
        audio = audio,
        signalTransport = { transport },
        env = CallEnvironment(
            microphoneGranted = { microphoneGranted },
            peerName = { contactId, _ -> "contact:${contactId.orEmpty()}" },
        ),
        system = system,
        scope = testScope.backgroundScope,
        clock = clock,
        videoProvider = video,
    )

    /** Текущее состояние звонка. */
    val state: CallState
        get() = engine.state.value

    /** Сервер прислал `state` с [text] через сокет. */
    fun serverState(text: String) {
        transport.serverSends(text)
    }
}
