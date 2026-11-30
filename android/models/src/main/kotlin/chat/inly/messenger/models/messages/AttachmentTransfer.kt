/*
 * AttachmentTransfer.kt
 * Inly Android · Models · Сообщения
 *
 * Что делает: говорит, что сейчас происходит с файлом вложения: ничего, загрузка на сервер или скачивание.
 * Зачем: пузырь показывает кольцо прогресса только во время передачи, а повторное скачивание не начинается поверх
 * идущего.
 * Связи: поле ChatAttachment; меняет MessagesService; аналог на iOS — ChatAttachment.Transfer.
 */

package chat.inly.messenger.models.messages

/** Передача файла вложения. */
public enum class AttachmentTransfer {
    /** Ничего не передаётся. */
    IDLE,

    /** Своё вложение грузится на сервер. */
    UPLOADING,

    /** Чужое вложение скачивается. */
    DOWNLOADING,
}
