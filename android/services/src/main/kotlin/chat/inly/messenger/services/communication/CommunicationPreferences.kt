/*
 * CommunicationPreferences.kt
 * Inly Android · Services · Общение · Хранилище
 *
 * Что делает: описывает хранилище локальных данных «Общения»: имя, «Показывать моё имя», свой язык приглашений,
 * метки контактов.
 * Зачем: ViewModel работают с интерфейсом, а тесты — с настоящим хранилищем на временной папке.
 * Связи: реализует StoredCommunicationPreferences; пользуются BackendCommunicationService и экраны профиля,
 * приглашения и контактов.
 */

package chat.inly.messenger.services.communication

import kotlinx.coroutines.flow.StateFlow

/** Локальные данные «Общения». */
public interface CommunicationPreferences {
    /** Текущие данные; до чтения с диска `isLoaded = false`. */
    public val prefs: StateFlow<CommunicationPrefs>

    /** Имя пригласившего: в одну строку, не длиннее [MAX_NAME_LENGTH]. */
    public fun setDisplayName(name: String)

    /** «Показывать моё имя» собеседнику по ссылке. */
    public fun setShowName(show: Boolean)

    /** Свой язык в звонках и приглашениях: последний выбор в листе набора. */
    public fun setMyLanguage(code: String)

    /** Метка контакта [contactId]; пустая строка убирает метку. */
    public fun setLabel(contactId: String, label: String)

    /** Имена из телефонной книги для связанных контактов (C-0018, ADR-043): только в памяти, на диск не пишутся. */
    public fun setPhoneNames(names: Map<String, String>)

    /** Постоянные значения хранилища. */
    public companion object {
        /** Предел длины имени и метки, символов. */
        public const val MAX_NAME_LENGTH: Int = 40
    }
}
