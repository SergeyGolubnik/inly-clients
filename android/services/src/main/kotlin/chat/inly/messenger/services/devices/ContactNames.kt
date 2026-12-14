/*
 * ContactNames.kt
 * Inly Android · Services · Перенос истории
 *
 * Что делает: имена контактов (метки и имена из книги) и своё имя профиля для пакета истории: прочитать на старом
 * телефоне, применить на новом — только там, где своего имени ещё нет.
 * Зачем: имена живут только на телефоне; без них после переноса и копии все собеседники — «Контакт Inly» (ERR-0091),
 * а своё имя — «Пользователь Inly» (ERR-0101).
 * Связи: HistoryPackage (кадр `labels`), HistoryTransferService, BackupService, CommunicationPreferences.
 */

package chat.inly.messenger.services.devices

/**
 * Имена контактов для пакета истории.
 *
 * @property read id контакта → имя на этом телефоне.
 * @property apply имена из пакета.
 * @property readProfile своё имя профиля на этом телефоне (пустое — нет).
 * @property applyProfile своё имя из пакета; ставится, только если на этом телефоне имени ещё нет.
 * @property readChannelKeys ключи эпох каналов (C-0073): id канала → эпоха → base64.
 * @property applyChannelKeys ключи эпох из пакета; известные эпохи не меняются.
 */
public class ContactNames(
    public val read: () -> Map<String, String> = { emptyMap() },
    public val apply: (Map<String, String>) -> Unit = {},
    public val readProfile: () -> String = { "" },
    public val applyProfile: (String) -> Unit = {},
    public val readChannelKeys: () -> Map<String, Map<Int, String>> = { emptyMap() },
    public val applyChannelKeys: (Map<String, Map<Int, String>>) -> Unit = {},
) {
    /** Правило применения. */
    public companion object {
        /** Имена из [incoming] для контактов без своей метки в [own] (пустая метка — нет метки). */
        public fun missing(own: Map<String, String>, incoming: Map<String, String>): Map<String, String> =
            incoming.filterKeys { own[it].isNullOrBlank() }.filterValues { it.isNotBlank() }
    }
}
