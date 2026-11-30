/*
 * ChatsUiState.kt
 * Inly Android · Общение · Чаты · Состояние
 *
 * Что делает: описывает вкладку «Чаты»: строки контактов, загрузку и отказ загрузки.
 * Зачем: экран выбирает по состоянию «Загружаем…», «Не удалось загрузить», пустое приглашение или список.
 * Связи: строит ChatsViewModel; показывает ChatsScreen.
 */

package chat.inly.messenger.features.communication.chats

import androidx.compose.runtime.Immutable
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.features.communication.model.ChatRow
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/**
 * Состояние вкладки «Чаты».
 *
 * @property rows контакты, которые видит пользователь: без заблокированных (они в «Заблокированных»).
 * @property archived чаты в архиве: раздел «Архив» под списком; пусто — раздела нет.
 * @property isLoaded список хотя бы раз загружен: до этого пустое состояние не показывается.
 * @property failure текст отказа последней загрузки; `null` — загрузка удалась или идёт.
 * @property deleteCandidate чат, о котором открыт вопрос «Удалить чат с …?»; `null` — вопроса нет.
 */
@Immutable
public data class ChatsUiState(
    val rows: ImmutableList<ChatRow> = persistentListOf(),
    val archived: ImmutableList<ChatRow> = persistentListOf(),
    val isLoaded: Boolean = false,
    val failure: UiText? = null,
    val deleteCandidate: ChatDeleteCandidate? = null,
) {
    /** Список пуст и загружен: показывается приглашение «Говорите с кем угодно на своём языке». */
    val isEmpty: Boolean
        get() = isLoaded && rows.isEmpty() && archived.isEmpty()
}
