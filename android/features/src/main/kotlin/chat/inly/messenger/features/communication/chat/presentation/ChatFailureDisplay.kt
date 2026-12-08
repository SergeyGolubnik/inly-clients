/*
 * ChatFailureDisplay.kt
 * Inly Android · Features · Общение · Чат
 *
 * Что делает: тексты отказов сообщения: подпись «не отправлено» под пузырём (с причиной) и короткое уведомление над
 * композером (перевод, изменение, удаление, вложение); блок собеседника не называется.
 * Зачем: сервис отдаёт причину, текст выбирает слой отображения (ADR-0009 iOS); «Сообщение слишком длинное» и «файл
 * слишком большой» называют предел.
 * Связи: MessageFailure (:services), ChatRowBuilder, ChatViewModel; аналог на iOS — MessageFailure+Display.swift.
 */

package chat.inly.messenger.features.communication.chat.presentation

import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.services.messages.MessageFailure
import chat.inly.messenger.services.messages.PrepareFailure

/** Байт в мегабайте: предел файла в сообщении «Файлы до N МБ». */
private const val BYTES_PER_MB = 1_048_576L

/** Подпись под неотправленным сообщением; [maxFileBytes] — предел файла для сообщения о размере. */
internal fun MessageFailure.sendText(maxFileBytes: Long): UiText = when (this) {
    MessageFailure.PEER_BLOCKED -> UiText.Res(R.string.chat_failure_blocked)
    MessageFailure.PEER_OUTDATED -> UiText.Res(R.string.chat_failure_outdated)
    MessageFailure.PEER_DELETED -> UiText.Res(R.string.chat_failure_deleted)
    MessageFailure.REJECTED, MessageFailure.ATTACHMENT_REJECTED -> UiText.Res(R.string.chat_failure_rejected)
    MessageFailure.TOO_LONG -> UiText.Res(R.string.chat_failure_tooLong)
    MessageFailure.TOO_MANY -> UiText.Res(R.string.chat_failure_tooMany)
    MessageFailure.MESSAGES_OFF -> UiText.Res(R.string.chat_failure_off)
    MessageFailure.ATTACHMENT_TOO_LARGE ->
        UiText.Res(R.string.chat_attach_failureTooLarge, (maxFileBytes / BYTES_PER_MB).toInt())
    MessageFailure.ATTACHMENT_TYPE -> UiText.Res(R.string.chat_attach_failureType)
    MessageFailure.ATTACHMENTS_QUOTA -> UiText.Res(R.string.chat_attach_failureQuota)
    else -> UiText.Res(R.string.chat_failure_retry)
}

/** Короткое уведомление над композером (изменение, удаление, отказ сервера). */
internal fun MessageFailure.noticeText(): UiText = when (this) {
    MessageFailure.REJECTED -> UiText.Res(R.string.chat_failure_rejected)
    MessageFailure.TOO_LONG -> UiText.Res(R.string.chat_failure_tooLong)
    MessageFailure.MESSAGES_OFF -> UiText.Res(R.string.chat_failure_off)
    MessageFailure.BAD_DELIVER_AT -> UiText.Res(R.string.chat_schedule_bad_time)
    MessageFailure.ALREADY_DELIVERED -> UiText.Res(R.string.chat_scheduled_already)
    else -> UiText.Res(R.string.chat_action_failed)
}

/** Уведомление над композером о том, что файл нельзя подготовить; [maxFileBytes] — предел файла. */
internal fun PrepareFailure.noticeText(maxFileBytes: Long): UiText = when (this) {
    PrepareFailure.TOO_LARGE -> UiText.Res(R.string.chat_attach_failureTooLarge, (maxFileBytes / BYTES_PER_MB).toInt())
    PrepareFailure.UNSUPPORTED -> UiText.Res(R.string.chat_attach_failureType)
    PrepareFailure.UNREADABLE -> UiText.Res(R.string.chat_attach_failurePrepare)
}
