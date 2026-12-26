/*
 * ChatStickersTest.kt
 * Inly Android · Features · Тесты · Чат
 *
 * Что делает: проверяет стикеры (C-0072): отправка уходит в sendSticker ответом на выбранное сообщение и сбрасывает
 * ответ, лист закрывается, стикер попадает в «недавние»; без хранилища и в правке кнопки нет; пересылка отправляет
 * ссылку на набор; у строки стикера нет «Изменить» и «Копировать».
 * Зачем: стикер — ссылка в содержимом (ADR-079), и ошибка в правах или в ответе видна собеседнику сразу.
 * Связи: ChatViewModel, ChatStickers, ChatRowBuilder; фейки — ChatRig, FakeMessagesService, FakeStickerStore.
 */

package chat.inly.messenger.features.communication.chat

import chat.inly.messenger.models.messages.ChatSticker
import chat.inly.messenger.services.messages.ChatServices
import chat.inly.messenger.services.messages.MessagesState
import chat.inly.messenger.services.stickers.StickerPack
import chat.inly.messenger.services.stickers.StickerStore
import chat.inly.messenger.services.testing.FakeAvatarService
import chat.inly.messenger.services.testing.FakeStickerStore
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Тесты стикеров чата. */
@OptIn(ExperimentalCoroutinesApi::class)
class ChatStickersTest {
    /** Чат под тестом: сообщения, контакты и метки из фейков. */
    private val rig = ChatRig()

    /** Наборы стикеров в памяти: базовый набор с двумя стикерами. */
    private val store = FakeStickerStore().also { fake ->
        fake.mutablePacks.value = listOf(
            StickerPack(id = PACK, v = 1, title = mapOf("ru" to "Inly"), cover = WAVE, stickers = listOf(WAVE, HUG)),
        )
    }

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

    /** (а) Стикер уходит ответом на выбранное сообщение, ответ сбрасывается, лист закрывается. */
    @Test
    fun sendStickerWithReplyClosesSheetAndUsesSticker() = runTest {
        // Дано: чужое сообщение и открытый лист стикеров.
        rig.messages.mutableState.value = MessagesState(
            chats = mapOf(ChatRig.CHAT to listOf(rig.incoming("m1", "Привет"))),
        )
        // Модель чата под тестом.
        val model = model().also { collect(it) }
        model.composer.onReply(row(model, "m1"))
        model.stickers.onStickerOpen()
        assertTrue(model.uiState.value.stickers.sheet)
        assertTrue(model.uiState.value.canSticker)

        // Когда: стикер выбран.
        model.stickers.onStickerSend(WAVE)

        // Тогда: отправка ушла ответом на m1, лист закрыт, ответ сброшен, стикер в «недавних».
        assertEquals(
            listOf("sendSticker:$PACK/${WAVE.id}:${ChatRig.CHAT}:m1:false"),
            rig.messages.calls.filter { it.startsWith("sendSticker") },
        )
        assertFalse(model.uiState.value.stickers.sheet)
        assertNull(model.uiState.value.composer.accessoryTitle)
        assertEquals(listOf(WAVE), store.usedStickers)
        assertEquals(listOf(WAVE), model.uiState.value.stickers.recent)
    }

    /** (б) Пересылка стикера отправляет ссылку на набор с пометкой «Переслано». */
    @Test
    fun forwardSendsStickerLink() = runTest {
        // Дано: сообщение со стикером.
        rig.messages.mutableState.value = MessagesState(
            chats = mapOf(ChatRig.CHAT to listOf(rig.incoming("m1", WAVE.emoji).copy(sticker = WAVE))),
        )
        // Модель чата под тестом.
        val model = model().also { collect(it) }

        // Когда: сообщение пересылается другому контакту.
        model.dialogs.onAskForward(row(model, "m1"))
        model.dialogs.onForward(ChatRig.OTHER)

        // Тогда: ушла ссылка на набор, файл стикера не перезаливается.
        assertEquals(
            listOf("sendSticker:$PACK/${WAVE.id}:${ChatRig.OTHER}:null:true"),
            rig.messages.calls.filter { it.startsWith("sendSticker") },
        )
    }

    /** (в) Без хранилища стикеров кнопки и листа нет. */
    @Test
    fun withoutStoreThereIsNoButton() = runTest {
        // Дано: сборка без хранилища стикеров.
        rig.messages.mutableState.value = MessagesState(
            chats = mapOf(ChatRig.CHAT to listOf(rig.incoming("m1", "Привет"))),
        )
        // Модель чата под тестом.
        val model = model(stickers = null).also { collect(it) }

        // Когда: кнопка нажата (сборка без хранилища её не рисует).
        model.stickers.onStickerOpen()

        // Тогда: листа нет, кнопки нет, отправлять нечего.
        assertFalse(model.uiState.value.stickers.sheet)
        assertFalse(model.uiState.value.canSticker)
        assertTrue(rig.messages.calls.none { it.startsWith("sendSticker") })
    }

    /** (г) В режиме правки сообщения кнопки стикеров нет и лист не открывается. */
    @Test
    fun editingHidesStickerButton() = runTest {
        // Дано: своё отправленное сообщение, которое правят.
        rig.messages.mutableState.value = MessagesState(
            chats = mapOf(ChatRig.CHAT to listOf(rig.outgoing("s1", "Привет"))),
        )
        // Модель чата под тестом.
        val model = model().also { collect(it) }
        assertTrue(model.uiState.value.canSticker)

        // Когда: открыта правка сообщения.
        model.composer.onEdit(row(model, "s1"))

        // Тогда: кнопки нет, лист не открывается.
        assertFalse(model.uiState.value.canSticker)
        model.stickers.onStickerOpen()
        assertFalse(model.uiState.value.stickers.sheet)
    }

    /** (д) У строки стикера нет «Изменить» и «Копировать», стикер и остальные права — есть. */
    @Test
    fun stickerRowHasNoEditAndNoCopy() = runTest {
        // Дано: своё сообщение со стикером и обычное чужое сообщение.
        rig.messages.mutableState.value = MessagesState(
            chats = mapOf(
                ChatRig.CHAT to listOf(
                    rig.outgoing("s1", WAVE.emoji).copy(sticker = WAVE),
                    rig.incoming("m1", "Привет"),
                ),
            ),
        )
        // Модель чата под тестом.
        val model = model().also { collect(it) }

        // Тогда: стикер в строке, правки и копирования нет, ответ и реакции есть.
        val stickerRow = row(model, "s1")
        assertNotNull(stickerRow.sticker)
        assertFalse(stickerRow.canEdit)
        assertNull(stickerRow.copyText)
        assertTrue(stickerRow.canReply)
        assertTrue(stickerRow.canReact)
        // Обычный текст копируется, как раньше.
        assertEquals("Привет", row(model, "m1").copyText)
    }

    /** (е) Свой стикер уходит картинкой с эмодзи и ответом, а не ссылкой на набор (C-0126). */
    @Test
    fun ownStickerGoesAsAttachment() = runTest {
        rig.messages.mutableState.value = MessagesState(
            chats = mapOf(ChatRig.CHAT to listOf(rig.incoming("m1", "Привет"))),
        )
        val own = checkNotNull(store.addOwn(PNG, "😎"))
        val model = model().also { collect(it) }
        model.composer.onReply(row(model, "m1"))
        model.stickers.onStickerSend(own)

        val sent = rig.messages.sentAttachments.single()
        assertEquals("😎", sent.attachment.stickerEmoji)
        assertEquals("image/png", sent.attachment.mime)
        assertEquals("m1", sent.replyTo)
        assertTrue(rig.messages.calls.none { it.startsWith("sendSticker") })
        assertEquals(listOf(own), store.usedStickers)
    }

    /** (ж) Новый стикер виден в «Моих», убранный пропадает; отказ хранилища — уведомление. */
    @Test
    fun ownStickersAreAddedAndRemoved() = runTest {
        val model = model().also { collect(it) }
        model.stickers.onOwnAdd(PNG, "😎")
        val own = model.uiState.value.stickers.own.single()
        assertEquals("😎", own.emoji)
        model.stickers.onOwnRemove(own)
        assertTrue(model.uiState.value.stickers.own.isEmpty())
        store.acceptsOwn = false
        model.stickers.onOwnAdd(PNG, "😎")
        assertNotNull(model.uiState.value.notice)
    }

    /** Чат над фейками; [stickers] — хранилище стикеров или сборка без него. */
    private fun model(stickers: StickerStore? = store): ChatViewModel = ChatViewModel(
        contactId = ChatRig.CHAT,
        deps = ChatDependencies(
            communication = rig.communication,
            preferences = rig.preferences,
            avatars = FakeAvatarService(),
            chat = ChatServices(
                messages = rig.messages,
                preferences = rig.chatPrefs,
                preparer = rig.preparer,
                recorder = rig.recorder,
                player = rig.player,
            ),
            stickers = stickers,
        ),
        env = rig.environment(),
    )

    /** Подписка на состояние чата: без неё `stateIn` не собирает ленту. */
    private fun TestScope.collect(model: ChatViewModel) {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.uiState.collect {} }
    }

    /** Строка ленты сообщения [id]. */
    private fun row(model: ChatViewModel, id: String) = rig.row(model, id)

    /** Значения тестов. */
    private companion object {
        /** Базовый набор стикеров. */
        const val PACK = "inly"

        /** Стикер набора: приветствие. */
        val WAVE = ChatSticker(PACK, "wave", "👋")

        /** Второй стикер набора. */
        val HUG = ChatSticker(PACK, "hug", "🤗")

        /** Заголовок PNG 512×512: хранилищу больше не нужно. */
        val PNG = ByteArray(64).also { b ->
            byteArrayOf(-119, 80, 78, 71, 13, 10, 26, 10, 0, 0, 0, 13, 73, 72, 68, 82).copyInto(b)
            b[18] = 2
            b[22] = 2
        }
    }
}
