/*
 * PreviewRecovery.kt
 * Inly Android · Резервная фраза · Превью
 *
 * Что делает: резервная фраза в памяти для превью раздела Настроек и экрана восстановления.
 * Зачем: превью не ходят на сервер, а в :features нельзя брать фейки тестов (R6).
 * Связи: подставляется в превью RecoverySettingsSection и RecoveryRestoreScreen вместо HttpRecoveryService.
 */

package chat.inly.messenger.features.recovery.preview

import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.recovery.PhraseCheck
import chat.inly.messenger.services.recovery.RecoveryService
import chat.inly.messenger.services.recovery.RecoveryStatus

/**
 * Резервная фраза в памяти.
 *
 * @param enabled фраза включена в начале показа.
 */
internal class PreviewRecovery(enabled: Boolean = true) : RecoveryService {
    /** Текущее состояние фразы. */
    private var current = RecoveryStatus(enabled = enabled, createdAt = if (enabled) CREATED_AT else null)

    /** Отдаёт текущее состояние. */
    override suspend fun status(): BackendResult<RecoveryStatus> = BackendResult.Success(current)

    /** Включает фразу сразу. */
    override suspend fun enable(words: List<String>): BackendResult<Unit> {
        current = RecoveryStatus(enabled = true, createdAt = CREATED_AT)
        return BackendResult.Success(Unit)
    }

    /** Выключает фразу сразу. */
    override suspend fun disable(): BackendResult<Unit> {
        current = RecoveryStatus(enabled = false)
        return BackendResult.Success(Unit)
    }

    /** Восстановление всегда удаётся. */
    override suspend fun recover(phrase: PhraseCheck.Valid): BackendResult<Unit> = BackendResult.Success(Unit)

    /** Постоянные. */
    private companion object {
        /** Дата создания фразы в превью — 3 декабря 2026, 12:00 MSK. */
        const val CREATED_AT = 1_796_308_800L
    }
}
