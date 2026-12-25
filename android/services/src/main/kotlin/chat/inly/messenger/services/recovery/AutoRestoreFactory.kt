/*
 * AutoRestoreFactory.kt
 * Inly Android · Services · Автоматический возврат
 *
 * Что делает: собирает AutoRestore из частей графа телефона.
 * Зачем: ServicesGraph не разрастается; на компьютере автоматического возврата нет.
 * Связи: ServicesGraph, AutoRestore, BlockStoreVault.
 */

package chat.inly.messenger.services.recovery

import chat.inly.messenger.services.ServicesGraph
import chat.inly.messenger.services.backend.AuthorizedGateway
import chat.inly.messenger.services.backend.DeviceIdentity
import chat.inly.messenger.services.storage.SecureStore

/** Сборка на телефоне: ключи в [vault], учётная запись — из [identity], имя владельца — из настроек общения. */
internal fun ServicesGraph.autoRestoreOf(
    gateway: AuthorizedGateway,
    vault: AutoKeyVault,
    store: SecureStore,
    identity: DeviceIdentity,
): AutoRestore = AutoRestore(
    gateway = gateway,
    recovery = { recovery },
    vault = vault,
    store = store,
    backupKeys = backupKeys,
    deviceId = { identity.deviceId()?.value },
    name = { communicationPrefs.prefs.value.displayName.trim() },
)
