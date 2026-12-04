/*
 * PreviewBackup.kt
 * Inly Android · Копия переписки · Превью
 *
 * Что делает: копия переписки в памяти для превью раздела Настроек — заданное состояние и мгновенные команды.
 * Зачем: превью не ходят в Google Drive и не читают диск, а в :features нельзя брать фейки тестов (R6).
 * Связи: подставляется в превью BackupSettingsSection вместо AndroidBackup.
 */

package chat.inly.messenger.features.backup.preview

import android.app.PendingIntent
import android.content.Intent
import chat.inly.messenger.services.backup.BackupAccess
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
 * @param enabled флажок включён в начале показа.
 * @param access доступ к Google Drive в начале показа.
 * @param lastAt время последней копии, unix-с; `null` — копии ещё не было.
 */
internal class PreviewBackup(
    enabled: Boolean = true,
    access: BackupAccess = BackupAccess.CONNECTED,
    lastAt: Long? = PREVIEW_LAST_AT,
) : ChatBackup {
    /** Текущее состояние копии. */
    private val mutableState = MutableStateFlow(BackupState(enabled = enabled, access = access, lastAt = lastAt))

    /** Отдаёт текущее состояние. */
    override val state: StateFlow<BackupState> = mutableState.asStateFlow()

    /** Аккаунт уже подключён: окна Google нет. */
    override suspend fun connect(): PendingIntent? = null

    /** Ответ окна Google ничего не меняет. */
    override suspend fun onConsent(data: Intent?) = Unit

    /** Флажок переключается сразу. */
    override fun setEnabled(enabled: Boolean) {
        mutableState.value = mutableState.value.copy(enabled = enabled, problem = null)
    }

    /** Вложения и видео запоминаются сразу. */
    override fun setOptions(options: BackupOptions) {
        mutableState.value = mutableState.value.copy(options = options)
    }

    /** «Создать сейчас» сразу ставит время копии. */
    override suspend fun backupNow(): BackupOutcome {
        mutableState.value = mutableState.value.copy(lastAt = PREVIEW_LAST_AT, problem = null)
        return BackupOutcome.Saved(PREVIEW_LAST_AT, mediaFiles = 0)
    }

    /** Возврат переписки в превью ничего не находит. */
    override suspend fun restore(): RestoreOutcome = RestoreOutcome.NotFound

    /** Постоянные. */
    private companion object {
        /** Время последней копии в превью — 4 декабря 2026, 12:00 MSK. */
        const val PREVIEW_LAST_AT = 1_796_395_200L
    }
}
