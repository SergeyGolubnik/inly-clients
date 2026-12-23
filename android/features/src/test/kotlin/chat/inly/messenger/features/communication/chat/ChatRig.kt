/*
 * ChatRig.kt
 * Inly Android · Features · Тесты · Чат
 *
 * Что делает: собирает ViewModel чата для теста из фейков сервисов и даёт помощников: окружение, чужое и своё
 * сообщение, сообщение с вложением, строку ленты, подмену контакта; превью ссылок — загрузчик и черновики (C-0053).
 * Зачем: тесты чата делятся на два класса (предел размера в detekt), а фейков и помощников у них общий набор.
 * Связи: пользуются ChatViewModelTest, ChatMediaViewModelTest и LinkPreviewChatTest.
 */

package chat.inly.messenger.features.communication.chat

import chat.inly.messenger.features.communication.chat.model.ChatEntry
import chat.inly.messenger.features.communication.chat.model.ChatMessageRow
import chat.inly.messenger.models.communication.Contact
import chat.inly.messenger.models.messages.AttachmentKind
import chat.inly.messenger.models.messages.ChatAttachment
import chat.inly.messenger.models.messages.ChatMessage
import chat.inly.messenger.models.messages.LinkPreview
import chat.inly.messenger.models.messages.MessagesTuning
import chat.inly.messenger.services.communication.CommunicationPrefs
import chat.inly.messenger.services.communication.CommunicationState
import chat.inly.messenger.services.linkpreview.LinkPreviewDrafts
import chat.inly.messenger.services.linkpreview.LinkPreviewLoader
import chat.inly.messenger.services.linkpreview.LoadedLinkPreview
import chat.inly.messenger.services.location.LiveLocationService
import chat.inly.messenger.services.messages.AttachmentPreparer
import chat.inly.messenger.services.messages.ChatServices
import chat.inly.messenger.services.messages.PrepareOutcome
import chat.inly.messenger.services.messages.videonote.VideoNoteRecorder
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

    /** Загрузчик превью ссылок: отдаёт заданные поля и помнит, что грузили (C-0053). */
    val linkLoader = LinkLoader()

    init {
        communication.mutableState.value = CommunicationState(
            contacts = listOf(Contact(id = CHAT), Contact(id = OTHER)),
            isLoaded = true,
        )
        preferences.mutablePrefs.value =
            CommunicationPrefs(isLoaded = true, labels = mapOf(CHAT to "Аня", OTHER to "Боб"))
    }

    /** Черновики превью ссылок чата: загрузчик теста и подготовка картинки-вложения (C-0053). */
    fun linkPreviews(): LinkPreviewDrafts = LinkPreviewDrafts(linkLoader, LinkPreparer(preparer), chatPrefs)

    /**
     * Модель чата CHAT над фейками; [linkPreviews] — превью ссылок, без него плашки нет; [videoNotes] — запись
     * кружков (C-0054), без неё кнопка записи остаётся голосовым; [location] — геопозиция (C-0118).
     */
    fun model(
        env: ChatEnvironment = environment(),
        linkPreviews: LinkPreviewDrafts? = null,
        videoNotes: VideoNoteRecorder? = null,
        location: LiveLocationService? = null,
    ): ChatViewModel = ChatViewModel(
        contactId = CHAT,
        deps = ChatDependencies(
            communication = communication,
            preferences = preferences,
            avatars = FakeAvatarService(),
            chat = ChatServices(
                messages,
                chatPrefs,
                preparer,
                recorder,
                player,
                linkPreviews = linkPreviews,
                videoNotes = videoNotes,
                location = location,
            ),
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

    /** Чужое сообщение [text] со ссылкой, превью и, если [withImage], его картинкой-вложением (C-0053). */
    fun linkMessage(id: String, text: String, withImage: Boolean = false): ChatMessage = incoming(id, text).copy(
        linkPreview = LinkPreview(
            LINK,
            title = "Example Domain",
            description = "Описание",
            site = SITE,
            image = withImage,
        ),
        attachment = if (withImage) {
            ChatAttachment(
                kind = AttachmentKind.IMAGE,
                mime = "image/jpeg",
                size = 1_024,
                localFile = LINK_IMAGE,
                serverId = "srv-$id",
                available = true,
            )
        } else {
            null
        },
    )

    /** Загрузчик превью ссылок в памяти: поля задаёт тест. */
    class LinkLoader : LinkPreviewLoader {
        /** Заголовок страницы. */
        var title: String? = "Example Domain"

        /** Описание страницы. */
        var description: String? = "Описание"

        /** Сайт. */
        var site: String? = SITE

        /** Картинка страницы, байт; `null` — без картинки. */
        var image: ByteArray? = null

        /** Ссылки, которые загружали. */
        val loaded: MutableList<String> = mutableListOf()

        /** Превью ссылки [url]; страница без заголовка и описания — `null` (как настоящая загрузка). */
        override suspend fun load(url: String): LoadedLinkPreview? {
            loaded += url
            if (title == null && description == null) return null
            return LoadedLinkPreview(LinkPreview(url, title, description, site), image)
        }
    }

    /**
     * Подготовка вложений, у которой картинка превью ссылки всегда готова: файл лежит в папке вложений.
     *
     * @param base боевая подготовка вложений теста: картинка превью — единственное отличие.
     */
    class LinkPreparer(base: AttachmentPreparer) : AttachmentPreparer by base {
        /** Картинка превью [image]: готовое вложение-фото. */
        override suspend fun linkImage(image: ByteArray): PrepareOutcome = PrepareOutcome.Ready(
            ChatAttachment(AttachmentKind.IMAGE, "image/jpeg", image.size.toLong(), localFile = LINK_IMAGE),
        )
    }

    /** Значения тестов. */
    companion object {
        /** Чат под тестом. */
        const val CHAT = "chat-1"

        /** Другой контакт. */
        const val OTHER = "chat-2"

        /** Ссылка теста. */
        const val LINK = "https://example.org/a"

        /** Сайт ссылки теста. */
        const val SITE = "example.org"

        /** Имя файла картинки превью в папке вложений. */
        const val LINK_IMAGE = "link-image.jpg"

        /** Предел файла в мегабайтах. */
        val MAX_MB: Int = (MessagesTuning.FALLBACK_ATTACHMENT_MAX_BYTES / BYTES_PER_MB).toInt()

        /** Байт в мегабайте. */
        const val BYTES_PER_MB = 1_048_576L

        /** Время гашения подсветки с запасом, мс. */
        const val HIGHLIGHT_FADE_MILLIS = 1_600L
    }
}
