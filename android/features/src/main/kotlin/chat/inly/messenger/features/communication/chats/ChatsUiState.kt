/*
 * ChatsUiState.kt
 * Inly Android · Общение · Чаты · Состояние
 *
 * Что делает: описывает вкладку «Чаты»: строки контактов, поиск по имени и сообщениям, загрузку и отказ загрузки.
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
 * @property rows контакты, которые видит пользователь: без заблокированных (они в «Заблокированных»); при поиске —
 * только совпадения по имени, включая архивные.
 * @property archived чаты в архиве: раздел «Архив» под списком; пусто — раздела нет или открыт поиск.
 * @property isLoaded список хотя бы раз загружен: до этого пустое состояние не показывается.
 * @property failure текст отказа последней загрузки; `null` — загрузка удалась или идёт.
 * @property deleteCandidate чат, о котором открыт вопрос «Удалить чат с …?»; `null` — вопроса нет.
 * @property searchText запрос поиска по чатам и сообщениям; пусто — поиска нет.
 * @property messageResults найденные сообщения всех чатов; пусто — совпадений нет или запрос пуст.
 * @property simpleMode простой режим включён в настройках.
 * @property choices доступные для выбора чаты вне архива, независимо от строки поиска.
 * @property favorites доступные карточки в порядке выбора пользователя.
 * @property showsSearch поле поиска нужно: контактов больше, чем помещается на экран, или есть хоть одна переписка.
 */
@Immutable
public data class ChatsUiState(
    val rows: ImmutableList<ChatRow> = persistentListOf(),
    val archived: ImmutableList<ChatRow> = persistentListOf(),
    val isLoaded: Boolean = false,
    val failure: UiText? = null,
    val deleteCandidate: ChatDeleteCandidate? = null,
    val searchText: String = "",
    val messageResults: ImmutableList<MessageSearchResult> = persistentListOf(),
    val showsSearch: Boolean = false,
    val simpleMode: Boolean = false,
    val choices: ImmutableList<ChatRow> = persistentListOf(),
    val favorites: ImmutableList<ChatRow> = persistentListOf(),
) {
    /** Список пуст и загружен: показывается приглашение «Говорите с кем угодно на своём языке»; при поиске — нет. */
    val isEmpty: Boolean
        get() = isLoaded && rows.isEmpty() && archived.isEmpty() && searchText.isBlank()
}
