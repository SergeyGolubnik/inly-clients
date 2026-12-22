/*
 * ChatRow.kt
 * Inly Android · Общение · Модель
 *
 * Что делает: описывает строку списка «Чатов»: контакт с именем, подписью, аватаром, временем последнего сообщения,
 * числом непрочитанных, значком «@» (меня упомянули в группе) и закрепом.
 * Зачем: экран показывает готовые значения, а выбор имени (метка телефона или «Контакт Inly») и подписи делает
 * ViewModel через ContactDisplay.
 * Связи: строит ChatsViewModel; рисует ChatsListSection; те же строки у «Заблокированных».
 */

package chat.inly.messenger.features.communication.model

import androidx.compose.runtime.Immutable
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.models.communication.AvatarPhoto

/**
 * Строка контакта.
 *
 * @property id идентификатор контакта.
 * @property title имя: метка «Как записать?» или «Контакт Inly».
 * @property subtitle вторая строка: язык, «был в сети», «Заблокирован», «Удалил данные»; `null` — нечего показать.
 * @property initials инициалы для аватара без фото; пустые — значок человека.
 * @property photo фото контакта; `null` — нет или ещё не загружено.
 * @property time время или день последнего сообщения; `null` — сообщений нет.
 * @property unread сколько непрочитанных чужих сообщений.
 * @property isPinned чат закреплён вверху списка.
 * @property isMuted чат «Без звука»: сообщения приходят без пуша.
 * @property canFavorite действующий личный чат или обычная группа для простого режима.
 * @property isArchived чат в архиве: показывается в разделе «Архив», а не в основном списке.
 * @property hasMention у группы непрочитанное упоминание меня (`@Имя` или ответ на моё сообщение, C-0052).
 */
@Immutable
public data class ChatRow(
    val id: String,
    val title: UiText,
    val subtitle: UiText?,
    val initials: String,
    val photo: AvatarPhoto? = null,
    val time: UiText? = null,
    val unread: Int = 0,
    val isPinned: Boolean = false,
    val isMuted: Boolean = false,
    val isArchived: Boolean = false,
    val hasMention: Boolean = false,
    val canFavorite: Boolean = false,
)
