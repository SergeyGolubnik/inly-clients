/*
 * StoredChatPreferences.kt
 * Inly Android · Services · Сообщения
 *
 * Что делает: хранит локальные данные чатов в DataStore: словари — JSON-строками, правила автозагрузки — словами.
 * Зачем: те же настройки приложения, что у остальных сервисов; черновик пишется не на каждую букву, а когда экран
 * чата закрывается или сообщение уходит (это решает вызывающий).
 * Связи: реализует ChatPreferences; ключи — StorageKeys.Messages.
 */

package chat.inly.messenger.services.messages

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import chat.inly.messenger.core.constants.StorageKeys
import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.models.messages.AutoDownloadPolicy
import chat.inly.messenger.models.messages.AutoDownloadRule
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.io.IOException

/**
 * Локальные данные чатов в DataStore.
 *
 * @property store хранилище настроек.
 * @property scope область приложения.
 * @property io диспетчер ввода-вывода.
 */
internal class StoredChatPreferences(
    private val store: DataStore<Preferences>,
    private val scope: CoroutineScope,
    private val io: CoroutineDispatcher,
) : ChatPreferences {
    /** Текущие данные. */
    private val _prefs = MutableStateFlow(ChatPrefs())

    /** Текущие данные только для чтения. */
    override val prefs: StateFlow<ChatPrefs> = _prefs.asStateFlow()

    init {
        // Чтение с диска — один раз при старте; до него поток отдаёт пустые данные с isLoaded = false.
        scope.launch(io) {
            // Записи настроек или пустые при ошибке диска.
            val stored = store.data.catch { error ->
                if (error !is IOException) throw error
                emit(emptyPreferences())
            }.first()
            _prefs.update { current ->
                current.copy(
                    isLoaded = true,
                    // Данные чатов, записанные до чтения, не теряются: словари дополняются сохранёнными.
                    drafts = decode(stored[DRAFTS], STRING_MAP).orEmpty() + current.drafts,
                    pinnedMessages = storedPins(stored) + current.pinnedMessages,
                    pinnedChats = decode(stored[PINNED_CHATS], STRING_LIST) ?: current.pinnedChats,
                    archivedChats = decode(stored[ARCHIVED_CHATS], STRING_LIST).orEmpty().toSet() +
                        current.archivedChats,
                    autoDownload = AutoDownloadPolicy(
                        photos = AutoDownloadRule.fromWire(stored[AUTO_PHOTOS], AutoDownloadRule.ALWAYS),
                        videos = AutoDownloadRule.fromWire(stored[AUTO_VIDEOS], AutoDownloadRule.WIFI),
                        documents = AutoDownloadRule.fromWire(stored[AUTO_DOCUMENTS], AutoDownloadRule.WIFI),
                    ),
                    linkPreviews = stored[LINK_PREVIEWS] ?: current.linkPreviews,
                    videoNoteMode = stored[VIDEO_NOTE_MODE] ?: current.videoNoteMode,
                )
            }
        }
    }

    /** Черновик: пустой убирает запись. */
    override fun setDraft(contactId: String, text: String) {
        // Черновики после изменения.
        val drafts = _prefs.updateAndGet { current ->
            current.copy(
                drafts = if (text.isBlank()) current.drafts - contactId else current.drafts + (contactId to text),
            )
        }.drafts
        persist { it[DRAFTS] = Json.encodeToString(STRING_MAP, drafts) }
    }

    /** Закреп сообщения чата: добавляет в конец списка или убирает; без изменений — без записи. */
    override fun setPinnedMessage(contactId: String, messageId: String, pinned: Boolean) {
        // Закрепы до и после изменения.
        val before = _prefs.value.pinnedMessages
        val after = _prefs.updateAndGet { current ->
            current.copy(pinnedMessages = current.pinnedMessages.withPin(contactId, messageId, pinned))
        }.pinnedMessages
        if (after != before) persistPins(after)
    }

    /** Все закрепы сообщений чата. */
    override fun clearPinnedMessages(contactId: String) {
        // Закрепы после очистки.
        val pins = _prefs.updateAndGet { it.copy(pinnedMessages = it.pinnedMessages - contactId) }.pinnedMessages
        persistPins(pins)
    }

    /** Закрепы с диска: новый список; нет его — перенос старого одиночного закрепа (до C-0056). */
    private fun storedPins(stored: Preferences): Map<String, List<String>> =
        decode(stored[PINNED_MESSAGE_LISTS], STRING_LIST_MAP)
            ?: decode(stored[PINNED_MESSAGES], STRING_MAP).orEmpty().mapValues { listOf(it.value) }

    /** Пишет закрепы сообщений; старый одиночный ключ убирается. */
    private fun persistPins(pins: Map<String, List<String>>) {
        persist {
            it[PINNED_MESSAGE_LISTS] = Json.encodeToString(STRING_LIST_MAP, pins)
            it.remove(PINNED_MESSAGES)
        }
    }

    /** Закреп чата в списке; сверх предела — отказ. */
    override fun setPinnedChat(contactId: String, pinned: Boolean): Boolean {
        // Принят ли закреп.
        var accepted = true
        // Закрепы после изменения.
        val chats = _prefs.updateAndGet { current ->
            when {
                !pinned -> current.copy(pinnedChats = current.pinnedChats - contactId)
                contactId in current.pinnedChats -> current
                current.pinnedChats.size >= ChatPreferences.PINNED_CHATS_LIMIT -> {
                    accepted = false
                    current
                }
                else -> current.copy(pinnedChats = current.pinnedChats + contactId)
            }
        }.pinnedChats
        if (accepted) persist { it[PINNED_CHATS] = Json.encodeToString(STRING_LIST, chats) }
        return accepted
    }

    /** Архив чата: в архиве чат не закреплён. */
    override fun setArchivedChat(contactId: String, archived: Boolean) {
        // Архив и закрепы после изменения.
        val current = _prefs.updateAndGet { prefs ->
            if (archived) {
                prefs.copy(archivedChats = prefs.archivedChats + contactId, pinnedChats = prefs.pinnedChats - contactId)
            } else {
                prefs.copy(archivedChats = prefs.archivedChats - contactId)
            }
        }
        persist {
            it[ARCHIVED_CHATS] = Json.encodeToString(STRING_LIST, current.archivedChats.sorted())
            it[PINNED_CHATS] = Json.encodeToString(STRING_LIST, current.pinnedChats)
        }
    }

    /** Правила автозагрузки. */
    override fun setAutoDownload(policy: AutoDownloadPolicy) {
        _prefs.update { it.copy(autoDownload = policy) }
        persist {
            it[AUTO_PHOTOS] = policy.photos.wire
            it[AUTO_VIDEOS] = policy.videos.wire
            it[AUTO_DOCUMENTS] = policy.documents.wire
        }
    }

    /** Превью ссылок. */
    override fun setLinkPreviews(on: Boolean) {
        _prefs.update { it.copy(linkPreviews = on) }
        persist { it[LINK_PREVIEWS] = on }
    }

    /** Режим кнопки записи. */
    override fun setVideoNoteMode(on: Boolean) {
        _prefs.update { it.copy(videoNoteMode = on) }
        persist { it[VIDEO_NOTE_MODE] = on }
    }

    /** Убирает данные чата. */
    override fun forget(contactId: String) {
        // Данные после очистки.
        val current = _prefs.updateAndGet { prefs ->
            prefs.copy(
                drafts = prefs.drafts - contactId,
                pinnedMessages = prefs.pinnedMessages - contactId,
                pinnedChats = prefs.pinnedChats - contactId,
                archivedChats = prefs.archivedChats - contactId,
            )
        }
        persist {
            it[ARCHIVED_CHATS] = Json.encodeToString(STRING_LIST, current.archivedChats.sorted())
            it[DRAFTS] = Json.encodeToString(STRING_MAP, current.drafts)
            it[PINNED_MESSAGE_LISTS] = Json.encodeToString(STRING_LIST_MAP, current.pinnedMessages)
            it.remove(PINNED_MESSAGES)
            it[PINNED_CHATS] = Json.encodeToString(STRING_LIST, current.pinnedChats)
        }
    }

    /** Разбор JSON из хранилища; повреждённая запись — `null`. */
    private fun <T> decode(json: String?, serializer: KSerializer<T>): T? =
        json?.let {
            try {
                Json.decodeFromString(serializer, it)
            } catch (_: SerializationException) {
                AppLog.note("сообщения: локальные данные чатов не прочитаны")
                null
            }
        }

    /** Пишет изменение [edit] на диск в фоне. */
    private fun persist(edit: (MutablePreferences) -> Unit) {
        scope.launch(io) {
            try {
                store.edit { preferences -> edit(preferences) }
            } catch (error: IOException) {
                AppLog.note("сообщения: запись не удалась (${error.javaClass.simpleName})")
            }
        }
    }

    /** Ключи записей и сериализаторы. */
    private companion object {
        /** Черновики JSON. */
        val DRAFTS = stringPreferencesKey(StorageKeys.Messages.DRAFTS)

        /** Закреплённое сообщение до C-0056 JSON (перенос). */
        val PINNED_MESSAGES = stringPreferencesKey(StorageKeys.Messages.PINNED_MESSAGES)

        /** Закреплённые сообщения JSON. */
        val PINNED_MESSAGE_LISTS = stringPreferencesKey(StorageKeys.Messages.PINNED_MESSAGE_LISTS)

        /** Закреплённые чаты JSON. */
        val PINNED_CHATS = stringPreferencesKey(StorageKeys.Messages.PINNED_CHATS)

        /** Чаты в архиве JSON. */
        val ARCHIVED_CHATS = stringPreferencesKey(StorageKeys.Messages.ARCHIVED_CHATS)

        /** Автозагрузка фото. */
        val AUTO_PHOTOS = stringPreferencesKey(StorageKeys.Messages.AUTO_PHOTOS)

        /** Автозагрузка видео. */
        val AUTO_VIDEOS = stringPreferencesKey(StorageKeys.Messages.AUTO_VIDEOS)

        /** Автозагрузка документов. */
        val AUTO_DOCUMENTS = stringPreferencesKey(StorageKeys.Messages.AUTO_DOCUMENTS)

        /** Превью ссылок. */
        val LINK_PREVIEWS = booleanPreferencesKey(StorageKeys.Messages.LINK_PREVIEWS)

        /** Режим кнопки записи. */
        val VIDEO_NOTE_MODE = booleanPreferencesKey(StorageKeys.Messages.VIDEO_NOTE_MODE)

        /** Словарь строк. */
        val STRING_MAP = MapSerializer(String.serializer(), String.serializer())

        /** Список строк. */
        val STRING_LIST = ListSerializer(String.serializer())

        /** Словарь строка → список строк. */
        val STRING_LIST_MAP = MapSerializer(String.serializer(), ListSerializer(String.serializer()))
    }
}
