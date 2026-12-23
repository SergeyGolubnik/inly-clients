/*
 * ChatPreferences.kt
 * Inly Android · Services · Сообщения
 *
 * Что делает: описывает хранилище локальных данных чатов: черновик, закрепы сообщения и чата, правила автозагрузки.
 * Зачем: экраны и сервис работают с интерфейсом, а запись на диск скрыта в StoredChatPreferences.
 * Связи: реализует StoredChatPreferences; данные — ChatPrefs; ключи — StorageKeys.Messages.
 */

package chat.inly.messenger.services.messages

import chat.inly.messenger.models.messages.AutoDownloadPolicy
import kotlinx.coroutines.flow.StateFlow

/** Локальные данные чатов. */
public interface ChatPreferences : SimpleModePreferences, ReminderPreferences {
    /** Текущие данные; до чтения с диска `isLoaded = false`. */
    public val prefs: StateFlow<ChatPrefs>

    /** Черновик чата [contactId]; пустой или из пробелов — убирает черновик. */
    public fun setDraft(contactId: String, text: String)

    /** Закрепляет ([pinned]) или открепляет сообщение [messageId] чата [contactId]; закрепов несколько (C-0056). */
    public fun setPinnedMessage(contactId: String, messageId: String, pinned: Boolean)

    /** Снимает все закрепы сообщений чата [contactId]. */
    public fun clearPinnedMessages(contactId: String)

    /** Закрепляет или открепляет чат [contactId] в списке; `false` — закреплённых уже [PINNED_CHATS_LIMIT]. */
    public fun setPinnedChat(contactId: String, pinned: Boolean): Boolean

    /** Убирает чат [contactId] в архив списка или возвращает из архива; закреп при архивации снимается. */
    public fun setArchivedChat(contactId: String, archived: Boolean)

    /** Меняет правила автозагрузки. */
    public fun setAutoDownload(policy: AutoDownloadPolicy)

    /** Включает или выключает превью ссылок при отправке (C-0053). */
    public fun setLinkPreviews(on: Boolean)

    /** Запоминает режим кнопки записи: [on] — видеокружок (C-0054). */
    public fun setVideoNoteMode(on: Boolean): Unit = Unit

    /** Убирает данные чата [contactId]: чат очищен или контакт удалён. */
    public fun forget(contactId: String)

    /** Постоянные значения хранилища. */
    public companion object {
        /** Сколько чатов можно закрепить в списке (как на iOS и в WhatsApp). */
        public const val PINNED_CHATS_LIMIT: Int = 3
    }
}
