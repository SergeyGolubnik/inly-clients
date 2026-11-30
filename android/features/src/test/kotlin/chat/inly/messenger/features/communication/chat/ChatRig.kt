/*
 * ChatRig.kt
 * Inly Android · Features · Тесты · Чат
 *
 * Что делает: собирает ViewModel чата для теста из фейков сервисов и даёт помощников: окружение, чужое и своё
 * сообщение, сообщение с вложением, строку ленты, подмену контакта.
 * Зачем: тесты чата делятся на два класса (предел размера в detekt), а фейков и помощников у них общий набор.
 * Связи: пользуются ChatViewModelTest и ChatMediaViewModelTest.
 */

package chat.inly.messenger.features.communication.chat

import chat.inly.messenger.features.communication.chat.model.ChatEntry
import chat.inly.messenger.features.communication.chat.model.ChatMessageRow
import chat.inly.messenger.models.communication.Contact
import chat.inly.messenger.models.messages.AttachmentKind
import chat.inly.messenger.models.messages.ChatAttachment
import chat.inly.messenger.models.messages.ChatMessage
import chat.inly.messenger.models.messages.MessagesTuning
import chat.inly.messenger.services.communication.CommunicationPrefs
import chat.inly.messenger.services.communication.CommunicationState
import chat.inly.messenger.services.messages.ChatServices
import chat.inly.messenger.services.testing.FakeAttachmentFiles
import chat.inly.messenger.services.testing.FakeAttachmentPreparer
import chat.inly.messenger.services.testing.FakeAvatarService
import chat.inly.messenger.services.testing.FakeChatPreferences
import chat.inly.messenger.services.testing.FakeCommunicationPreferences
import chat.inly.messenger.services.testing.FakeCommunicationService
import chat.inly.messenger.services.testing.FakeMessagesService
import chat.inly.messenger.services.testing.FakeVoicePlayer
import chat.inly.messenger.services.testing.FakeVoiceRecorder
import chat.inly.messenger.services.testing.FakeWallClock
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import java.time.ZoneOffset
import java.util.Locale

/** Чат под тестом над фейками. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class ChatRig {
    /** Контакты. */
    val communication = FakeCommunicationService()

    /** Метки контактов. */
    val preferences = FakeCommunicationPreferences()

    /** Папка вложений. */
    val files = FakeAttachmentFiles()

    /** Сообщения. */
    val messages = FakeMessagesService(files)

    /** Локальные данные чатов. */
    val chatPrefs = FakeChatPreferences()

    /** Подготовка вложений. */
    val preparer = FakeAttachmentPreparer()

    /** Запись голосовых. */
    val recorder = FakeVoiceRecorder()

    /** Проигрывание голосовых. */
    val player = FakeVoicePlayer()

    /** Звук занят. */
    var audioBusy = false

    /** Календарные часы теста. */
    val clock = FakeWallClock()

    init {
        communication.mutableState.value = CommunicationState(
            contacts = listOf(Contact(id = CHAT), Contact(id = OTHER)),
            isLoaded = true,
        )
        preferences.mutablePrefs.value =
            CommunicationPrefs(isLoaded = true, labels = mapOf(CHAT to "Аня", OTHER to "Боб"))
    }

    /** Модель чата CHAT над фейками. */
    fun model(env: ChatEnvironment = environment()): ChatViewModel = ChatViewModel(
        contactId = CHAT,
        deps = ChatDependencies(
            communication = communication,
            preferences = preferences,
            avatars = FakeAvatarService(),
            chat = ChatServices(messages, chatPrefs, preparer, recorder, player),
        ),
        env = env,
    )

    /** Окружение теста. */
    fun environment(maxChars: Int = MessagesTuning.FALLBACK_MAX_CHARS, messagesEnabled: Boolean = true) =
        ChatEnvironment(
            wallClock = clock,
            locale = { Locale.forLanguageTag("ru") },
            zone = { ZoneOffset.UTC },
            myLanguage = { "ru" },
            maxChars = { maxChars },
            messagesEnabled = { messagesEnabled },
            audioBusy = { audioBusy },
            io = UnconfinedTestDispatcher(),
        )

    /** Подменяет контакт CHAT. */
    fun setContact(contact: Contact) {
        communication.mutableState.value = communication.mutableState.value.copy(contacts = listOf(contact))
    }

    /** Строка сообщения [id] в ленте. */
    fun row(model: ChatViewModel, id: String): ChatMessageRow =
        model.uiState.value.entries.filterIsInstance<ChatEntry.Message>().first { it.row.id == id }.row

    /** Id сообщений в ленте. */
    fun messageIds(model: ChatViewModel): List<String> =
        model.uiState.value.entries.filterIsInstance<ChatEntry.Message>().map { it.row.id }

    /** Чужое сообщение. */
    fun incoming(id: String, text: String): ChatMessage =
        ChatMessage(
            id = id,
            clientId = null,
            contactId = CHAT,
            outgoing = false,
            text = text,
            createdAt = clock.seconds,
        )

    /** Своё отправленное сообщение. */
    fun outgoing(id: String, text: String): ChatMessage =
        ChatMessage(id = id, clientId = id, contactId = CHAT, outgoing = true, text = text, createdAt = clock.seconds)

    /** Чужое сообщение с вложением. */
    fun attachmentMessage(
        id: String,
        kind: AttachmentKind,
        localFile: String?,
        available: Boolean = false,
        mime: String = "image/jpeg",
    ): ChatMessage = incoming(id, "").copy(
        text = null,
        attachment = ChatAttachment(
            kind = kind,
            mime = mime,
            size = 10,
            localFile = localFile,
            serverId = "srv-$id",
            available = available,
        ),
    )

    /** Значения тестов. */
    companion object {
        /** Чат под тестом. */
        const val CHAT = "chat-1"

        /** Другой контакт. */
        const val OTHER = "chat-2"

        /** Предел файла в мегабайтах. */
        val MAX_MB: Int = (MessagesTuning.FALLBACK_ATTACHMENT_MAX_BYTES / BYTES_PER_MB).toInt()

        /** Байт в мегабайте. */
        const val BYTES_PER_MB = 1_048_576L

        /** Время гашения подсветки с запасом, мс. */
        const val HIGHLIGHT_FADE_MILLIS = 1_600L
    }
}
