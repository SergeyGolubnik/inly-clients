/*
 * RowContext.kt
 * Inly Android · Features · Общение · Чат
 *
 * Что делает: окружение сборки строки ленты — имя собеседника для цитат, язык, часовой пояс, предел файла и, в группе,
 * имя отправителя, мой `member_id` и права админа.
 * Зачем: строка собирается чистой функцией; всё, что зависит от телефона и группы, приходит параметром (тесты — любые
 * значения).
 * Связи: пользуются ChatRowBuilder и ChatTimelineBuilder; создаёт ChatStateBuilder.
 */

package chat.inly.messenger.features.communication.chat.presentation

import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.models.messages.ChatMessage
import java.time.ZoneId
import java.util.Locale

/**
 * Окружение сборки строки.
 *
 * @property peerName имя собеседника для цитат.
 * @property locale язык интерфейса: время.
 * @property zone часовой пояс телефона.
 * @property maxFileBytes предел файла: подпись «слишком большой».
 * @property senderName имя отправителя группы по сообщению; `null` — чат личный.
 * @property myMemberId мой `member_id` в группе; `null` — чат личный.
 * @property canManage я админ или владелец: чужое сообщение можно удалить у всех, закреп — только с этим правом.
 * @property members состав группы: трансляцию вышедшего не показываем; `null` — чат личный или состав неизвестен.
 * @property endedSos SOS, по которым есть отбой: моя сторона и номер (C-0117).
 */
internal class RowContext(
    val peerName: UiText,
    val locale: Locale,
    val zone: ZoneId,
    val maxFileBytes: Long,
    val senderName: (ChatMessage) -> UiText? = { null },
    val myMemberId: String? = null,
    val canManage: Boolean = false,
    val members: Set<String>? = null,
    val endedSos: Set<Pair<Boolean, String>> = emptySet(),
) {
    /** Чат группы (protocol/groups.md): у сообщений есть отправитель. */
    val isGroup: Boolean get() = myMemberId != null
}
