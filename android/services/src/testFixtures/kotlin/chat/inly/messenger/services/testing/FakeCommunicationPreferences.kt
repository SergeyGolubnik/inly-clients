/*
 * FakeCommunicationPreferences.kt
 * Inly Android · Services · Общие фейки для тестов
 *
 * Что делает: держит локальные данные «Общения» (имя, показ имени, свой язык, метки) в памяти.
 * Зачем: ViewModel чатов, приглашения, контакта и профиля проверяются без диска.
 * Связи: реализует CommunicationPreferences; боевая реализация — StoredCommunicationPreferences.
 */

package chat.inly.messenger.services.testing

import chat.inly.messenger.services.communication.CommunicationPreferences
import chat.inly.messenger.services.communication.CommunicationPrefs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Локальные данные «Общения» в памяти.
 *
 * @param initial данные в начале теста; по умолчанию прочитанные и пустые.
 */
public class FakeCommunicationPreferences(
    initial: CommunicationPrefs = CommunicationPrefs(isLoaded = true),
) : CommunicationPreferences {
    /** Данные, изменяемые тестом. */
    public val mutablePrefs: MutableStateFlow<CommunicationPrefs> = MutableStateFlow(initial)

    /** Данные только для чтения. */
    override val prefs: StateFlow<CommunicationPrefs> = mutablePrefs

    /** Имя. */
    override fun setDisplayName(name: String) {
        mutablePrefs.value = mutablePrefs.value.copy(displayName = name.trim())
    }

    /** «Показывать моё имя». */
    override fun setShowName(show: Boolean) {
        mutablePrefs.value = mutablePrefs.value.copy(showName = show)
    }

    /** Свой язык. */
    override fun setMyLanguage(code: String) {
        mutablePrefs.value = mutablePrefs.value.copy(myLanguage = code)
    }

    /** Метка контакта; пустая убирает. */
    override fun setLabel(contactId: String, label: String) {
        // Метки после правки.
        val clean = label.trim()
        val labels = mutablePrefs.value.labels
        mutablePrefs.value = mutablePrefs.value.copy(
            labels = if (clean.isEmpty()) labels - contactId else labels + (contactId to clean),
        )
    }

    /** Имена из телефонной книги. */
    override fun setPhoneNames(names: Map<String, String>) {
        mutablePrefs.value = mutablePrefs.value.copy(phoneNames = names)
    }
}
