/*
 * FakeMessagesService.kt
 * Inly Android · Services · Тестовые фейки
 *
 * Что делает: сообщения в памяти для тестов ViewModel: состояние задаётся тестом, каждый вызов записывается, отказ
 * любой операции задаётся полем.
 * Зачем: ViewModel чата и списка «Чаты» проверяются без сети, диска и канала.
 * Связи: подменяет MessagesService; боевая реализация — BackendMessagesService (внутри :services).
 */

package chat.inly.messenger.services.testing

import chat.inly.messenger.models.messages.ArrivalKind
import chat.inly.messenger.models.messages.ChatAttachment
import chat.inly.messenger.models.messages.ChatLocation
import chat.inly.messenger.models.messages.ChatMention
import chat.inly.messenger.models.messages.ChatSticker
import chat.inly.messenger.models.messages.LinkPreview
import chat.inly.messenger.services.messages.AttachmentFiles
import chat.inly.messenger.services.messages.MessageFailure
import chat.inly.messenger.services.messages.MessagesService
import chat.inly.messenger.services.messages.MessagesState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Сообщения в памяти.
 *
 * @property files папка вложений: по умолчанию пустая в памяти.
 */
@Suppress("TooManyFunctions") // фейк повторяет все функции интерфейса MessagesService
public class FakeMessagesService(override val files: AttachmentFiles = FakeAttachmentFiles()) : MessagesService {
    /** Состояние; тест может задать его напрямую. */
    public val mutableState: MutableStateFlow<MessagesState> = MutableStateFlow(MessagesState())

    /** Состояние только для чтения. */
    override val state: StateFlow<MessagesState> = mutableState

    /** Отправленные тексты: контакт, текст, ответ, «переслано». */
    public val sentTexts: MutableList<SentText> = mutableListOf()

    /** Отправленные вложения. */
    public val sentAttachments: MutableList<SentAttachment> = mutableListOf()

    /** Чат, открытый на экране сейчас. */
    public var openChat: String? = null
        private set

    /** Отказ отправки; `null` — принимает. */
    public var sendFailure: MessageFailure? = null

    /** Отказ любого другого действия; `null` — удаётся. */
    public var actionFailure: MessageFailure? = null

    /** Журнал действий: `имя:аргументы`. */
    public val calls: MutableList<String> = mutableListOf()

    /** Голосовые, которые можно перевести. */

    /**
     * Отправленный текст.
     *
     * @property contactId контакт.
     * @property text текст.
     * @property replyTo ответ на.
     * @property forwarded переслано.
     * @property mentions упоминания группы (C-0052).
     * @property linkPreview превью ссылки (C-0053).
     */
    public data class SentText(
        val contactId: String,
        val text: String,
        val replyTo: String?,
        val forwarded: Boolean,
        val mentions: List<ChatMention> = emptyList(),
        val linkPreview: LinkPreview? = null,
    )

    /**
     * Отправленное вложение.
     *
     * @property contactId контакт.
     * @property attachment вложение.
     * @property caption подпись.
     * @property replyTo ответ на.
     * @property forwarded переслано.
     * @property linkPreview превью ссылки (C-0053).
     */
    public data class SentAttachment(
        val contactId: String,
        val attachment: ChatAttachment,
        val caption: String,
        val replyTo: String?,
        val forwarded: Boolean,
        val linkPreview: LinkPreview? = null,
    )

    /** Включение. */
    override fun activate() {
        calls += "activate"
    }

    /** Выключение. */
    override fun deactivate() {
        calls += "deactivate"
    }

    /** Лента. */
    override suspend fun sync() {
        calls += "sync"
    }

    /** Открытый чат. */
    override fun openChat(contactId: String?) {
        openChat = contactId
        calls += "openChat:$contactId"
    }

    /** «Печатает…». */
    override fun userTyped(contactId: String) {
        calls += "typed:$contactId"
    }

    /** Очистка чата. */
    override fun clearChat(contactId: String) {
        calls += "clear:$contactId"
    }

    /** Оставить только чаты контактов. */
    override fun keepOnly(contactIds: Set<String>) {
        calls += "keepOnly:${contactIds.sorted()}"
    }

    /** Стереть всё. */
    override suspend fun eraseAll() {
        calls += "eraseAll"
    }

    /** Размер файлов вложений, задаётся тестом. */
    public var filesSize: Long = 0L

    /** Размер файлов вложений. */
    override fun localFilesSize(): Long = filesSize

    /** Удалить файлы вложений: размер обнуляется. */
    override fun forgetLocalFiles() {
        calls += "forgetLocalFiles"
        filesSize = 0L
    }

    /** Быстрая фраза с явным адресатом. */
    override suspend fun sendArrival(text: String, contactId: String, kind: ArrivalKind): MessageFailure? {
        calls += "arrival:$contactId"
        return send(text, contactId)
    }

    /** Геопозиция с явным адресатом. */
    override suspend fun sendLocation(
        text: String,
        contactId: String,
        location: ChatLocation,
        onQueued: (String) -> Unit,
    ): MessageFailure? {
        calls += "location:$contactId"
        return send(text, contactId)
    }

    /** Отправка текста. */
    override suspend fun send(
        text: String,
        contactId: String,
        replyTo: String?,
        forwarded: Boolean,
        mentions: List<ChatMention>,
        linkPreview: LinkPreview?,
    ): MessageFailure? {
        sentTexts += SentText(contactId, text.trim(), replyTo, forwarded, mentions, linkPreview)
        return sendFailure
    }

    /** Отправка вложения. */
    override suspend fun sendAttachment(
        attachment: ChatAttachment,
        caption: String,
        contactId: String,
        replyTo: String?,
        forwarded: Boolean,
        linkPreview: LinkPreview?,
    ): MessageFailure? {
        sentAttachments += SentAttachment(contactId, attachment, caption.trim(), replyTo, forwarded, linkPreview)
        return sendFailure
    }

    /** Отложенный текст (C-0069): записывается в [sentTexts] и вызов с временем — в [calls]. */
    override suspend fun sendLater(
        text: String,
        contactId: String,
        deliverAt: Long,
        replyTo: String?,
        mentions: List<ChatMention>,
        linkPreview: LinkPreview?,
    ): MessageFailure? {
        calls += "sendLater:$contactId:$deliverAt"
        sentTexts += SentText(contactId, text.trim(), replyTo, false, mentions, linkPreview)
        return sendFailure
    }

    /** Отложенное вложение (C-0069). */
    override suspend fun sendAttachmentLater(
        attachment: ChatAttachment,
        caption: String,
        contactId: String,
        deliverAt: Long,
        replyTo: String?,
    ): MessageFailure? {
        calls += "sendAttachmentLater:$contactId:$deliverAt"
        sentAttachments += SentAttachment(contactId, attachment, caption.trim(), replyTo, false, null)
        return sendFailure
    }

    /** Перенос отложенного (C-0069); `null` — отправить сейчас. */
    override suspend fun reschedule(messageId: String, contactId: String, deliverAt: Long?): MessageFailure? {
        calls += "reschedule:$messageId:$deliverAt"
        return actionFailure
    }

    /** Опрос (C-0070): `"sendPoll:<чат>:<вопрос>:<варианты через |>:<multi>:<anon>"`. */
    override suspend fun sendPoll(
        question: String,
        options: List<String>,
        multi: Boolean,
        anon: Boolean,
        contactId: String,
        deliverAt: Long?,
    ): MessageFailure? {
        calls += "sendPoll:$contactId:$question:${options.joinToString("|")}:$multi:$anon"
        return sendFailure
    }

    /**
     * Стикер (C-0072): `"sendSticker:<набор>/<стикер>:<чат>:<ответ>:<переслано>"`; `deliverAt` — в записи, если задан.
     */
    override suspend fun sendSticker(
        sticker: ChatSticker,
        contactId: String,
        replyTo: String?,
        forwarded: Boolean,
        deliverAt: Long?,
    ): MessageFailure? {
        calls += "sendSticker:${sticker.pack}/${sticker.id}:$contactId:$replyTo:$forwarded"
        if (deliverAt != null) calls += "sendStickerAt:$deliverAt"
        return sendFailure
    }

    /** Голос (C-0070): `"vote:<опрос>:<номера через ,>"`. */
    override suspend fun vote(
        contactId: String,
        pollId: String,
        choices: List<Int>,
        myMemberId: String,
    ): MessageFailure? {
        calls += "vote:$pollId:${choices.joinToString(",")}"
        return actionFailure
    }

    /** Закрытие опроса (C-0070): `"closePoll:<опрос>"`. */
    override suspend fun closePoll(contactId: String, pollId: String, myMemberId: String): MessageFailure? {
        calls += "closePoll:$pollId"
        return actionFailure
    }

    /** Повтор. */
    override suspend fun retry(messageId: String, contactId: String): MessageFailure? {
        calls += "retry:$messageId"
        return sendFailure
    }

    /** Таймеры исчезающих по чатам (C-0068); тест может задать напрямую. */
    public val timers: MutableMap<String, Int> = mutableMapOf()

    /** Таймер чата: из [timers], иначе выключен. */
    override fun disappearTimer(contactId: String): Int = timers[contactId] ?: 0

    /** Смена таймера: записывается вызов, при успехе таймер меняется. */
    override suspend fun setDisappearTimer(contactId: String, seconds: Int): MessageFailure? {
        calls += "timer:$contactId:$seconds"
        if (sendFailure == null) timers[contactId] = seconds
        return sendFailure
    }

    /** Правка. */
    override suspend fun edit(messageId: String, contactId: String, text: String): MessageFailure? {
        calls += "edit:$messageId:$text"
        return actionFailure
    }

    /** Удаление у себя. */
    override fun deleteForMe(messageId: String, contactId: String) {
        calls += "deleteForMe:$messageId"
    }

    /** Удаление у всех. */
    override suspend fun deleteForEveryone(messageId: String, contactId: String): MessageFailure? {
        calls += "deleteForEveryone:$messageId"
        return actionFailure
    }

    /** Реакция. */
    override suspend fun react(messageId: String, contactId: String, emoji: String) {
        calls += "react:$messageId:$emoji"
    }

    /** Закреп. */
    override suspend fun pin(messageId: String, contactId: String, pinned: Boolean) {
        calls += "pin:$messageId:$pinned"
    }

    /** «Открепить все». */
    override suspend fun unpinAll(contactId: String) {
        calls += "unpinAll:$contactId"
    }

    /** Скачивание. */
    override suspend fun download(messageId: String, contactId: String) {
        calls += "download:$messageId"
    }
}
