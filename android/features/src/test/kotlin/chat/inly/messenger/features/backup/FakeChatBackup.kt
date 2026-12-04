/*
 * FakeChatBackup.kt
 * Inly Android · Тесты · Копия переписки
 *
 * Что делает: копия переписки в памяти: заданное состояние, счёт обращений и значения, ушедшие в команды.
 * Зачем: раздел «Копия переписки» и шаг возврата переписки проверяются без Google Drive и без диска; окно Google
 * подменить нечем (mockk в проекте нет), поэтому connect() всегда отдаёт `null`.
 * Связи: подменяет ChatBackup в BackupSettingsViewModelTest и RecoveryRestoreViewModelTest.
 */

package chat.inly.messenger.features.backup

import android.app.PendingIntent
import android.content.Intent
import chat.inly.messenger.services.backup.BackupOptions
import chat.inly.messenger.services.backup.BackupOutcome
import chat.inly.messenger.services.backup.BackupState
import chat.inly.messenger.services.backup.ChatBackup
import chat.inly.messenger.services.backup.RestoreOutcome
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Копия переписки в памяти.
 *
 * @param state состояние копии в начале показа.
 */
internal class FakeChatBackup(state: BackupState = BackupState()) : ChatBackup {
    /** Текущее состояние копии; тест может его менять через [emit]. */
    private val mutableState = MutableStateFlow(state)

    /** Отдаёт текущее состояние. */
    override val state: StateFlow<BackupState> = mutableState.asStateFlow()

    /** Сколько раз просили окно Google. */
    var connectCalls: Int = 0
        private set

    /** Сколько раз приходил ответ окна Google. */
    var consentCalls: Int = 0
        private set

    /** Сколько раз звали «Создать сейчас». */
    var backupNowCalls: Int = 0
        private set

    /** Значения флажка по порядку. */
    val enabledValues: MutableList<Boolean> = mutableListOf()

    /** Настройки вложений по порядку. */
    val optionsValues: MutableList<BackupOptions> = mutableListOf()

    /** Окно Google в тестах не показывается: доступа ещё нет. */
    override suspend fun connect(): PendingIntent? {
        connectCalls += 1
        return null
    }

    /** Запоминает ответ окна Google. */
    override suspend fun onConsent(data: Intent?) {
        consentCalls += 1
    }

    /** Переключает флажок сразу. */
    override fun setEnabled(enabled: Boolean) {
        enabledValues += enabled
        mutableState.value = mutableState.value.copy(enabled = enabled)
    }

    /** Запоминает настройки вложений. */
    override fun setOptions(options: BackupOptions) {
        optionsValues += options
        mutableState.value = mutableState.value.copy(options = options)
    }

    /** Копия «записалась» сразу. */
    override suspend fun backupNow(): BackupOutcome {
        backupNowCalls += 1
        mutableState.value = mutableState.value.copy(lastAt = SAVED_AT, problem = null)
        return BackupOutcome.Saved(SAVED_AT, mediaFiles = 0)
    }

    /** Возврат переписки в фейке ничего не находит. */
    override suspend fun restore(): RestoreOutcome = RestoreOutcome.NotFound

    /** Новое состояние копии от ядра (например, итог возврата переписки). */
    fun emit(state: BackupState) {
        mutableState.value = state
    }

    /** Постоянные. */
    private companion object {
        /** Время «записанной» копии, unix-с. */
        const val SAVED_AT = 1_796_395_200L
    }
}
