/*
 * MessagesService.kt
 * Inly Android · Services · Сообщения
 *
 * Что делает: объединяет сообщения «Общения» для экранов: жизненный цикл и лента, отправка, действия с сообщением,
 * передача вложений.
 * Зачем: ViewModel зависит от одного интерфейса (или от нужной его части), а сеть, токен устройства, история и канал
 * скрыты внутри.
 * Связи: реализует BackendMessagesService; пользуются экраны «Чаты» и чат; аналог на iOS — MessagesService.swift.
 */

package chat.inly.messenger.services.messages

/** Сообщения «Общения». */
public interface MessagesService : MessagesSession, MessageSender, PollSender, MessageActions, AttachmentTransfers
