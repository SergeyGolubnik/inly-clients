/*
 * FakeAutoRestore.kt
 * Inly Android · Тесты · Автоматический возврат
 *
 * Что делает: один найденный аккаунт, возврат всегда удаётся.
 * Связи: RecoveryRestoreViewModelTest.
 */

package chat.inly.messenger.features.recovery

import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.recovery.AutoKey
import chat.inly.messenger.services.recovery.AutoRestoring

/** Автоматический возврат в памяти. */
internal class FakeAutoRestore : AutoRestoring {
    /** Найденные аккаунты. */
    val keys: List<AutoKey> = listOf(AutoKey(ByteArray(16), "Аня", 1))

    override suspend fun found(): List<AutoKey> = keys

    override suspend fun recover(key: AutoKey): BackendResult<Unit> = BackendResult.Success(Unit)
}
