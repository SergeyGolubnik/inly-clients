/*
 * RecoveryRestoreUiState.kt
 * Inly Android · Резервная фраза · Состояние восстановления
 *
 * Что делает: описывает экран «Восстановить по фразе»: 12 введённых слов, поле с ошибкой, сообщение, ожидание, итог
 * «учётная запись восстановлена» и что стало с перепиской из копии в Google Drive.
 * Зачем: экран рисует состояние и ничего не решает сам (MVVM, .tech/conventions.md §2); C-0050, ADR-069.
 * Связи: создаёт RecoveryRestoreViewModel; рисует RecoveryRestoreScreen. Аналог на iOS — RecoveryRestoreUiState.swift.
 */

package chat.inly.messenger.features.recovery

import androidx.compose.runtime.Immutable
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.services.backup.BackupState
import chat.inly.messenger.services.recovery.RecoveryPhrase
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList

/**
 * Состояние восстановления по фразе.
 *
 * @property words 12 слов по порядку; пустая строка — поле не заполнено.
 * @property wrongField номер поля (с 0) с ошибкой; `null` — ошибки нет.
 * @property message сообщение под формой.
 * @property busy идёт запрос к серверу.
 * @property restored учётная запись восстановлена: предложить записать новую фразу.
 * @property backup состояние копии переписки — итог её возврата; `null` — копии у экрана нет (превью, старые тесты).
 */
@Immutable
public data class RecoveryRestoreUiState(
    val words: ImmutableList<String> = List(RecoveryPhrase.WORD_COUNT) { "" }.toImmutableList(),
    val wrongField: Int? = null,
    val message: UiText? = null,
    val busy: Boolean = false,
    val restored: Boolean = false,
    val backup: BackupState? = null,
)
