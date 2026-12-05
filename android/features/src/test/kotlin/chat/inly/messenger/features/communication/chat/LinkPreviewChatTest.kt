/*
 * LinkPreviewChatTest.kt
 * Inly Android · Features · Тесты · Чат
 *
 * Что делает: проверяет превью ссылок в чате (C-0053, ADR-073): плашку над полем ввода после набора ссылки, отправку
 * с готовым превью (без картинки и с картинкой-вложением), крестик плашки, карточку в пузыре вместо фото и локальную
 * настройку «Превью ссылок».
 * Зачем: превью строит устройство, а не сервер; ошибка здесь — лишний запрос по ссылке, потерянная картинка превью или
 * отправленное сообщение без превью.
 * Связи: ChatRig с фейковым загрузчиком превью; ChatPrivacyViewModel экрана «Конфиденциальность в чатах».
 */

package chat.inly.messenger.features.communication.chat

import chat.inly.messenger.features.communication.chat.ChatRig.Companion.LINK
import chat.inly.messenger.features.communication.chat.ChatRig.Companion.SITE
import chat.inly.messenger.features.communication.settings.privacy.ChatPrivacyViewModel
import chat.inly.messenger.services.messages.MessagePrivacy
import chat.inly.messenger.services.messages.MessagePrivacyService
import chat.inly.messenger.services.messages.MessagesState
import chat.inly.messenger.services.testing.FakeChatPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Тесты превью ссылок в чате. */
@OptIn(ExperimentalCoroutinesApi::class)
class LinkPreviewChatTest {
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

    /** Набранная ссылка: сначала плашка загрузки с хостом, после паузы — заголовок из загруженного превью. */
    @Test
    fun typingLinkShowsPreviewBar() = runTest {
        // Модель чата с превью ссылок.
        val model = rig.model(linkPreviews = rig.linkPreviews()).also { collect(it) }

        // Когда: в поле набрана ссылка.
        model.composer.onTextChange("смотри $LINK")

        // Тогда: сразу видно, что превью загружается, и хост ссылки.
        assertTrue(model.uiState.value.linkPreviewBar?.loading == true)
        assertEquals(SITE, model.uiState.value.linkPreviewBar?.site)

        // Когда: пауза набора прошла и страница загружена.
        advanceTimeBy(700)

        // Тогда: плашка с заголовком страницы, ссылка загружалась один раз.
        assertEquals("Example Domain", model.uiState.value.linkPreviewBar?.title)
        assertFalse(model.uiState.value.linkPreviewBar?.loading ?: true)
        assertEquals(listOf(LINK), rig.linkLoader.loaded)
    }

    /** Отправка с готовым превью без картинки: превью уходит с текстом, плашка исчезает. */
    @Test
    fun sendTakesPreviewWithoutImage() = runTest {
        // Модель чата с превью ссылок.
        val model = rig.model(linkPreviews = rig.linkPreviews()).also { collect(it) }
        // Ссылка набрана и превью готово.
        model.composer.onTextChange("смотри $LINK")
        advanceTimeBy(700)

        // Когда: сообщение отправлено.
        model.composer.onSend()

        // Тогда: ушёл текст с превью без картинки, плашки больше нет.
        assertEquals(LINK, rig.messages.sentTexts.single().linkPreview?.url)
        assertFalse(rig.messages.sentTexts.single().linkPreview?.image ?: true)
        assertNull(model.uiState.value.linkPreviewBar)
    }

    /** Отправка с картинкой превью: картинка уходит вложением сообщения с подписью-текстом. */
    @Test
    fun sendTakesPreviewWithImageAsAttachment() = runTest {
        // Картинка страницы, которую отдаёт загрузчик.
        rig.linkLoader.image = byteArrayOf(1, 2, 3)
        // Модель чата с превью ссылок.
        val model = rig.model(linkPreviews = rig.linkPreviews()).also { collect(it) }
        // Ссылка набрана и превью с картинкой готово.
        model.composer.onTextChange("смотри $LINK")
        advanceTimeBy(700)

        // Когда: сообщение отправлено.
        model.composer.onSend()

        // Тогда: ушло вложение-картинка с подписью и превью с картинкой, отдельного текста нет.
        assertEquals("смотри $LINK", rig.messages.sentAttachments.single().caption)
        assertTrue(rig.messages.sentAttachments.single().linkPreview?.image == true)
        assertTrue(rig.messages.sentTexts.isEmpty())
    }

    /** Крестик плашки: превью этой ссылки больше не строится, сообщение уходит без превью. */
    @Test
    fun dismissRemovesBarAndPreview() = runTest {
        // Модель чата с превью ссылок.
        val model = rig.model(linkPreviews = rig.linkPreviews()).also { collect(it) }
        // Ссылка набрана и превью готово.
        model.composer.onTextChange("смотри $LINK")
        advanceTimeBy(700)
        assertNotNull(model.uiState.value.linkPreviewBar)

        // Когда: превью убрано крестиком, текст дописан.
        model.composer.onDismissLinkPreview()
        model.composer.onTextChange("смотри $LINK!")

        // Тогда: плашки нет и после правки текста, сообщение уходит без превью.
        assertNull(model.uiState.value.linkPreviewBar)
        model.composer.onSend()
        assertNull(rig.messages.sentTexts.single().linkPreview)
    }

    /** Строка пузыря: картинка превью — карточка превью, а не фото; у строки есть превью. */
    @Test
    fun linkImageIsCardNotPhoto() = runTest {
        // Сообщение со ссылкой, превью и его картинкой-вложением.
        rig.messages.mutableState.value = MessagesState(
            chats = mapOf(ChatRig.CHAT to listOf(rig.linkMessage("m1", "смотри $LINK", withImage = true))),
        )
        // Модель чата под тестом.
        val model = rig.model().also { collect(it) }

        // Строка ленты этого сообщения.
        val row = rig.row(model, "m1")

        // Тогда: карточка превью есть, фотографии-вложения нет, картинка ушла в карточку.
        assertEquals(LINK, row.linkPreview?.url)
        assertEquals("Example Domain", row.linkPreview?.title)
        assertNull(row.attachment)
        assertNotNull(row.linkImage)
    }

    /** Настройка «Превью ссылок»: выключается на телефоне, на сервер не уходит. */
    @Test
    fun privacySwitchSavesLocally() = runTest {
        // Локальные данные чатов и сервер приватности под тестом.
        val prefs = FakeChatPreferences()
        val viewModel = ChatPrivacyViewModel(NoPrivacy(), prefs)

        // Когда: переключатель «Превью ссылок» выключен.
        viewModel.onLinkPreviews(false)

        // Тогда: настройка сохранена на телефоне и видна на экране.
        assertFalse(prefs.prefs.value.linkPreviews)
        assertFalse(viewModel.uiState.value.linkPreviews)
    }

    /** Подписка на состояние, чтобы оно собиралось. */
    private fun TestScope.collect(model: ChatViewModel) {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.uiState.collect {} }
    }

    /** Сервер приватности, который ничего не меняет: проверяется только локальная настройка. */
    private class NoPrivacy : MessagePrivacyService {
        /** Значения приватности по умолчанию. */
        override suspend fun load(): MessagePrivacy = MessagePrivacy()

        /** Изменение ничего не меняет. */
        override suspend fun update(readReceipts: Boolean?, lastSeen: Boolean?): MessagePrivacy = MessagePrivacy()
    }
}
