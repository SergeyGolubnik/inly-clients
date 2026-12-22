/*
 * GroupCallMedia.kt
 * Inly Android · Services · Групповые звонки
 *
 * Что делает: включает локальные источники одной комнаты под её допуском.
 * Зачем: публикация может завершиться после прекращения передачи (ERR-0314).
 * Связи: GroupCallManager, GroupCallLease, groupCallOverrides.
 */

package chat.inly.messenger.services.groupcall

import io.livekit.android.room.participant.LocalParticipant
import io.livekit.android.room.track.LocalVideoTrack
import io.livekit.android.room.track.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Ручные и начальные публикации отменяются вместе, без ожидания SDK под блокировкой менеджера.
 * @property participant издатель этой комнаты.
 * @property lease право передачи только для этой попытки.
 * @param parent область менеджера.
 * @property snapshot обновление видимых состояний дорожек.
 */
internal class GroupCallMedia(
    private val participant: LocalParticipant,
    private val lease: GroupCallLease,
    parent: CoroutineScope,
    private val snapshot: () -> Unit,
) {
    /** Отмена всех вызовов SDK текущего входа. */
    private val scope = CoroutineScope(parent.coroutineContext + SupervisorJob(parent.coroutineContext[Job]))

    /** Единственный создатель дорожки даже при параллельных нажатиях. */
    private val cameraLock = Mutex()

    /** Видеозвонок сначала включает звук. */
    fun start(video: Boolean) {
        scope.launch {
            setMicrophone(true)
            if (video) setCamera(true)
        }
    }

    /** Микрофон сериализуется внутри LiveKit, защита установлена на его модуле записи. */
    fun microphone(on: Boolean) {
        scope.launch { setMicrophone(on) }
    }

    /** При первом ручном включении также нужна защищённая дорожка. */
    fun camera(on: Boolean) {
        scope.launch { setCamera(on) }
    }

    /** Выход и отзыв не ждут приостановленную публикацию. */
    fun cancel() {
        scope.cancel()
    }

    /** На момент исполнения задача могла уже устареть. */
    private suspend fun setMicrophone(on: Boolean) {
        if (!lease.valid()) return
        runCatching { participant.setMicrophoneEnabled(on) }
        if (lease.valid()) snapshot()
    }

    /** Проверяем право после ожидания предыдущей публикации. */
    private suspend fun setCamera(on: Boolean) {
        cameraLock.withLock {
            if (!lease.valid()) return
            runCatching { updateCamera(on) }
            if (lease.valid()) snapshot()
        }
    }

    /** setCameraEnabled(true) может создать обычную дорожку при исчезновении публикации. */
    private suspend fun updateCamera(on: Boolean) {
        // У существующей публикации сохраняем процессор и при смене камеры, и при повторном включении.
        val publication = participant.getTrackPublication(Track.Source.CAMERA)
        if (publication != null) {
            publication.muted = !on
            // Как в LiveKit, освобождаем камеру при выключении.
            val camera = publication.track as? LocalVideoTrack ?: return
            if (on && lease.valid()) camera.startCapture() else camera.stopCapture()
        } else if (on) {
            publishCamera()
        }
    }

    /** Незавершённое включение также может владеть камерой. */
    private suspend fun publishCamera() {
        // До первого кадра, включая период ожидания ответа на публикацию.
        val track = participant.createVideoTrack(videoProcessor = GroupCallVideoProcessor(lease::valid))
        var published = false
        try {
            if (!lease.valid()) return
            track.start()
            track.startCapture()
            if (lease.valid()) published = participant.publishVideoTrack(track)
        } finally {
            // При отмене после передачи владения дорожку освобождает сама комната.
            if (!published && participant.getTrackPublication(Track.Source.CAMERA)?.track !== track) {
                runCatching { track.stop() }
                runCatching { track.dispose() }
            }
        }
    }
}
