/*
 * AndroidVideoNoteRecorder.kt
 * Inly Android · Services · Сообщения · Видеокружки
 *
 * Что делает: пишет видеокружок через CameraX — Preview в окно экрана и VideoCapture (Recorder, SD 4:3, звук
 * с микрофона) в файл MP4; фронтальная камера зеркалится, как в предпросмотре. Запись «постоянная»
 * (asPersistentRecording): смена камеры перепривязывает use case, а файл пишется дальше.
 * Зачем: см. VideoNoteRecorder; квадрат и битрейт делает AttachmentPreparer.videoNote (Media3), так проще и одинаково
 * на всех камерах, чем обрезать кадр при записи.
 * Связи: реализует VideoNoteRecorder; окно — AndroidVideoNoteHost; создаёт MessagesGraph.
 */

package chat.inly.messenger.services.messages.videonote

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import androidx.annotation.OptIn
import androidx.camera.core.AspectRatio
import androidx.camera.core.CameraSelector
import androidx.camera.core.MirrorMode
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.camera.video.ExperimentalPersistentRecording
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.lifecycle.LifecycleOwner
import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.core.util.Clock
import chat.inly.messenger.models.messages.MessagesTuning
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.UUID

/**
 * Окно предпросмотра кружка на Android.
 *
 * @property owner жизненный цикл экрана: камера выключится и сама, если экран ушёл.
 * @property surface поверхность PreviewView (`previewView.surfaceProvider`).
 */
public class AndroidVideoNoteHost(
    public val owner: LifecycleOwner,
    public val surface: Preview.SurfaceProvider,
) : VideoNoteHost

/**
 * Запись кружка через CameraX.
 *
 * @property context контекст приложения.
 * @property scope область таймера записи.
 * @property clock часы: длительность записи.
 */
internal class AndroidVideoNoteRecorder(
    private val context: Context,
    private val scope: CoroutineScope,
    private val clock: Clock,
) : VideoNoteRecorder {
    /** Состояние записи. */
    private val _state = MutableStateFlow(VideoNoteRecordingState())

    /** Состояние записи только для чтения. */
    override val state: StateFlow<VideoNoteRecordingState> = _state.asStateFlow()

    /** Идущая запись; `null` — записи нет. */
    private var current: Session? = null

    /** Таймер записи. */
    private var ticker: Job? = null

    /**
     * Идущая запись.
     *
     * @property camera камера процесса с use case записи.
     * @property recording запись в файл.
     * @property file временный файл.
     * @property startedAt время старта, мс.
     * @property finished событие конца записи (файл дописан).
     * @property front снимает фронтальная камера.
     */
    private class Session(
        val camera: Camera,
        val recording: Recording,
        val file: File,
        val startedAt: Long,
        val finished: CompletableDeferred<VideoRecordEvent.Finalize>,
        var front: Boolean,
    )

    /**
     * Привязка камеры.
     *
     * @property provider камеры процесса.
     * @property owner жизненный цикл экрана.
     * @property preview предпросмотр.
     * @property capture запись видео.
     */
    private class Camera(
        val provider: ProcessCameraProvider,
        val owner: LifecycleOwner,
        val preview: Preview,
        val capture: VideoCapture<Recorder>,
    ) {
        /** Привязывает предпросмотр и запись к камере [front]. */
        fun bind(front: Boolean) {
            val selector = if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
            provider.bindToLifecycle(owner, selector, preview, capture)
        }

        /** Отвязывает предпросмотр и запись. */
        fun unbind() {
            provider.unbind(preview, capture)
        }
    }

    @SuppressLint("MissingPermission") // разрешения камеры и микрофона проверены выше
    @OptIn(ExperimentalPersistentRecording::class) // смена камеры без обрыва записи; CameraX закреплён в каталоге
    override suspend fun start(host: VideoNoteHost): Boolean {
        if (current != null) return false
        val window = host as? AndroidVideoNoteHost ?: return false
        if (!granted(Manifest.permission.CAMERA) || !granted(Manifest.permission.RECORD_AUDIO)) return false
        // Временный файл записи: удаляется после подготовки вложения или при отмене.
        val file = File(context.cacheDir, "video-note-${UUID.randomUUID()}.mp4")
        return try {
            val provider = ProcessCameraProvider.awaitInstance(context)
            val preview = Preview.Builder().setResolutionSelector(FOUR_THREE).build()
            preview.surfaceProvider = window.surface
            val recorder = Recorder.Builder()
                .setQualitySelector(SD)
                .setAspectRatio(AspectRatio.RATIO_4_3)
                .build()
            val capture = VideoCapture.Builder(recorder).setMirrorMode(MirrorMode.MIRROR_MODE_ON_FRONT_ONLY).build()
            val camera = Camera(provider, window.owner, preview, capture).also { it.bind(front = true) }
            val finished = CompletableDeferred<VideoRecordEvent.Finalize>()
            val recording = capture.output
                .prepareRecording(context, FileOutputOptions.Builder(file).build())
                .withAudioEnabled()
                .asPersistentRecording()
                .start(context.mainExecutor) { event ->
                    if (event is VideoRecordEvent.Finalize) finished.complete(event)
                }
            current = Session(camera, recording, file, clock.nowMillis(), finished, front = true)
            _state.value = VideoNoteRecordingState(isRecording = true, frontCamera = true)
            startTicker()
            true
        } catch (error: IllegalStateException) {
            fail(file, error)
        } catch (error: IllegalArgumentException) {
            fail(file, error)
        } catch (error: SecurityException) {
            fail(file, error)
        }
    }

    override fun switchCamera() {
        val session = current ?: return
        val front = !session.front
        try {
            session.camera.unbind()
            session.camera.bind(front)
            session.front = front
            _state.update { it.copy(frontCamera = front) }
        } catch (error: IllegalArgumentException) {
            // Второй камеры нет — возвращаем прежнюю.
            AppLog.note("кружок: камера не сменилась (${error.javaClass.simpleName})")
            rebind(session)
        }
    }

    override suspend fun stop(): VideoNoteRecord? {
        val session = current ?: return null
        val elapsed = (clock.nowMillis() - session.startedAt).toInt()
        session.recording.stop()
        // Конец записи — когда файл дописан; дольше [FINALIZE_MILLIS] — запись считается сорванной.
        val finished = withTimeoutOrNull(FINALIZE_MILLIS) { session.finished.await() }
        release(session)
        val ok = finished != null && usable(finished) && session.file.length() > 0
        val duration = finished?.recordedDurationMillis()?.takeIf { it > 0 } ?: elapsed
        if (!ok || duration < MessagesTuning.VIDEO_NOTE_MIN_MILLIS) {
            if (finished != null && !usable(finished)) AppLog.note("кружок: запись сорвалась (${finished.error})")
            session.file.delete()
            return null
        }
        return VideoNoteRecord(session.file, duration.coerceAtMost(MAX_MILLIS))
    }

    override fun cancel() {
        val session = current ?: return
        session.recording.close()
        release(session)
        session.file.delete()
    }

    /** Есть ли разрешение [permission]. */
    private fun granted(permission: String): Boolean =
        context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    /** Запись годится: без ошибки или остановлена пределом (файл дописан). */
    private fun usable(event: VideoRecordEvent.Finalize): Boolean =
        !event.hasError() || event.error == VideoRecordEvent.Finalize.ERROR_DURATION_LIMIT_REACHED

    /** Длительность из статистики записи, мс. */
    private fun VideoRecordEvent.Finalize.recordedDurationMillis(): Int =
        (recordingStats.recordedDurationNanos / NANOS_IN_MILLI).toInt()

    /** Привязывает камеру записи [session] заново (после неудачной смены). */
    private fun rebind(session: Session) {
        try {
            session.camera.bind(session.front)
        } catch (error: IllegalArgumentException) {
            AppLog.note("кружок: камера не вернулась (${error.javaClass.simpleName})")
        }
    }

    /** Выключает камеру и сбрасывает состояние. */
    private fun release(session: Session) {
        ticker?.cancel()
        ticker = null
        current = null
        try {
            session.camera.unbind()
        } catch (error: IllegalStateException) {
            AppLog.note("кружок: камера не отвязалась (${error.javaClass.simpleName})")
        }
        _state.value = VideoNoteRecordingState(frontCamera = session.front)
    }

    /** Запись не началась: файл удаляется, камера отпускается. */
    private fun fail(file: File, error: Exception): Boolean {
        AppLog.note("кружок: запись не началась (${error.javaClass.simpleName})")
        file.delete()
        current = null
        return false
    }

    /** Таймер: сколько записано и признак предела. */
    private fun startTicker() {
        ticker?.cancel()
        ticker = scope.launch {
            while (true) {
                val running = current ?: break
                val elapsed = clock.nowMillis() - running.startedAt
                _state.update {
                    it.copy(elapsedMs = elapsed, limitReached = elapsed >= MAX_MILLIS)
                }
                delay(TICK_MILLIS)
            }
        }
    }

    /** Значения записи. */
    private companion object {
        /** Предпросмотр 4:3 — как запись: кадр в круге не скачет. */
        val FOUR_THREE: ResolutionSelector = ResolutionSelector.Builder()
            .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
            .build()

        /** Качество записи: SD, нет — ближайшее; квадрат 400 px всё равно вырезается потом. */
        val SD: QualitySelector =
            QualitySelector.from(Quality.SD, FallbackStrategy.higherQualityOrLowerThan(Quality.SD))

        const val MILLIS = 1_000
        const val MAX_MILLIS = MessagesTuning.VIDEO_NOTE_MAX_SECONDS * MILLIS
        const val NANOS_IN_MILLI = 1_000_000L
        const val TICK_MILLIS = 100L
        const val FINALIZE_MILLIS = 5_000L
    }
}
