/*
 * InlyAttachmentLabels.kt
 * Inly Android · Кит «Sova» · Компоненты · Общение
 *
 * Что делает: готовые подписи вложения: «Скачать», «Играть», «Пауза» (для TalkBack) и «Файл недоступен».
 * Зачем: кит не держит строк (ADR-0009): тексты приходят из экрана, который их локализует.
 * Связи: поле InlyAttachmentModel; читает InlyAttachmentView; строки `chat_attach_download`, `chat_voice_play`,
 * `chat_voice_pause`, `chat_attach_gone`.
 */

package chat.inly.messenger.designsystem.components.communication

import androidx.compose.runtime.Immutable

/**
 * Подписи вложения.
 *
 * @property download «Скачать».
 * @property play «Играть».
 * @property pause «Пауза».
 * @property gone «Файл недоступен».
 */
@Immutable
public data class InlyAttachmentLabels(
    val download: String = "",
    val play: String = "",
    val pause: String = "",
    val gone: String = "",
)
