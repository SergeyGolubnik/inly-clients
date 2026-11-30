/*
 * ChatRowBuilder.kt
 * Inly Android · Features · Общение · Чат
 *
 * Что делает: превращает сообщение в строку ленты: текст, время и «изменено», галочки, «Переслано», цитата ответа,
 * реакции, подпись ошибки, вложение и правила «что можно».
 * Зачем: форматирование и правила — не в экране (ADR-0009 iOS), проверяются тестом; те же правила, что у iOS
 * (`ChatMessageRow.init`).
 * Связи: ChatMessage (:models), ChatMessageRow, ChatFormat, ChatFailureDisplay; пользуется ChatTimelineBuilder.
 */

package chat.inly.messenger.features.communication.chat.presentation

import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.designsystem.components.communication.InlyMessageStatus
import chat.inly.messenger.features.communication.chat.model.ChatMessageRow
import chat.inly.messenger.models.messages.ChatMessage
import chat.inly.messenger.models.messages.MessageDelivery
import chat.inly.messenger.models.messages.MessagesTuning
import chat.inly.messenger.services.messages.MessageFailure

/** Начало текста для цитаты и превью: одна строка, не длиннее [MessagesTuning.QUOTE_LENGTH]. */
internal fun snippet(text: String): String {
    // Одна строка.
    val line = text.replace('\n', ' ')
    return if (line.length > MessagesTuning.QUOTE_LENGTH) line.take(MessagesTuning.QUOTE_LENGTH) + "…" else line
}

/** Строка ленты по сообщению. [replied] — сообщение, на которое ответ; [view] — вид, зависящий от экрана. */
internal fun ChatMessage.toRow(context: RowContext, replied: ChatMessage?, view: RowView): ChatMessageRow {
    // Текст сообщения; цитата; правила.
    val shown = text
    val quote = quoteOf(replied, context)
    val rules = rules()
    return ChatMessageRow(
        id = id,
        isMine = outgoing,
        text = if (deleted) UiText.Res(R.string.chat_message_deleted) else UiText.Raw(shown.orEmpty()),
        meta = metaOf(context),
        status = if (outgoing) statusOf() else InlyMessageStatus.NONE,
        statusLabel = if (outgoing) statusLabel() else null,
        header = if (forwarded && !deleted) UiText.Res(R.string.chat_message_forwarded) else null,
        quoteTitle = quote.title,
        quoteText = quote.text,
        replyToId = quote.replyToId,
        reaction = listOfNotNull(reactionPeer, reactionMine).joinToString("").ifEmpty { null },
        footnote = footnote(MessageFailure.fromCode(failureCode), context.maxFileBytes),
        footnoteIsError = outgoing && delivery == MessageDelivery.FAILED,
        isDeleted = deleted,
        copyText = if (deleted) null else shown,
        attachment = if (deleted) null else attachment?.toUi(),
        canReply = rules.canReply,
        canEdit = rules.canEdit,
        canDeleteForEveryone = rules.canDeleteForEveryone,
        canRetry = rules.canRetry,
        canReact = rules.canReact,
        highlighted = view.highlighted,
        isPinned = view.isPinned,
    )
}

/** Время сообщения и «изменено». */
private fun ChatMessage.metaOf(context: RowContext): UiText {
    // Время сообщения в языке и поясе телефона.
    val time = ChatFormat.time(createdAt, context.locale, context.zone)
    return if (editedAt != null && !deleted) UiText.Res(R.string.chat_message_metaEdited, time) else UiText.Raw(time)
}

/** Цитата ответа: у удалённого сообщения её нет. */
private fun ChatMessage.quoteOf(replied: ChatMessage?, context: RowContext): RowQuote {
    if (replied == null || deleted) return RowQuote(null, null, null)
    return RowQuote(
        title = if (replied.outgoing) UiText.Res(R.string.chat_you) else context.peerName,
        text = replied.quote(),
        replyToId = replied.id,
    )
}

/** Правила «что можно» по сообщению. */
private fun ChatMessage.rules(): RowRules {
    // Принято сервером и не удалено.
    val sent = delivery == MessageDelivery.SENT && !deleted
    return RowRules(
        canReply = sent,
        canEdit = outgoing && sent && (text != null || attachment == null),
        canDeleteForEveryone = outgoing && sent,
        canRetry = outgoing && delivery == MessageDelivery.FAILED && MessageFailure.fromCode(failureCode).isRetryable,
        canReact = sent,
    )
}

/** Цитата сообщения: начало текста, название вложения или «Сообщение удалено». */
private fun ChatMessage.quote(): UiText? = when {
    deleted -> UiText.Res(R.string.chat_message_deleted)
    displayText != null -> UiText.Raw(snippet(displayText.orEmpty()))
    else -> attachment?.kind?.title()
}

/** Галочки своего сообщения. */
private fun ChatMessage.statusOf(): InlyMessageStatus = when (delivery) {
    MessageDelivery.SENDING -> InlyMessageStatus.SENDING
    MessageDelivery.FAILED -> InlyMessageStatus.FAILED
    MessageDelivery.SENT -> when {
        readAt != null -> InlyMessageStatus.READ
        deliveredAt != null -> InlyMessageStatus.DELIVERED
        else -> InlyMessageStatus.SENT
    }
}

/** Подпись галочек для TalkBack. */
private fun ChatMessage.statusLabel(): UiText = UiText.Res(
    when (statusOf()) {
        InlyMessageStatus.SENDING -> R.string.chat_status_sending
        InlyMessageStatus.FAILED -> R.string.chat_status_failed
        InlyMessageStatus.READ -> R.string.chat_status_read
        InlyMessageStatus.DELIVERED -> R.string.chat_status_delivered
        else -> R.string.chat_status_sent
    },
)

/** Подпись под пузырём: причина «не отправлено»; `null` — подписи нет. */
private fun ChatMessage.footnote(failure: MessageFailure, maxFileBytes: Long): UiText? = when {
    outgoing && delivery == MessageDelivery.FAILED -> failure.sendText(maxFileBytes)
    else -> null
}
