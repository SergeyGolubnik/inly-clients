/*
 * CommunicationPrefs.kt
 * Inly Android · Services · Общение · Хранилище
 *
 * Что делает: описывает всё, что «Общение» хранит только на телефоне: имя, «Показывать моё имя», свой язык приглашений
 * и метки контактов.
 * Зачем: на сервере имён нет (ADR-0034 iOS) — метка «Как записать?» живёт на устройстве, и потеря телефона теряет
 * метки, но не контакты.
 * Связи: отдаёт CommunicationPreferences; читают экраны приглашения, Чатов, контакта и Настроек.
 */

package chat.inly.messenger.services.communication

/**
 * Локальные данные «Общения».
 *
 * @property isLoaded данные прочитаны с диска: пока нет, экран не решает, спрашивать ли имя.
 * @property displayName имя пригласившего; пустое — не задано.
 * @property showName «Показывать моё имя» собеседнику по ссылке.
 * @property myLanguage свой язык в приглашениях; `null` — язык интерфейса.
 * @property labels метки контактов: id контакта → имя, которое дал пользователь.
 * @property phoneNames имена из телефонной книги для контактов, связанных с ней (C-0018, ADR-043); только в памяти.
 */
public data class CommunicationPrefs(
    val isLoaded: Boolean = false,
    val displayName: String = "",
    val showName: Boolean = true,
    val myLanguage: String? = null,
    val labels: Map<String, String> = emptyMap(),
    val phoneNames: Map<String, String> = emptyMap(),
) {
    /** Имя без пробелов по краям; `null` — имя не задано. */
    public val trimmedName: String?
        get() = displayName.trim().takeIf(String::isNotEmpty)

    /** Имена для показа: метки, поверх них — имена из телефонной книги (ADR-043). Экраны берут имена отсюда. */
    public val names: Map<String, String>
        get() = if (phoneNames.isEmpty()) labels else labels + phoneNames

    /** Имя контакта [contactId]: из телефонной книги, если связан, иначе метка; `null` — не записан. */
    public fun label(contactId: String): String? = phoneNames[contactId] ?: labels[contactId]

    /** Контакт [contactId] связан с телефонной книгой: имя правится там. */
    public fun isPhoneLinked(contactId: String): Boolean = contactId in phoneNames
}
