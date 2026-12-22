/*
 * ChatPreviewServices.kt
 * Inly Android · Features · Общение · Превью
 *
 * Что делает: заглушки сервисов сообщений для превью ChatScreen: сообщения, настройки чата, подготовка вложений,
 * запись и проигрывание голосовых; ничего не делают и не ходят в сеть.
 * Зачем: превью экрана чата собирает настоящий ChatViewModel без устройства и сервера.
 * Связи: пользуются превью ChatScreen; в боевом коде не используется (правило R6).
 */

package chat.inly.messenger.features.communication.preview

import chat.inly.messenger.features.communication.chat.ChatDependencies
import chat.inly.messenger.features.communication.chat.ChatViewModel
import chat.inly.messenger.models.messages.AutoDownloadPolicy
import chat.inly.messenger.models.messages.ChatAttachment
import chat.inly.messenger.models.messages.ChatMention
import chat.inly.messenger.models.messages.LinkPreview
import chat.inly.messenger.services.messages.AttachmentFiles
import chat.inly.messenger.services.messages.AttachmentPreparer
import chat.inly.messenger.services.messages.ChatPreferences
import chat.inly.messenger.services.messages.ChatPrefs
import chat.inly.messenger.services.messages.ChatServices
import chat.inly.messenger.services.messages.MessageFailure
import chat.inly.messenger.services.messages.MessagesService
import chat.inly.messenger.services.messages.MessagesState
import chat.inly.messenger.services.messages.PrepareFailure
import chat.inly.messenger.services.messages.PrepareOutcome
import chat.inly.messenger.services.messages.voice.VoicePlayback
import chat.inly.messenger.services.messages.voice.VoicePlayer
import chat.inly.messenger.services.messages.voice.VoiceRecord
import chat.inly.messenger.services.messages.voice.VoiceRecorder
import chat.inly.messenger.services.messages.voice.VoiceRecordingState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.io.InputStream

/** Заглушки сервисов чата для превью. */
internal object ChatPreviewServices {
    /** Размер файлов вложений в превью «Данные и хранилище», байт (12,5 МБ). */
    const val PREVIEW_FILES_SIZE: Long = 13_107_200L

    /** Сервисы сообщений на заглушках: для превью списка «Чатов» и чата. */
    val services: ChatServices get() = ChatServices(messages, chatPrefs, preparer, recorder, player)

    /** ViewModel чата с контактом «c1» на заглушках. */
    fun chatViewModel(): ChatViewModel = ChatViewModel(
        contactId = "c1",
        deps = ChatDependencies(
            communication = CommunicationPreviewData.service,
            preferences = CommunicationPreviewData.preferences,
            avatars = CommunicationPreviewData.avatars,
            chat = services,
        ),
    )

    /** Файлы вложений: ничего не хранят. */
    private val files = object : AttachmentFiles {
        override fun save(input: InputStream, extension: String, fileName: String?): String = ""

        override fun write(bytes: ByteArray, extension: String, fileName: String?): String = ""

        override fun file(name: String): File = File(name)

        override fun remove(name: String) = Unit

        override fun duplicate(name: String): String? = null

        override fun totalSize(): Long = 0L

        override fun removeAll() = Unit
    }

    /** Сообщения: пусто, всё принимается. */
    @Suppress("TooManyFunctions") // заглушка закрывает все семь интерфейсов сообщений разом
    private val messages: MessagesService = object : MessagesService {
        override val state: StateFlow<MessagesState> = MutableStateFlow(MessagesState())

        override val files: AttachmentFiles = ChatPreviewServices.files

        override fun activate() = Unit

        override fun deactivate() = Unit

        override suspend fun sync() = Unit

        override fun openChat(contactId: String?) = Unit

        override fun userTyped(contactId: String) = Unit

        override fun clearChat(contactId: String) = Unit

        override fun keepOnly(contactIds: Set<String>) = Unit

        override suspend fun eraseAll() = Unit

        override fun localFilesSize(): Long = PREVIEW_FILES_SIZE

        override fun forgetLocalFiles() = Unit

        override suspend fun send(
            text: String,
            contactId: String,
            replyTo: String?,
            forwarded: Boolean,
            mentions: List<ChatMention>,
            linkPreview: LinkPreview?,
        ): MessageFailure? = null

        override suspend fun sendAttachment(
            attachment: ChatAttachment,
            caption: String,
            contactId: String,
            replyTo: String?,
            forwarded: Boolean,
            linkPreview: LinkPreview?,
        ): MessageFailure? = null

        override suspend fun retry(messageId: String, contactId: String): MessageFailure? = null

        override suspend fun edit(messageId: String, contactId: String, text: String): MessageFailure? = null

        override fun deleteForMe(messageId: String, contactId: String) = Unit

        override suspend fun deleteForEveryone(messageId: String, contactId: String): MessageFailure? = null

        override suspend fun react(messageId: String, contactId: String, emoji: String) = Unit

        override suspend fun pin(messageId: String, contactId: String, pinned: Boolean) = Unit

        override suspend fun unpinAll(contactId: String) = Unit

        override suspend fun download(messageId: String, contactId: String) = Unit
    }

    /** Настройки чата: пусты, ничего не запоминают. */
    private val chatPrefs: ChatPreferences = object : ChatPreferences {
        override val prefs: StateFlow<ChatPrefs> = MutableStateFlow(ChatPrefs(isLoaded = true))

        override fun setDraft(contactId: String, text: String) = Unit

        override fun setPinnedMessage(contactId: String, messageId: String, pinned: Boolean) = Unit

        override fun clearPinnedMessages(contactId: String) = Unit

        override fun setPinnedChat(contactId: String, pinned: Boolean): Boolean = true

        override fun setArchivedChat(contactId: String, archived: Boolean) = Unit

        override fun setSimpleMode(enabled: Boolean) = Unit

        override fun setFavorite(contactId: String, favorite: Boolean) = Unit

        override fun setAutoDownload(policy: AutoDownloadPolicy) = Unit
        override fun setLinkPreviews(on: Boolean) = Unit

        override fun forget(contactId: String) = Unit
    }

    /** Подготовка вложений: всегда отказ. */
    private val preparer: AttachmentPreparer = object : AttachmentPreparer {
        override suspend fun photo(source: String, hd: Boolean): PrepareOutcome = failed

        override suspend fun video(source: String, hd: Boolean): PrepareOutcome = failed

        override suspend fun document(source: String): PrepareOutcome = failed

        override suspend fun voice(recording: File, durationMs: Int): PrepareOutcome = failed
    }

    /** Отказ подготовки. */
    private val failed = PrepareOutcome.Failed(PrepareFailure.UNREADABLE)

    /** Запись голосовых: не идёт. */
    private val recorder: VoiceRecorder = object : VoiceRecorder {
        override val state: StateFlow<VoiceRecordingState> = MutableStateFlow(VoiceRecordingState())

        override fun start(): Boolean = false

        override fun stop(): VoiceRecord? = null

        override fun cancel() = Unit
    }

    /** Проигрывание голосовых: молчит. */
    private val player: VoicePlayer = object : VoicePlayer {
        override val state: StateFlow<VoicePlayback> = MutableStateFlow(VoicePlayback())

        override fun toggle(messageId: String, file: File) = Unit

        override fun seek(positionMs: Int) = Unit

        override fun cycleSpeed() = Unit

        override fun stop() = Unit
    }
}
