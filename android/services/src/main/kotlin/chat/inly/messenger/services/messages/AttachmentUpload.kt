/*
 * AttachmentUpload.kt
 * Inly Android · Services · Сообщения
 *
 * Что делает: описание вложения для создания загрузки — контакт и свойства файла.
 * Зачем: сервер заранее проверяет размер, квоту и блок, а тип файла сверяет по сигнатуре на последней части.
 * Связи: собирает MessagesAttachments из ChatAttachment; отправляет AttachmentsBackend.create.
 */

package chat.inly.messenger.services.messages

import chat.inly.messenger.models.messages.ChatAttachment

/**
 * Вложение для создания загрузки.
 *
 * @property contactId контакт, которому файл.
 * @property attachment вложение: вид, тип, имя, размер, длительность и размеры кадра.
 * @property encrypted файл — шифротекст (C-0049): сервер не проверяет сигнатуру.
 */
internal data class AttachmentUpload(
    val contactId: String,
    val attachment: ChatAttachment,
    val encrypted: Boolean = false,
)
