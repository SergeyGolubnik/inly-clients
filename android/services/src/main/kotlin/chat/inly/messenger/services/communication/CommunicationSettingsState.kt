/*
 * CommunicationSettingsState.kt
 * Inly Android · Services · Общение
 *
 * Что делает: описывает настройки звонков из раздела Настроек «Звонки»: звонок на динамике.
 * Зачем: движок звонка и лист набора читают значения отсюда, а не из констант; значения по умолчанию — как на iOS
 * (ContactsStore).
 * Связи: хранит StoredCommunicationSettings; читают CallGraph, MessagesGraph, CallSetupViewModel, SettingsViewModel.
 */

package chat.inly.messenger.services.communication

/**
 * Настройки общения на этом телефоне.
 *
 * @property isLoaded значения прочитаны с диска; до этого действуют значения по умолчанию.
 * @property callStartsOnSpeaker звонок без гарнитуры начинается на динамике, а не у уха.
 */
public data class CommunicationSettingsState(
    val isLoaded: Boolean = false,
    val callStartsOnSpeaker: Boolean = false,
)
