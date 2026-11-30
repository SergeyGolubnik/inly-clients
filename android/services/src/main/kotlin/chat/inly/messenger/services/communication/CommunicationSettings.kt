/*
 * CommunicationSettings.kt
 * Inly Android · Services · Общение
 *
 * Что делает: контракт хранилища настроек звонков и сообщений: поток значений и одно изменение через функцию.
 * Зачем: четыре переключателя и ползунок — один метод `update`, а не пять (лимит методов интерфейса, detekt);
 * экран и тесты зависят от интерфейса, а не от DataStore.
 * Связи: реализует StoredCommunicationSettings; читают CallGraph, MessagesGraph, CallSetupViewModel, SettingsViewModel.
 */

package chat.inly.messenger.services.communication

import kotlinx.coroutines.flow.StateFlow

/** Настройки звонков и сообщений. */
public interface CommunicationSettings {
    /** Текущие настройки. */
    public val settings: StateFlow<CommunicationSettingsState>

    /** Меняет настройки: [change] получает текущие значения и возвращает новые; запись на диск идёт в фоне. */
    public fun update(change: (CommunicationSettingsState) -> CommunicationSettingsState)
}
