/*
 * ChatPrefs.kt
 * Inly Android · Services · Сообщения
 *
 * Что делает: локальные данные чатов — черновики, закреплённые сообщения и чаты, правила автозагрузки вложений.
 * Зачем: всё это живёт только на этом телефоне (на сервере нет ни черновиков, ни правил автозагрузки); закреплённое
 * сообщение общее для пары и приходит лентой, поэтому здесь лишь копия последнего известного значения.
 * Связи: отдаёт ChatPreferences; читают BackendMessagesService, экран чата, список «Чаты», «Данные и хранилище».
 */

package chat.inly.messenger.services.messages

import chat.inly.messenger.models.calendar.CalendarReminder
import chat.inly.messenger.models.messages.AutoDownloadPolicy

/**
 * Локальные данные чатов.
 *
 * @property isLoaded данные прочитаны с диска.
 * @property drafts черновики: id контакта → текст.
 * @property pinnedMessages закреплённые сообщения (C-0056): id контакта → id сообщений по порядку закрепа.
 * @property pinnedChats закреплённые чаты списка по порядку закрепа.
 * @property archivedChats чаты в архиве списка «Чаты» (только на этом телефоне).
 * @property simpleMode показывать крупные карточки избранных вместо списка при открытии вкладки.
 * @property favorites локальные ключи чатов в порядке выбора, независимо от закрепов.
 * @property autoDownload правила автозагрузки вложений.
 * @property linkPreviews строить превью ссылок при отправке (C-0053; локально, по умолчанию включено).
 * @property videoNoteMode кнопка записи пишет видеокружок, а не голосовое (C-0054; последний выбор, локально).
 * @property reminders напоминания календаря (C-0115): `<чат>|<событие>` → выбор, только на этом устройстве.
 * @property shownReminders отметки показанных напоминаний, старые первыми.
 */
public data class ChatPrefs(
    val isLoaded: Boolean = false,
    val drafts: Map<String, String> = emptyMap(),
    val pinnedMessages: Map<String, List<String>> = emptyMap(),
    val pinnedChats: List<String> = emptyList(),
    val archivedChats: Set<String> = emptySet(),
    val autoDownload: AutoDownloadPolicy = AutoDownloadPolicy(),
    val linkPreviews: Boolean = true,
    val videoNoteMode: Boolean = false,
    val simpleMode: Boolean = false,
    val favorites: List<String> = emptyList(),
    val reminders: Map<String, CalendarReminder> = emptyMap(),
    val shownReminders: List<String> = emptyList(),
)

/** Закрепы после закрепа/открепа [messageId] в чате [contactId]: новый — в конец, пустой список убирается. */
internal fun Map<String, List<String>>.withPin(
    contactId: String,
    messageId: String,
    pinned: Boolean,
): Map<String, List<String>> {
    // Закрепы чата сейчас.
    val current = this[contactId].orEmpty()
    // Закрепы чата после изменения.
    val next = when {
        pinned && messageId in current -> return this
        pinned -> current + messageId
        messageId !in current -> return this
        else -> current - messageId
    }
    return if (next.isEmpty()) this - contactId else this + (contactId to next)
}
