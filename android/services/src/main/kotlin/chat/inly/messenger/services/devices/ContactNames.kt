/*
 * ContactNames.kt
 * Inly Android · Services · Перенос истории
 *
 * Что делает: имена контактов (метки и имена из книги) для пакета истории: прочитать на старом телефоне, применить
 * на новом — только тем контактам, у которых своей метки ещё нет.
 * Зачем: имена живут только на телефоне; без них после переноса и копии все собеседники — «Контакт Inly» (ERR-0091).
 * Связи: HistoryPackage (кадр `labels`), HistoryTransferService, BackupService, CommunicationPreferences.
 */

package chat.inly.messenger.services.devices

/**
 * Имена контактов для пакета истории.
 *
 * @property read id контакта → имя на этом телефоне.
 * @property apply имена из пакета.
 */
public class ContactNames(
    public val read: () -> Map<String, String> = { emptyMap() },
    public val apply: (Map<String, String>) -> Unit = {},
) {
    /** Правило применения. */
    public companion object {
        /** Имена из [incoming] для контактов без своей метки в [own] (пустая метка — нет метки). */
        public fun missing(own: Map<String, String>, incoming: Map<String, String>): Map<String, String> =
            incoming.filterKeys { own[it].isNullOrBlank() }.filterValues { it.isNotBlank() }
    }
}
