/*
 * SettingsCommunicationUiState.kt
 * Inly Android · Настройки · Общение · Состояние
 *
 * Что делает: описывает разделы Настроек «Звонки», «Сообщения» и «Контакты»: положение переключателей и то, включены
 * ли сообщения на сервере.
 * Зачем: экран рисует только его (MVVM); без включённых сообщений раздел «Сообщения» не показывается, как на iOS.
 * Связи: строит SettingsCommunicationViewModel; рисует SettingsCommunicationSection.
 */

package chat.inly.messenger.features.communication.settings

import androidx.compose.runtime.Immutable

/**
 * Состояние разделов «Звонки», «Сообщения» и «Контакты».
 *
 * @property startsOnSpeaker «Начинать звонок на динамике».
 * @property showsMessages сообщения включены на сервере: показывать раздел «Сообщения».
 */
@Immutable
public data class SettingsCommunicationUiState(
    val startsOnSpeaker: Boolean = false,
    val showsMessages: Boolean = false,
)
