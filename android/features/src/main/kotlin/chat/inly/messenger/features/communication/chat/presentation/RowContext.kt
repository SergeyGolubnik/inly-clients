/*
 * RowContext.kt
 * Inly Android · Features · Общение · Чат
 *
 * Что делает: окружение сборки строки ленты — имя собеседника для цитат, язык, часовой пояс и предел файла.
 * Зачем: строка собирается чистой функцией; всё, что зависит от телефона, приходит параметром (тесты — любые значения).
 * Связи: пользуются ChatRowBuilder и ChatTimelineBuilder; создаёт ChatViewModel.
 */

package chat.inly.messenger.features.communication.chat.presentation

import chat.inly.messenger.core.l10n.UiText
import java.time.ZoneId
import java.util.Locale

/**
 * Окружение сборки строки.
 *
 * @property peerName имя собеседника для цитат.
 * @property locale язык интерфейса: время.
 * @property zone часовой пояс телефона.
 * @property maxFileBytes предел файла: подпись «слишком большой».
 */
internal class RowContext(
    val peerName: UiText,
    val locale: Locale,
    val zone: ZoneId,
    val maxFileBytes: Long,
)
