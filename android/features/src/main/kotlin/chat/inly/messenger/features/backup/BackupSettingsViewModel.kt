/*
 * BackupSettingsViewModel.kt
 * Inly Android · Копия переписки · ViewModel раздела Настроек
 *
 * Что делает: ведёт раздел «Копия переписки» Настроек: флажок, «Фото и файлы» и «Видео», «Создать копию сейчас»,
 * выбор аккаунта Google и ответ его окна.
 * Зачем: ядро копии (`ChatBackup`, C-0065, ADR-070) само хранит состояние и делает работу — раздел только
 * передаёт ему команды и показывает `BackupState` (.tech/conventions.md §2).
 * Связи: ChatBackup (:services), BackupSettingsSection; ViewModel создаёт InlyViewModelFactory. Аналог на iOS —
 * BackupSettingsViewModel.swift.
 */

package chat.inly.messenger.features.backup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import chat.inly.messenger.services.backup.BackupState
import chat.inly.messenger.services.backup.ChatBackup
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * ViewModel раздела «Копия переписки».
 *
 * @property backup копия переписки телефона: состояние и команды.
 */
public class BackupSettingsViewModel(private val backup: ChatBackup) : ViewModel() {
    /** Состояние раздела: его целиком готовит ядро копии, своего состояния у раздела нет. */
    public val uiState: StateFlow<BackupState> = backup.state

    /** Флажок «Копия переписки»: выключение не стирает копию в облаке. */
    public fun onToggle(enabled: Boolean) {
        backup.setEnabled(enabled)
    }

    /** «Фото и файлы»: вложения в копии. */
    public fun onMedia(on: Boolean) {
        backup.setOptions(uiState.value.options.copy(media = on))
    }

    /** «Видео»: видео среди вложений (показывается только при включённых «Фото и файлы»). */
    public fun onVideo(on: Boolean) {
        backup.setOptions(uiState.value.options.copy(video = on))
    }

    /** «Создать копию сейчас». */
    public fun onBackupNow() {
        viewModelScope.launch { backup.backupNow() }
    }

    /** «Выбрать аккаунт Google»: окно Google отдаётся экрану — показывает его он. */
    public fun onChooseAccount(launch: (GoogleWindow) -> Unit) {
        viewModelScope.launch { backup.connect()?.let(launch) }
    }

    /** Ответ окна Google из `StartIntentSenderForResult`. */
    public fun onConsent(data: GoogleConsent?) {
        viewModelScope.launch { backup.onConsent(data) }
    }
}
