/*
 * MessagesSession.kt
 * Inly Android · Services · Сообщения
 *
 * Что делает: жизненный цикл сообщений: состояние, включение при выходе на передний план, лента, открытый чат,
 * «печатает…», очистка чата.
 * Зачем: один долгоживущий источник для списка «Чаты», экрана чата и уведомления (ADR-0009 iOS: сеть — не во
 * ViewModel).
 * Связи: реализует MessagesSyncer; входит в MessagesService.
 */

package chat.inly.messenger.services.messages

import chat.inly.messenger.models.messages.ChatMessage
import kotlinx.coroutines.flow.StateFlow

/** Жизненный цикл и лента сообщений. */
@Suppress("TooManyFunctions") // по функции на каждое намерение экрана: канал, лента, чат, «печатает…», очистка
public interface MessagesSession {
    /** Состояние сообщений. */
    public val state: StateFlow<MessagesState>

    /** Приложение на переднем плане: канал устройства и лента. */
    public fun activate()

    /** Приложение ушло в фон: канал закрыт, «печатает…» погашено, история записана на диск. */
    public fun deactivate()

    /** Забирает ленту порциями до конца; новые входящие получают квитанции, вложения и автоперевод. */
    public suspend fun sync()

    /** Чат [contactId] открыт на экране (`null` — закрыт): его входящие сразу «прочитаны», пуш не показывается. */
    public fun openChat(contactId: String?)

    /** Пользователь печатает в чате [contactId]: собеседнику уходит «печатает…» не чаще раза в три секунды. */
    public fun userTyped(contactId: String)

    /**
     * Кадр [frame] (JSON) в открытый канал устройства: метки привязанным устройствам (C-0040);
     * канал закрыт — пропадает.
     */
    public fun sendChannelFrame(frame: String) {}

    /** Очищает чат [contactId] у себя: сообщения, файлы и черновик. */
    public fun clearChat(contactId: String)

    /** Оставляет данные только контактов [contactIds]: остальные удалены. */
    public fun keepOnly(contactIds: Set<String>)

    /** Стирает всю историю и файлы вложений на телефоне («Удалить мои данные»). */
    public suspend fun eraseAll()

    /** Сколько места занимают файлы вложений на телефоне, байт («Данные и хранилище»). */
    public fun localFilesSize(): Long

    /** Удаляет файлы вложений на телефоне; пузыри сообщений остаются («Данные и хранилище» → «Очистить»). */
    public fun forgetLocalFiles()

    /** Папка файлов вложений (пакет истории C-0042 читает и пишет файлы); `null` — вложений нет. */
    public val attachmentFiles: AttachmentFiles? get() = null

    /**
     * Сливает перенесённую с телефона историю [chats] (id контакта → сообщения) с имеющейся:
     * что уже есть — не трогает (C-0042).
     */
    public suspend fun importHistory(chats: Map<String, List<ChatMessage>>) {}
}
