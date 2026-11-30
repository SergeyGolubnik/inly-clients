/*
 * InlySubtitleLine.kt
 * Inly Android · Кит «Sova» · Компоненты · Звонок
 *
 * Что делает: описывает строку субтитров для показа — номер, говорящий, текст, моя ли речь.
 * Зачем: кит не знает моделей звонка, ему подают готовые подписи; номер нужен, чтобы список обновлял строку на месте.
 * Связи: подают CallActiveView (features/communication); рисует InlyCallSubtitles.
 */

package chat.inly.messenger.designsystem.components.call

import androidx.compose.runtime.Immutable

/**
 * Строка субтитров для показа.
 *
 * @property id номер строки: по нему список обновляет строку на месте.
 * @property speaker подпись говорящего («Вы», имя собеседника).
 * @property text текст перевода.
 * @property isMine моя речь: пузырь в конце строки.
 */
@Immutable
public data class InlySubtitleLine(val id: Int, val speaker: String, val text: String, val isMine: Boolean)
