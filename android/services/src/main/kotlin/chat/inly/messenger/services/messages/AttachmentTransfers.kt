/*
 * AttachmentTransfers.kt
 * Inly Android · Services · Сообщения
 *
 * Что делает: передача вложений и голосовых: скачать чужой файл и подтвердить серверу «сохранил», файлы вложений.
 * Зачем: файл — только на телефонах собеседников, на сервере — до подтверждения (ADR-0037 iOS); экран показывает кольцо
 * прогресса по состоянию вложения в истории.
 * Связи: реализует AttachmentTransfersImpl; входит в MessagesService.
 */

package chat.inly.messenger.services.messages

/** Передача вложений. */
public interface AttachmentTransfers {
    /** Файлы вложений на телефоне. */
    public val files: AttachmentFiles

    /** Скачивает чужое вложение сообщения [messageId] и подтверждает серверу «сохранил» (там файл стирается). */
    public suspend fun download(messageId: String, contactId: String)
}
