/*
 * AttachmentSlot.kt
 * Inly Android · Services · Сообщения
 *
 * Что делает: место под вложение на сервере — его id и наибольший размер части.
 * Зачем: файл грузится частями по порядку, размер части задаёт сервер (768 КБ, потому что nginx пускает тело ≤ 1 МБ).
 * Связи: возвращает AttachmentsBackend.create; использует загрузка в MessagesAttachments.
 */

package chat.inly.messenger.services.messages

/**
 * Место под вложение.
 *
 * @property id id вложения на сервере.
 * @property partBytes наибольший размер части, байт.
 */
internal data class AttachmentSlot(val id: String, val partBytes: Int)
