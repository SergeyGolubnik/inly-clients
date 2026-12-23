/*
 * FakeChatPreferences.kt
 * Inly Android · Services · Тестовые фейки
 *
 * Что делает: локальные данные чатов в памяти: черновики, «Переводить входящие», закрепы, правила автозагрузки.
 * Зачем: тесты сервиса сообщений и ViewModel чатов не поднимают DataStore.
 * Связи: подменяет ChatPreferences; боевая реализация — StoredChatPreferences.
 */

package chat.inly.messenger.services.testing

import chat.inly.messenger.models.calendar.CalendarReminder
import chat.inly.messenger.models.messages.AutoDownloadPolicy
import chat.inly.messenger.services.messages.ChatPreferences
import chat.inly.messenger.services.messages.ChatPrefs
import chat.inly.messenger.services.messages.ReminderPreferences
import chat.inly.messenger.services.messages.SimpleModePreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/**
 * Локальные данные чатов в памяти.
 *
 * @property mutablePrefs данные, которые тест может задать напрямую.
 */
public class FakeChatPreferences(
    public val mutablePrefs: MutableStateFlow<ChatPrefs> = MutableStateFlow(ChatPrefs(isLoaded = true)),
) : ChatPreferences,
    SimpleModePreferences by fakeSimpleMode(mutablePrefs),
    ReminderPreferences by fakeReminders(mutablePrefs) {
    /** Данные только для чтения. */
    override val prefs: StateFlow<ChatPrefs> = mutablePrefs

    /** Черновик: пустой убирает запись. */
    override fun setDraft(contactId: String, text: String) {
        mutablePrefs.update {
            it.copy(drafts = if (text.isBlank()) it.drafts - contactId else it.drafts + (contactId to text))
        }
    }

    /** Закреп сообщения: в конец списка чата или убрать. */
    override fun setPinnedMessage(contactId: String, messageId: String, pinned: Boolean) {
        mutablePrefs.update {
            // Закрепы чата после изменения.
            val current = it.pinnedMessages[contactId].orEmpty()
            val next = if (pinned) (current - messageId) + messageId else current - messageId
            val pins = if (next.isEmpty()) it.pinnedMessages - contactId else it.pinnedMessages + (contactId to next)
            it.copy(pinnedMessages = pins)
        }
    }

    /** Все закрепы сообщений чата. */
    override fun clearPinnedMessages(contactId: String) {
        mutablePrefs.update { it.copy(pinnedMessages = it.pinnedMessages - contactId) }
    }

    /** Закреп чата с пределом [ChatPreferences.PINNED_CHATS_LIMIT]. */
    override fun setPinnedChat(contactId: String, pinned: Boolean): Boolean {
        // Принят ли закреп.
        val current = mutablePrefs.value.pinnedChats
        val accepted = !pinned || contactId in current || current.size < ChatPreferences.PINNED_CHATS_LIMIT
        if (accepted) {
            mutablePrefs.update {
                it.copy(pinnedChats = if (pinned) (current - contactId) + contactId else current - contactId)
            }
        }
        return accepted
    }

    /** Архив чата: в архиве чат не закреплён. */
    override fun setArchivedChat(contactId: String, archived: Boolean) {
        mutablePrefs.update {
            if (archived) {
                it.copy(archivedChats = it.archivedChats + contactId, pinnedChats = it.pinnedChats - contactId)
            } else {
                it.copy(archivedChats = it.archivedChats - contactId)
            }
        }
    }

    /** Правила автозагрузки. */
    override fun setAutoDownload(policy: AutoDownloadPolicy) {
        mutablePrefs.update { it.copy(autoDownload = policy) }
    }

    /** Превью ссылок. */
    override fun setLinkPreviews(on: Boolean) {
        mutablePrefs.update { it.copy(linkPreviews = on) }
    }

    /** Выбор режима записи. */
    override fun setVideoNoteMode(on: Boolean) {
        mutablePrefs.update { it.copy(videoNoteMode = on) }
    }

    /** Убирает данные чата. */
    override fun forget(contactId: String) {
        forgetReminders(contactId)
        mutablePrefs.update {
            it.copy(
                favorites = it.favorites - contactId,
                drafts = it.drafts - contactId,
                pinnedMessages = it.pinnedMessages - contactId,
                pinnedChats = it.pinnedChats - contactId,
                archivedChats = it.archivedChats - contactId,
            )
        }
    }
}

/** Смена режима и избранного в тестовом хранилище. */
private fun fakeSimpleMode(mutablePrefs: MutableStateFlow<ChatPrefs>): SimpleModePreferences =
    object : SimpleModePreferences {
        /** Локальная настройка экрана чатов. */
        override fun setSimpleMode(enabled: Boolean) {
            mutablePrefs.update { it.copy(simpleMode = enabled) }
        }

        /** Порядок соответствует первому добавлению. */
        override fun setFavorite(contactId: String, favorite: Boolean) {
            mutablePrefs.update {
                it.copy(favorites = if (favorite) (it.favorites + contactId).distinct() else it.favorites - contactId)
            }
        }
    }

/** Напоминания календаря в тестовом хранилище. */
private fun fakeReminders(mutablePrefs: MutableStateFlow<ChatPrefs>): ReminderPreferences =
    object : ReminderPreferences {
        /** Выбор и прошедшие отметки. */
        override fun setReminder(chatKey: String, eventId: String, reminder: CalendarReminder?, passed: Set<String>) {
            mutablePrefs.update {
                // Ключ события в этом чате.
                val key = CalendarReminder.key(chatKey, eventId)
                it.copy(
                    reminders = if (reminder == null) it.reminders - key else it.reminders + (key to reminder),
                    shownReminders = (it.shownReminders + passed).distinct(),
                )
            }
        }

        /** Показанное. */
        override fun markReminded(marks: Set<String>) {
            mutablePrefs.update { it.copy(shownReminders = (it.shownReminders + marks).distinct()) }
        }

        /** Очистка чата. */
        override fun forgetReminders(chatKey: String) {
            mutablePrefs.update { prefs ->
                prefs.copy(reminders = prefs.reminders.filterKeys { !it.startsWith(CalendarReminder.prefix(chatKey)) })
            }
        }
    }
