/*
 * ChatMediaViewModelTest.kt
 * Inly Android · Features · Тесты · Чат
 *
 * Что делает: проверяет ViewModel чата: шапка («печатает…», «в сети», «Говорит на …»), почему писать нельзя, лента,
 * закреп, черновик и открытый чат, отправка текста (поле очищается сразу, ответ, изменение, слишком длинный текст),
 * меню сообщения (перевод, повтор, закреп, копирование), окна (удалить, пожаловаться, переслать текст и вложение),
 * вложения (подготовка, лист «Отправить», «HD», отмена, касание), голосовые (разрешение, запись, отмена, короткая
 * запись, занят звук), поиск и подсветку перехода.
 * Зачем: чат — главный экран «Общения»; ошибки здесь — потерянный текст, неотправленное вложение, лишний платный
 * перевод
 * (ERR-0228, ERR-0229, ERR-0236, ERR-0237, ERR-0252 iOS).
 * Связи: ChatViewModel с фейками сервисов из общих тестовых фикстур.
 */

package chat.inly.messenger.features.communication.chat

import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.designsystem.components.communication.InlyAttachmentKind
import chat.inly.messenger.designsystem.components.communication.InlyAttachmentState
import chat.inly.messenger.features.communication.chat.ChatRig.Companion.CHAT
import chat.inly.messenger.features.communication.chat.ChatRig.Companion.MAX_MB
import chat.inly.messenger.features.communication.chat.ChatRig.Companion.OTHER
import chat.inly.messenger.features.communication.chat.model.ChatRequest
import chat.inly.messenger.models.messages.AttachmentKind
import chat.inly.messenger.models.messages.ChatAttachment
import chat.inly.messenger.services.messages.MessagesState
import chat.inly.messenger.services.messages.PrepareFailure
import chat.inly.messenger.services.testing.FakeMessagesService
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

/** Тесты вложений и голосовых в ViewModel чата. */
@OptIn(ExperimentalCoroutinesApi::class)
class ChatMediaViewModelTest {
    /** Чат под тестом над фейками. */
    private val rig = ChatRig()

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

    /** Фото из галереи: подготовка, лист «Отправить»; с «HD» файл собирается заново, исходный удаляется. */
    @Test
    fun pickedPhotoGoesThroughSendSheet() = runTest {
        // Модель чата под тестом.
        val model = rig.model().also { collect(it) }

        // Когда: выбрано фото.
        model.attachments.onMediaPicked("content://photo/1", isVideo = false)

        // Тогда: лист «Отправить» с фото, «HD» доступно.
        val pending = checkNotNull(model.uiState.value.pending)
        assertEquals(AttachmentKind.IMAGE, pending.kind)
        assertTrue(pending.canHd)

        // Когда: отправлено с подписью и «HD».
        model.attachments.onSendPending(caption = " вот ", hd = true)

        // Тогда: фото собрано заново в «HD», ушло с подписью, лист закрыт.
        assertEquals(listOf("photo:content://photo/1:false", "photo:content://photo/1:true"), rig.preparer.calls)
        assertEquals("вот", rig.messages.sentAttachments.single().caption)
        assertNull(model.uiState.value.pending)
    }

    /** Отмена листа удаляет подготовленный файл; видео и документ идут своими подготовками. */
    @Test
    fun cancelPendingRemovesFile() = runTest {
        // Модель чата под тестом.
        val model = rig.model().also { collect(it) }
        // Файл готового вложения кладём в папку, чтобы увидеть удаление.
        rig.files.stored["prepared-1"] = byteArrayOf(1)

        model.attachments.onDocumentPicked("content://doc/1")
        assertEquals(AttachmentKind.FILE, model.uiState.value.pending?.kind)
        model.attachments.onCancelPending()

        assertNull(model.uiState.value.pending)
        assertFalse(rig.files.stored.containsKey("prepared-1"))
        model.attachments.onMediaPicked("content://video/1", isVideo = true)
        assertTrue(rig.preparer.calls.contains("video:content://video/1"))
    }

    /** Файл не подготовился: уведомление по причине, листа нет. */
    @Test
    fun prepareFailureShowsNotice() = runTest {
        rig.preparer.failure = PrepareFailure.TOO_LARGE
        // Модель чата под тестом.
        val model = rig.model().also { collect(it) }

        model.attachments.onMediaPicked("content://photo/1", isVideo = false)

        assertNull(model.uiState.value.pending)
        assertEquals(
            UiText.Res(R.string.chat_attach_failureTooLarge, MAX_MB),
            model.uiState.value.notice?.text,
        )
    }

    /** Касание вложения: «Скачать» качает, документ открывается просьбой, фото — на весь экран; голосовое играет. */
    @Test
    fun attachmentClicksByState() = runTest {
        // Дано: не скачанное фото, готовый документ, готовое фото и готовое голосовое.
        rig.messages.mutableState.value = MessagesState(
            chats = mapOf(
                CHAT to listOf(
                    rig.attachmentMessage("a", AttachmentKind.IMAGE, localFile = null, available = true),
                    rig.attachmentMessage(
                        "b", AttachmentKind.FILE, localFile = "doc/Отчёт.pdf", mime = "application/pdf",
                    ),
                    rig.attachmentMessage("c", AttachmentKind.IMAGE, localFile = "photo.jpg"),
                    rig.attachmentMessage("d", AttachmentKind.VOICE, localFile = "voice.m4a"),
                ),
            ),
        )
        // Модель чата под тестом.
        val model = rig.model().also { collect(it) }

        // Когда: касание каждого.
        model.attachments.onAttachmentClick(rig.row(model, "a"))
        model.attachments.onAttachmentClick(rig.row(model, "b"))
        model.attachments.onAttachmentClick(rig.row(model, "c"))
        model.attachments.onAttachmentClick(rig.row(model, "d"))

        // Тогда: скачивание, просьба открыть документ, фото на весь экран, плеер.
        assertTrue(rig.messages.calls.contains("download:a"))
        assertEquals(ChatRequest.OpenFile("doc/Отчёт.pdf", "application/pdf"), model.uiState.value.request)
        assertEquals(ChatUiState.Viewer(AttachmentKind.IMAGE, "photo.jpg"), model.uiState.value.viewer)
        assertTrue(rig.player.calls.contains("toggle:d"))
        model.attachments.onCloseViewer()
        assertNull(model.uiState.value.viewer)
        assertEquals(InlyAttachmentKind.PHOTO, rig.row(model, "a").attachment?.kind)
        assertEquals(InlyAttachmentState.Download, rig.row(model, "a").attachment?.state)
    }

    /** Голосовое во время разговора не играет и не пишется. */
    @Test
    fun voiceBlockedWhileAudioBusy() = runTest {
        rig.audioBusy = true
        rig.messages.mutableState.value = MessagesState(
            chats = mapOf(CHAT to listOf(rig.attachmentMessage("d", AttachmentKind.VOICE, localFile = "voice.m4a"))),
        )
        // Модель чата под тестом.
        val model = rig.model().also { collect(it) }

        model.voice.onPlay(rig.row(model, "d"))
        assertEquals(UiText.Res(R.string.chat_voice_busy), model.uiState.value.notice?.text)
        model.search.onDismissNotice()
        model.voice.onStart(micGranted = true)

        assertEquals(UiText.Res(R.string.chat_voice_busy), model.uiState.value.notice?.text)
        assertTrue(rig.recorder.calls.isEmpty())
        assertTrue(rig.player.calls.isEmpty())
    }

    /** Запись: без разрешения — просьба, с ним — запись пошла; отпустили — голосовое ушло; замок и отмена. */
    @Test
    fun voiceRecordingFlow() = runTest {
        // Модель чата под тестом.
        val model = rig.model().also { collect(it) }

        // Когда: микрофон нажат без разрешения.
        model.voice.onStart(micGranted = false)

        // Тогда: просьба спросить разрешение, запись не началась.
        assertEquals(ChatRequest.RecordPermission, model.uiState.value.request)
        assertTrue(rig.recorder.calls.isEmpty())
        model.search.onRequestHandled()

        // Когда: с разрешением — запись, затем замок и отправка.
        model.voice.onStart(micGranted = true)
        assertTrue(model.uiState.value.composer.voice?.isRecording == true)
        model.voice.onLock()
        assertTrue(model.uiState.value.composer.voice?.isLocked == true)
        model.voice.onFinish()

        // Тогда: голосовое ушло без подписи, замок снят.
        assertEquals(listOf("start", "stop"), rig.recorder.calls)
        // Отправленное вложение.
        val sent = rig.messages.sentAttachments.single()
        assertEquals(AttachmentKind.VOICE, sent.attachment.kind)
        assertEquals("", sent.caption)
        assertFalse(model.uiState.value.composer.voice?.isLocked == true)
    }

    /** Отмена записи и слишком короткая запись ничего не отправляют; короткая подсказывает «Удерживайте». */
    @Test
    fun cancelAndTooShortSendNothing() = runTest {
        // Модель чата под тестом.
        val model = rig.model().also { collect(it) }
        model.voice.onStart(micGranted = true)
        model.voice.onCancel()
        assertTrue(rig.messages.sentAttachments.isEmpty())

        rig.recorder.result = null
        model.voice.onStart(micGranted = true)
        model.voice.onFinish()

        assertTrue(rig.messages.sentAttachments.isEmpty())
        assertEquals(UiText.Res(R.string.chat_voice_record), model.uiState.value.notice?.text)
    }

    /** Отказ в разрешении микрофона — уведомление с кнопкой настроек. */
    @Test
    fun micDeniedOpensSettingsNotice() = runTest {
        // Модель чата под тестом.
        val model = rig.model().also { collect(it) }

        model.voice.onPermissionResult(granted = false)

        assertEquals(UiText.Res(R.string.chat_voice_micDenied), model.uiState.value.notice?.text)
        assertTrue(model.uiState.value.notice?.opensSettings == true)
    }

    /** Пересылка: лист показывает других контактов; текст уходит с «переслано», вложение — копией файла. */
    @Test
    fun forwardTextAndAttachment() = runTest {
        // Дано: текст и фото в чате; у фото файл на телефоне.
        val photoFile = rig.files.write(byteArrayOf(1, 2, 3), "jpg")
        rig.messages.mutableState.value = MessagesState(
            chats = mapOf(
                CHAT to listOf(
                    rig.incoming("m1", "Привет"),
                    rig.incoming("m2", "подпись").copy(
                        attachment = ChatAttachment(AttachmentKind.IMAGE, "image/jpeg", 3, localFile = photoFile),
                    ),
                ),
            ),
        )
        // Модель чата под тестом.
        val model = rig.model().also { collect(it) }

        // Когда: открыт лист для текста.
        model.dialogs.onAskForward(rig.row(model, "m1"))

        // Тогда: в листе только Боб.
        assertEquals(listOf(OTHER), model.uiState.value.forward?.rows?.map { it.id })

        // Когда: текст отправлен Бобу; затем — фото.
        model.dialogs.onForward(OTHER)
        model.dialogs.onAskForward(rig.row(model, "m2"))
        model.dialogs.onForward(OTHER)

        // Тогда: текст с «переслано»; вложение — копией файла (новое имя) с подписью.
        assertEquals(FakeMessagesService.SentText(OTHER, "Привет", null, true), rig.messages.sentTexts.single())
        // Отправленное вложение.
        val sent = rig.messages.sentAttachments.single()
        assertEquals(OTHER, sent.contactId)
        assertTrue(sent.forwarded)
        assertEquals("подпись", sent.caption)
        assertTrue(sent.attachment.localFile != photoFile && rig.files.totalSize() == 6L)
    }

    /** Подписка на состояние, чтобы оно собиралось. */
    private fun TestScope.collect(model: ChatViewModel) {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.uiState.collect {} }
    }
}
