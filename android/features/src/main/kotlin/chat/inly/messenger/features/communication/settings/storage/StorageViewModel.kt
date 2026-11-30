/*
 * StorageViewModel.kt
 * Inly Android · Настройки · Данные и хранилище · ViewModel
 *
 * Что делает: меняет правила автозагрузки фото, видео и документов, считает место под файлы чатов и удаляет эти файлы
 * после вопроса; сообщения остаются, у вложений остаётся пузырь без файла.
 * Зачем: «Данные и память» (iOS Ф9b): человек сам решает, что скачивать по мобильной сети, и может освободить место;
 * сервер стирает файл сразу после доставки, поэтому удалённый файл заново не скачать (сказано в вопросе).
 * Связи: ChatServices (сообщения и настройки чатов); рисует StorageScreen. Аналог на iOS —
 * SettingsStorageViewModel.swift.
 */

package chat.inly.messenger.features.communication.settings.storage

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.models.messages.AutoDownloadRule
import chat.inly.messenger.services.messages.ChatServices
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/**
 * ViewModel экрана «Данные и хранилище».
 *
 * @property chat сообщения (размер и удаление файлов) и настройки чатов (правила автозагрузки).
 */
public class StorageViewModel(private val chat: ChatServices) : ViewModel() {
    /** Размер файлов на телефоне, байт: перечитывается при открытии и после удаления. */
    private val used = MutableStateFlow(chat.messages.localFilesSize())

    /** Открыт вопрос перед удалением. */
    private val asking = MutableStateFlow(false)

    /** Состояние экрана, пока на него кто-то подписан. */
    public val uiState: StateFlow<StorageUiState> =
        combine(chat.preferences.prefs, used, asking) { prefs, bytes, confirms ->
            StorageUiState(policy = prefs.autoDownload, usedBytes = bytes, confirmsClear = confirms)
        }.stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            StorageUiState(chat.preferences.prefs.value.autoDownload, used.value, asking.value),
        )

    /** Экран открыт: размер файлов пересчитывается. */
    public fun onAppear() {
        used.value = chat.messages.localFilesSize()
    }

    /** Выбрано правило [rule] для видов файлов [kind]. */
    public fun onRule(kind: StorageKind, rule: AutoDownloadRule) {
        // Правила до изменения.
        val current = chat.preferences.prefs.value.autoDownload
        chat.preferences.setAutoDownload(
            when (kind) {
                StorageKind.PHOTOS -> current.copy(photos = rule)
                StorageKind.VIDEOS -> current.copy(videos = rule)
                StorageKind.DOCUMENTS -> current.copy(documents = rule)
            },
        )
    }

    /** «Удалить файлы»: открывается вопрос. */
    public fun onAskClear() {
        asking.value = true
    }

    /** Ответ на вопрос: «Удалить» стирает файлы чатов на телефоне, «Отмена» — ничего. */
    public fun onClearAnswered(confirmed: Boolean) {
        asking.value = false
        if (!confirmed) return
        chat.messages.forgetLocalFiles()
        AppLog.note("вложения: файлы на телефоне удалены")
        used.value = chat.messages.localFilesSize()
    }

    /** Постоянные значения. */
    private companion object {
        /** Сколько состояние живёт без подписчиков: поворот экрана не пересобирает его заново. */
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
