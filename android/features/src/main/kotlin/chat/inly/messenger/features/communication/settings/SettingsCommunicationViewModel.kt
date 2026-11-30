/*
 * SettingsCommunicationViewModel.kt
 * Inly Android · Настройки · Общение · ViewModel
 *
 * Что делает: собирает состояние разделов «Звонки» и «Сообщения» из настроек общения и меняет настройку звонка на
 * динамике.
 * Зачем: движок звонка и лист набора читают те же значения (CommunicationSettings).
 * Связи: CommunicationSettings; рисует SettingsCommunicationSection.
 */

package chat.inly.messenger.features.communication.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import chat.inly.messenger.services.communication.CommunicationSettings
import chat.inly.messenger.services.communication.CommunicationSettingsState
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * ViewModel разделов «Звонки», «Сообщения» и «Контакты».
 *
 * @property settings настройки звонков и сообщений.
 */
public class SettingsCommunicationViewModel(
    private val settings: CommunicationSettings,
) : ViewModel() {
    /** Состояние разделов, пока на него кто-то подписан. */
    public val uiState: StateFlow<SettingsCommunicationUiState> =
        settings.settings.map(::stateOf).stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            stateOf(settings.settings.value),
        )

    /** «Начинать звонок на динамике». */
    public fun onStartsOnSpeaker(on: Boolean) {
        settings.update { it.copy(callStartsOnSpeaker = on) }
    }

    /** Чистые преобразования. */
    internal companion object {
        /** Сколько состояние живёт без подписчиков: поворот экрана не пересобирает его заново. */
        private const val STOP_TIMEOUT_MILLIS = 5_000L

        /** Состояние по настройкам [values]. */
        fun stateOf(values: CommunicationSettingsState): SettingsCommunicationUiState =
            SettingsCommunicationUiState(
                startsOnSpeaker = values.callStartsOnSpeaker,
                showsMessages = true,
            )
    }
}
