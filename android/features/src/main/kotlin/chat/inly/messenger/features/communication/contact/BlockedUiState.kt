/*
 * BlockedUiState.kt
 * Inly Android · Общение · Контакт · Состояние
 *
 * Что делает: описывает экран «Заблокированные»: строки блоков, загрузку и ошибку.
 * Зачем: блок живёт на сервере и переживает переустановку (политика UGC Google Play); экран показывает и гостей по
 * ссылке, заблокированных на 24 часа.
 * Связи: строит BlockedViewModel; показывает BlockedScreen.
 */

package chat.inly.messenger.features.communication.contact

import androidx.compose.runtime.Immutable
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.features.communication.model.BlockedRow
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/**
 * Состояние экрана «Заблокированные».
 *
 * @property rows блоки: контакты и гости.
 * @property isLoaded список загружен: до этого пустое состояние не показывается.
 * @property error текст ошибки загрузки или снятия блока; `null` — ошибки нет.
 */
@Immutable
public data class BlockedUiState(
    val rows: ImmutableList<BlockedRow> = persistentListOf(),
    val isLoaded: Boolean = false,
    val error: UiText? = null,
)
