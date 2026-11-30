/*
 * FakeCommunicationSettings.kt
 * Inly Android · Services · Тестовые фикстуры
 *
 * Что делает: настройки звонков и сообщений в памяти.
 * Зачем: ViewModel и графы проверяются без DataStore.
 * Связи: подменяет CommunicationSettings.
 */

package chat.inly.messenger.services.testing

import chat.inly.messenger.services.communication.CommunicationSettings
import chat.inly.messenger.services.communication.CommunicationSettingsState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Настройки звонков и сообщений в памяти.
 *
 * @param initial значения в начале теста.
 */
public class FakeCommunicationSettings(
    initial: CommunicationSettingsState = CommunicationSettingsState(isLoaded = true),
) : CommunicationSettings {
    /** Текущие значения, изменяемые тестом. */
    public val mutableSettings: MutableStateFlow<CommunicationSettingsState> = MutableStateFlow(initial)

    /** Текущие значения. */
    override val settings: StateFlow<CommunicationSettingsState> = mutableSettings

    /** Применяет изменение сразу. */
    override fun update(change: (CommunicationSettingsState) -> CommunicationSettingsState) {
        mutableSettings.value = change(mutableSettings.value)
    }
}
