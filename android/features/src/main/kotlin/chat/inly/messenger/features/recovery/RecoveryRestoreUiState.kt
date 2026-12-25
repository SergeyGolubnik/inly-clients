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
import chat.inly.messenger.services.recovery.AutoKey
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/**
 * Состояние восстановления по фразе.
 *
 * @property phrase введённая фраза как есть: 12 слов через пробел, запятую или с новой строки.
 * @property found аккаунты, которые можно вернуть без фразы (C-0125).
 * @property automatic аккаунт вернулся без фразы: записанные слова продолжают работать.
 * @property message сообщение под формой.
 * @property busy идёт запрос к серверу.
 * @property restored учётная запись восстановлена: предложить записать новую фразу.
 * @property backup состояние копии переписки — итог её возврата; `null` — копии у экрана нет (превью, старые тесты).
 */
@Immutable
public data class RecoveryRestoreUiState(
    val phrase: String = "",
    val found: ImmutableList<AutoKey> = persistentListOf(),
    val automatic: Boolean = false,
    val message: UiText? = null,
    val busy: Boolean = false,
    val restored: Boolean = false,
    val backup: BackupState? = null,
)
