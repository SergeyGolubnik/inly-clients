/*
 * FakeRecovery.kt
 * Inly Android · Тесты · Резервная фраза
 *
 * Что делает: резервная фраза в памяти: заданные итоги, счёт обращений и слова, ушедшие во включение.
 * Зачем: разделы и экраны фразы проверяются без сервера и без диска; в :services такого фейка нет.
 * Связи: подменяет RecoveryService в RecoveryCreateFlowTest, RecoverySettingsViewModelTest и
 * RecoveryRestoreViewModelTest.
 */

package chat.inly.messenger.features.recovery

import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.recovery.PhraseCheck
import chat.inly.messenger.services.recovery.RecoveryService
import chat.inly.messenger.services.recovery.RecoveryStatus

/**
 * Резервная фраза в памяти.
 *
 * @property statusResult итог `status()`.
 * @property enableResult итог `enable()`.
 * @property disableResult итог `disable()`.
 * @property recoverResult итог `recover()`.
 */
internal class FakeRecovery(
    var statusResult: BackendResult<RecoveryStatus> = BackendResult.Success(RecoveryStatus(enabled = false)),
    var enableResult: BackendResult<Unit> = BackendResult.Success(Unit),
    var disableResult: BackendResult<Unit> = BackendResult.Success(Unit),
    var recoverResult: BackendResult<Unit> = BackendResult.Success(Unit),
) : RecoveryService {
    /** Сколько раз читали состояние. */
    var statusCalls: Int = 0
        private set

    /** Слова, ушедшие во включение; `null` — включения не было. */
    var enabledWords: List<String>? = null
        private set

    /** Сколько раз выключали. */
    var disableCalls: Int = 0
        private set

    /** Сколько раз восстанавливали. */
    var recoverCalls: Int = 0
        private set

    /** Отдаёт заданный итог чтения. */
    override suspend fun status(): BackendResult<RecoveryStatus> {
        statusCalls += 1
        return statusResult
    }

    /** Запоминает слова и отдаёт заданный итог включения. */
    override suspend fun enable(words: List<String>): BackendResult<Unit> {
        enabledWords = words
        return enableResult
    }

    /** Отдаёт заданный итог выключения. */
    override suspend fun disable(): BackendResult<Unit> {
        disableCalls += 1
        return disableResult
    }

    /** Отдаёт заданный итог восстановления. */
    override suspend fun recover(phrase: PhraseCheck.Valid): BackendResult<Unit> {
        recoverCalls += 1
        return recoverResult
    }
}
