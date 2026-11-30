/*
 * PreviewCommunicationSettings.kt
 * Inly Android · Общение · Превью
 *
 * Что делает: настройки звонков и сообщений в памяти для превью экранов набора и Настроек.
 * Зачем: превью не открывают DataStore; в :features нельзя брать фикстуры тестов.
 * Связи: подставляется в CommunicationPreviewData и SettingsPreviewData вместо CommunicationSettings.
 */

package chat.inly.messenger.features.communication.preview

import chat.inly.messenger.services.communication.CommunicationSettings
import chat.inly.messenger.services.communication.CommunicationSettingsState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Настройки звонков и сообщений в памяти.
 *
 * @param initial значения в начале показа.
 */
internal class PreviewCommunicationSettings(
    initial: CommunicationSettingsState = CommunicationSettingsState(isLoaded = true),
) : CommunicationSettings {
    /** Текущие значения. */
    private val state = MutableStateFlow(initial)

    /** Текущие значения только для чтения. */
    override val settings: StateFlow<CommunicationSettingsState> = state

    /** Применяет изменение сразу. */
    override fun update(change: (CommunicationSettingsState) -> CommunicationSettingsState) {
        state.value = change(state.value)
    }
}
