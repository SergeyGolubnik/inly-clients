/*
 * StorageUiState.kt
 * Inly Android · Настройки · Данные и хранилище · Состояние
 *
 * Что делает: описывает экран «Данные и хранилище»: правила автозагрузки для фото, видео и документов, сколько места
 * занимают файлы чатов на телефоне и открыт ли вопрос перед удалением файлов.
 * Зачем: экран рисует только его (MVVM).
 * Связи: строит StorageViewModel; рисует StorageScreen.
 */

package chat.inly.messenger.features.communication.settings.storage

import androidx.compose.runtime.Immutable
import chat.inly.messenger.models.messages.AutoDownloadPolicy

/**
 * Состояние экрана «Данные и хранилище».
 *
 * @property policy правила автозагрузки.
 * @property usedBytes сколько места занимают файлы вложений на телефоне, байт.
 * @property confirmsClear открыт вопрос «Удалить все фото, видео и документы…?».
 */
@Immutable
public data class StorageUiState(
    val policy: AutoDownloadPolicy = AutoDownloadPolicy(),
    val usedBytes: Long = 0L,
    val confirmsClear: Boolean = false,
)
