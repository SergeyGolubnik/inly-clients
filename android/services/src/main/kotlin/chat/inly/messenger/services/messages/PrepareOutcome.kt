/*
 * PrepareOutcome.kt
 * Inly Android · Services · Сообщения
 *
 * Что делает: итог подготовки вложения к отправке — готовое вложение (файл уже в папке вложений) или причина отказа.
 * Зачем: окно «Отправить» открывается только для готового вложения; отказ показывается сразу в чате.
 * Связи: возвращает AttachmentPreparer; принимает ViewModel чата.
 */

package chat.inly.messenger.services.messages

import chat.inly.messenger.models.messages.ChatAttachment

/** Итог подготовки вложения. */
public sealed interface PrepareOutcome {
    /**
     * Вложение готово: файл лежит в папке вложений.
     *
     * @property attachment вложение для отправки.
     */
    public data class Ready(val attachment: ChatAttachment) : PrepareOutcome

    /**
     * Подготовить не удалось.
     *
     * @property reason причина.
     */
    public data class Failed(val reason: PrepareFailure) : PrepareOutcome
}
