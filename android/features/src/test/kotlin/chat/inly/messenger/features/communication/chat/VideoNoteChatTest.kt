/*
 * VideoNoteChatTest.kt
 * Inly Android · Features · Тесты · Чат
 *
 * Что делает: проверяет запись видеокружка (C-0054) в ViewModel чата: переключение режима коротким касанием (голос ↔
 * кружок), круг предпросмотра, запись с камеры и отправку, отмену, автопередачу на пределе записи, разрешения и сборку
 * без записи кружков.
 * Зачем: кружок пишется по тому же жесту, что и голосовое, — ошибка здесь молча отправляет пустое сообщение или теряет
 * запись.
 * Связи: ChatViewModel с фейками сервисов из общих тестовых фикстур (FakeVideoNoteRecorder).
 */

package chat.inly.messenger.features.communication.chat

import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.features.communication.chat.model.ChatRequest
import chat.inly.messenger.services.messages.videonote.VideoNoteHost
import chat.inly.messenger.services.messages.videonote.VideoNoteRecordingState
import chat.inly.messenger.services.testing.FakeVideoNoteRecorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Тесты записи видеокружка в ViewModel чата. */
@OptIn(ExperimentalCoroutinesApi::class)
class VideoNoteChatTest {
    /** Чат под тестом над фейками. */
    private val rig = ChatRig()

    /** Окно камеры для теста: записи не нужно, важно, что круг его отдал. */
    private val host: VideoNoteHost = object : VideoNoteHost {}

    /** Главный диспетчер — немедленный диспетчер теста. */
    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    /** Возвращает главный диспетчер. */
    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    /** Режим кружка: круг появился, запись пошла и ушла кружком без подписи. */
    @Test
    fun videoNoteRecordedAndSent() = runTest {
        // Дано: кнопка в режиме кружка.
        rig.chatPrefs.setVideoNoteMode(true)
        // Запись кружка под тестом.
        val notes = FakeVideoNoteRecorder()
        // Модель чата под тестом.
        val model = rig.model(videoNotes = notes).also { collect(it) }

        // Когда: палец лёг — круг показан, запись ещё не начата.
        model.videoNote.onStart(cameraGranted = true, micGranted = true)
        assertTrue(model.uiState.value.videoNote != null)
        assertTrue(notes.calls.isEmpty())

        // Когда: круг отдал окно камеры и палец отпущен.
        model.videoNote.onHost(host)
        assertEquals(listOf("start"), notes.calls)
        model.videoNote.onFinish()

        // Тогда: запись остановлена, кружок подготовлен и ушёл без подписи, круга нет.
        assertEquals(listOf("start", "stop"), notes.calls)
        assertTrue(rig.preparer.calls.contains("videoNote:4000"))
        // Отправленное вложение.
        val sent = rig.messages.sentAttachments.single()
        assertTrue(sent.attachment.videoNote)
        assertEquals("", sent.caption)
        assertNull(model.uiState.value.videoNote)
    }

    /** Короткое касание в режиме кружка ничего не отправляет, а возвращает кнопку к голосовому. */
    @Test
    fun shortTapSwitchesBackToVoice() = runTest {
        rig.chatPrefs.setVideoNoteMode(true)
        // Запись кружка: слишком короткая — `stop` вернёт `null`.
        val notes = FakeVideoNoteRecorder().apply { result = null }
        // Модель чата под тестом.
        val model = rig.model(videoNotes = notes).also { collect(it) }

        model.videoNote.onStart(cameraGranted = true, micGranted = true)
        model.videoNote.onHost(host)
        model.videoNote.onFinish()

        assertFalse(rig.chatPrefs.prefs.value.videoNoteMode)
        assertTrue(rig.messages.sentAttachments.isEmpty())
        assertEquals(UiText.Res(R.string.chat_voice_record), model.uiState.value.notice?.text)
        assertNull(model.uiState.value.videoNote)
    }

    /** Короткое касание голосового переключает кнопку на кружок и подсказывает «Удерживай». */
    @Test
    fun shortVoiceTapSwitchesToVideo() = runTest {
        rig.recorder.result = null
        // Модель чата под тестом.
        val model = rig.model(videoNotes = FakeVideoNoteRecorder()).also { collect(it) }

        model.voice.onStart(micGranted = true)
        model.voice.onFinish()

        assertTrue(rig.chatPrefs.prefs.value.videoNoteMode)
        assertTrue(model.uiState.value.composer.voice?.videoMode == true)
        assertEquals(UiText.Res(R.string.chat_videoNote_record), model.uiState.value.notice?.text)
        assertTrue(rig.messages.sentAttachments.isEmpty())
    }

    /** Предел записи: кружок уходит сам, без отпускания пальца. */
    @Test
    fun limitSendsByItself() = runTest {
        rig.chatPrefs.setVideoNoteMode(true)
        // Запись кружка под тестом.
        val notes = FakeVideoNoteRecorder()
        // Модель чата под тестом.
        val model = rig.model(videoNotes = notes).also { collect(it) }
        model.videoNote.onStart(cameraGranted = true, micGranted = true)
        model.videoNote.onHost(host)

        // Когда: записано 60 с — предел.
        notes.mutableState.value =
            VideoNoteRecordingState(isRecording = true, elapsedMs = LIMIT_MILLIS, limitReached = true)

        // Тогда: запись остановлена и ушла сама, один раз.
        assertEquals(listOf("start", "stop"), notes.calls)
        assertTrue(rig.messages.sentAttachments.single().attachment.videoNote)
        assertNull(model.uiState.value.videoNote)
    }

    /** Отмена записи: камера выключена, круга нет, ничего не отправлено, режим прежний. */
    @Test
    fun cancelStopsWithoutSending() = runTest {
        rig.chatPrefs.setVideoNoteMode(true)
        // Запись кружка под тестом.
        val notes = FakeVideoNoteRecorder()
        // Модель чата под тестом.
        val model = rig.model(videoNotes = notes).also { collect(it) }
        model.videoNote.onStart(cameraGranted = true, micGranted = true)
        model.videoNote.onHost(host)

        model.videoNote.onCancel()

        assertTrue(notes.calls.contains("cancel"))
        assertNull(model.uiState.value.videoNote)
        assertTrue(rig.messages.sentAttachments.isEmpty())
        assertTrue(rig.chatPrefs.prefs.value.videoNoteMode)
    }

    /**
     * Разрешения: без камеры — просьба дать оба; отказ — уведомление с настройками; сборка без кружков режим не
     * меняет.
     */
    @Test
    fun permissionsAndBuildWithoutVideoNotes() = runTest {
        // Запись кружка под тестом.
        val notes = FakeVideoNoteRecorder()
        // Модель чата под тестом.
        val model = rig.model(videoNotes = notes).also { collect(it) }

        // Когда: камеры нет — просьба спросить оба разрешения, запись не начинается.
        model.videoNote.onStart(cameraGranted = false, micGranted = true)
        assertEquals(ChatRequest.VideoNotePermission, model.uiState.value.request)
        assertTrue(notes.calls.isEmpty())
        model.search.onRequestHandled()

        // Тогда: отказ отвечает уведомлением с кнопкой настроек.
        model.videoNote.onPermissionResult(granted = false)
        assertEquals(UiText.Res(R.string.chat_videoNote_cameraDenied), model.uiState.value.notice?.text)
        assertTrue(model.uiState.value.notice?.opensSettings == true)

        // Когда: сборка без записи кружков — короткое касание голосового.
        rig.recorder.result = null
        // Модель чата без записи кружков.
        val voiceOnly = rig.model().also { collect(it) }
        voiceOnly.voice.onStart(micGranted = true)
        voiceOnly.voice.onFinish()

        // Тогда: режим прежний, подсказка голосового.
        assertFalse(rig.chatPrefs.prefs.value.videoNoteMode)
        assertEquals(UiText.Res(R.string.chat_voice_record), voiceOnly.uiState.value.notice?.text)
    }

    /** Камера не открылась: круг убирается, уведомление с настройками, запись не идёт. */
    @Test
    fun cameraUnavailableShowsSettingsNotice() = runTest {
        rig.chatPrefs.setVideoNoteMode(true)
        // Запись кружка: камера недоступна.
        val notes = FakeVideoNoteRecorder().apply { available = false }
        // Модель чата под тестом.
        val model = rig.model(videoNotes = notes).also { collect(it) }

        model.videoNote.onStart(cameraGranted = true, micGranted = true)
        model.videoNote.onHost(host)

        assertEquals(listOf("start"), notes.calls)
        assertNull(model.uiState.value.videoNote)
        assertEquals(UiText.Res(R.string.chat_videoNote_cameraDenied), model.uiState.value.notice?.text)
        assertTrue(rig.messages.sentAttachments.isEmpty())
    }

    /** Подписка на состояние, чтобы оно собиралось. */
    private fun TestScope.collect(model: ChatViewModel) {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.uiState.collect {} }
    }

    /** Значения тестов. */
    private companion object {
        /** Предел записи кружка, мс. */
        const val LIMIT_MILLIS = 60_000L
    }
}
