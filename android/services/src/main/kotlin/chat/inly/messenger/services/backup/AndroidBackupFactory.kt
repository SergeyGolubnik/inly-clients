/*
 * AndroidBackupFactory.kt
 * Inly Android · Services · Копия переписки
 *
 * Что делает: собирает AndroidBackup из частей графа.
 * Зачем: ServicesGraph не разрастается.
 * Связи: ServicesGraph, AndroidBackup, BackupService, DriveAccess.
 */

package chat.inly.messenger.services.backup

import android.content.Context
import chat.inly.messenger.services.backend.DeviceIdentity
import chat.inly.messenger.services.devices.ContactNames
import chat.inly.messenger.services.messages.MessagesSession
import chat.inly.messenger.services.storage.SecureStore
import okhttp3.OkHttpClient
import java.io.File

/** Сборка копии: ядро читает [messages] ключами [keys], облако — Google Drive, временное — в кэше [context]. */
internal fun androidBackupOf(
    context: Context,
    store: SecureStore,
    keys: BackupKeyStore,
    identity: DeviceIdentity,
    names: ContactNames,
    messages: () -> MessagesSession,
): AndroidBackup = AndroidBackup(
    drive = DriveAccess(context),
    client = OkHttpClient(),
    store = store,
    keys = keys,
    service = BackupService(
        messages = messages,
        keys = keys,
        deviceId = { identity.deviceId()?.value },
        tempDir = File(context.cacheDir, "backup"),
        names = names,
    ),
    tempDir = File(context.cacheDir, "backup-drive"),
)
