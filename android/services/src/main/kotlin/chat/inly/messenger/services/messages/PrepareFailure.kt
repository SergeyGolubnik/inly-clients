/*
 * PrepareFailure.kt
 * Inly Android · Services · Сообщения
 *
 * Что делает: перечисляет причины, по которым выбранный файл нельзя подготовить к отправке: не читается, больше
 * предела сервера, тип не поддерживается.
 * Зачем: чат показывает свой текст по причине (`chat_attach_failurePrepare`, `chat_attach_failureTooLarge`,
 * `chat_attach_failureType`), не дожидаясь отказа сервера.
 * Связи: возвращает AttachmentPreparer в PrepareOutcome.Failed; показывает ChatNoticeDisplay.
 */

package chat.inly.messenger.services.messages

/** Причина отказа подготовки вложения. */
public enum class PrepareFailure {
    /** Файл не читается или пуст. */
    UNREADABLE,

    /** Файл больше предела сервера. */
    TOO_LARGE,

    /** Тип файла не поддерживается сервером (видео не в MP4, например). */
    UNSUPPORTED,
}
