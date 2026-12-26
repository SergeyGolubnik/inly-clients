/*
 * ChatRowBuilder.kt
 * Inly Android · Features · Общение · Чат
 *
 * Что делает: превращает сообщение в строку ленты: текст, время и «изменено», галочки, «Переслано», имя отправителя
 * группы, цитата ответа, реакции, подпись ошибки, вложение, упоминания участников и правила «что можно»; у исчезающего
 * (C-0068) — значок таймера у времени и цитата «Сообщение исчезло» на исчезнувший ответ; у опроса (C-0070) — карточка
 * с вариантами, долями и правами закрыть опрос или отменить голос; у стикера (C-0072) — ссылка на набор и правила без
 * «Изменить» и «Копировать».
 * Зачем: форматирование и правила — не в экране (ADR-0009 iOS), проверяются тестом; те же правила, что у iOS
 * (`ChatMessageRow.init`).
 * Связи: ChatMessage (:models), ChatPollUi, ChatMessageRow, ChatFormat, ChatFailureDisplay; строку строит
 * ChatTimelineBuilder.
 */

package chat.inly.messenger.features.communication.chat.presentation

import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.designsystem.components.communication.InlyMessageStatus
import chat.inly.messenger.features.communication.chat.model.ChatMessageRow
import chat.inly.messenger.features.communication.chat.model.ChatPollUi
import chat.inly.messenger.features.communication.chat.model.ChatReactionChip
import chat.inly.messenger.models.groups.GroupChat
import chat.inly.messenger.models.messages.ChatMessage
import chat.inly.messenger.models.messages.MessageDelivery
import chat.inly.messenger.models.messages.MessagesTuning
import chat.inly.messenger.services.messages.MessageFailure
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlin.math.roundToInt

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
    val rules = rules(context)
    // Вложение: удалённого нет; картинка превью ссылки рисуется карточкой, а не фотографией (C-0053).
    val picture = if (deleted) null else attachment?.toUi()
    // Стикер: удалённого нет — пузырь показывает «Сообщение удалено» (C-0072).
    val sticker = displaySticker
    return ChatMessageRow(
        id = id,
        isMine = outgoing,
        text = if (deleted) UiText.Res(R.string.chat_message_deleted) else UiText.Raw(shown.orEmpty()),
        meta = metaOf(context),
        status = ownStatus(),
        statusLabel = ownStatusLabel(),
        header = if (forwarded && !deleted) UiText.Res(R.string.chat_message_forwarded) else null,
        quoteTitle = quote.title,
        quoteText = quote.text,
        replyToId = quote.replyToId,
        reaction = pairReaction(context),
        footnote = footnote(MessageFailure.fromCode(failureCode), context.maxFileBytes),
        footnoteIsError = outgoing && delivery == MessageDelivery.FAILED && !waitingForNetwork,
        isDeleted = deleted,
        copyText = if (deleted || sticker != null || !canTravel) null else shown,
        attachment = picture.takeUnless { attachmentIsLinkImage },
        canReply = rules.canReply,
        canEdit = rules.canEdit,
        canDeleteForEveryone = rules.canDeleteForEveryone,
        canRetry = rules.canRetry,
        canReact = rules.canReact,
        highlighted = view.highlighted,
        isPinned = view.isPinned,
        canPin = !context.isGroup || context.canManage,
        canReport = rules.canReport,
        senderName = if (outgoing) null else context.senderName(this),
        senderMemberId = senderMemberId,
        reactions = chips(context),
        // Упоминания — только годные для показанного текста (ядро уже проверило отрезки).
        mentions = displayMentions.toImmutableList(),
        mentionsMe = mentions(context.myMemberId),
        linkPreview = linkCard(),
        linkImage = picture.takeIf { attachmentIsLinkImage },
        poll = pollCard(context),
        canClosePoll = rules.canClosePoll,
        canRetractPoll = rules.canRetractPoll,
        // Стикер пересылается ссылкой на набор, без перезаливки (ADR-079 п.4).
        canForward = canTravel && arrivalMark == null && sos == null,
        sticker = sticker,
        arrival = arrivalCard(context),
        sos = sosCard(context),
        location = locationCard(context),
    )
}

/** Статус есть только у своего сообщения. */
private fun ChatMessage.ownStatus(): InlyMessageStatus = if (outgoing) statusOf() else InlyMessageStatus.NONE

/** Подпись статуса своего сообщения. */
private fun ChatMessage.ownStatusLabel() = if (outgoing) statusLabel() else null

/**
 * Содержимое можно копировать: опрос живёт в своей группе, у геопозиции в тексте лишь запасная подпись (C-0118).
 * Отметку и геопозицию ещё и не пересылают: это слова и место конкретного человека (ADR-104, ADR-105).
 */
private val ChatMessage.canTravel: Boolean get() = poll == null && location == null

/** Карточка превью ссылки: только превью, годное для текста (ядро уже проверило ссылку — `displayLinkPreview`). */
private fun ChatMessage.linkCard(): ChatMessageRow.ChatLinkPreviewUi? {
    if (deleted) return null
    // Годное превью текста; картинка превью приходит вложением этого же сообщения.
    val preview = displayLinkPreview ?: return null
    return ChatMessageRow.ChatLinkPreviewUi(
        url = preview.url,
        title = preview.title.orEmpty().ifBlank { preview.site ?: hostOf(preview.url) },
        description = preview.description?.takeIf(String::isNotBlank),
        site = preview.site?.takeIf(String::isNotBlank) ?: hostOf(preview.url),
    )
}

/** Хост ссылки [url] без схемы, пути и запроса: «example.org» (карточка и плашка превью, C-0053). */
internal fun hostOf(url: String): String =
    url.substringAfter("://").substringBefore('/').substringBefore('?').substringBefore('#')

/**
 * Карточка опроса (C-0070): доли считаются от числа проголосовавших, итог показывается после своего голоса, после
 * закрытия и автору — всегда (ADR-077 п.5). Удалённого и отложенного опроса карточки нет, голосовать в них нельзя.
 */
private fun ChatMessage.pollCard(context: RowContext): ChatPollUi? {
    // Удалённый опрос карточки не имеет: пузырь показывает «Сообщение удалено».
    if (deleted) return null
    // Опрос сообщения; сообщение без опроса — карточки нет.
    val source = poll ?: return null
    // Число голосов за каждый вариант и сколько участников проголосовало.
    val counts = source.counts
    val voters = source.voters
    // Мой выбор: свои варианты отмечены в карточке.
    val mine = source.choicesOf(context.myMemberId).toSet()
    return ChatPollUi(
        question = source.question,
        options = source.options.mapIndexed { index, text ->
            ChatPollUi.Option(
                text = text,
                count = counts[index],
                percent = percentOf(counts[index], voters),
                mine = index in mine,
            )
        }.toImmutableList(),
        multi = source.multi,
        anon = source.anon,
        closed = source.closed,
        votersCount = voters,
        showResults = source.showsResults(context.myMemberId, outgoing),
        // Голосовать нельзя в закрытом, удалённом и ещё не доставленном (отложенном) опросе.
        canVote = !source.closed && !deleted && deliverAt == null,
        // Закрыть может только автор опроса (groups.md § «Опросы»).
        canClose = outgoing && !source.closed,
    )
}

/** Доля голосов [count] от [voters] целыми процентами; голосов нет — `0`. */
private fun percentOf(count: Int, voters: Int): Int =
    if (voters == 0) 0 else (count * PERCENT / voters.toFloat()).roundToInt()

/** Сводка реакций группы: по эмодзи — сколько участников и моя ли; в личном чате пусто. */
private fun ChatMessage.chips(context: RowContext): ImmutableList<ChatReactionChip> {
    // Мой member_id: без него это личный чат.
    val me = context.myMemberId ?: return persistentListOf()
    return memberReactions.entries
        .groupBy({ entry -> entry.value }, { entry -> entry.key })
        .map { (emoji, members) -> ChatReactionChip(emoji, members.size, mine = me in members) }
        .toImmutableList()
}

/** Время сообщения и «изменено»; у исчезающего перед временем — значок таймера (C-0068). */
private fun ChatMessage.metaOf(context: RowContext): UiText {
    // Время сообщения в языке и поясе телефона.
    val time = ChatFormat.time(createdAt, context.locale, context.zone)
    // Исчезающее и не удалённое — время со значком таймера.
    val shown = if (disappearS != null && !deleted) TIMER_MARK + time else time
    // Точка обновляется правкой: «изменено» тут ничего не значит.
    val edited = editedAt != null && !deleted && location == null
    return if (edited) UiText.Res(R.string.chat_message_metaEdited, shown) else UiText.Raw(shown)
}

/** Цитата ответа: у удалённого сообщения её нет; ответ на исчезнувшее — «Сообщение исчезло» (C-0068). */
private fun ChatMessage.quoteOf(replied: ChatMessage?, context: RowContext): RowQuote {
    if (deleted) return RowQuote(null, null, null)
    return when {
        replied != null -> RowQuote(
            title = if (replied.outgoing) UiText.Res(R.string.chat_you) else context.peerName,
            text = replied.quote(),
            replyToId = replied.id,
        )
        // Ответ на уже исчезнувшее сообщение исчезающего чата: исходного нет, показывает «Сообщение исчезло».
        replyTo != null && disappearS != null -> RowQuote(
            title = null,
            text = UiText.Res(R.string.chat_message_vanished),
            replyToId = replyTo,
        )
        else -> RowQuote(null, null, null)
    }
}

/** Правила «что можно» по сообщению; в группе права админа открывают чужое сообщение для удаления и жалобы. */
private fun ChatMessage.rules(context: RowContext): RowRules {
    // Принято сервером и не удалено.
    val sent = delivery == MessageDelivery.SENT && !deleted
    // Права опроса: закрыть свой открытый, отозвать свой голос (C-0070).
    val (canClosePoll, canRetractPoll) = pollRules(context, sent)
    return RowRules(
        canReply = sent,
        // Правка опроса не предусмотрена: вопрос и варианты зафиксированы при отправке (ADR-077 п.7); стикер — тоже:
        // у него нет подписи (ADR-079 п.4).
        canEdit = outgoing && sent && !isCard && (text != null || attachment == null),
        canDeleteForEveryone = sent && (outgoing || context.isGroup && context.canManage),
        // Просроченную трансляцию повторять незачем.
        canRetry = outgoing && delivery == MessageDelivery.FAILED && location?.ended != true &&
            MessageFailure.fromCode(failureCode).isRetryable,
        canReact = sent,
        canReport = !outgoing && sent && context.isGroup,
        canClosePoll = canClosePoll,
        canRetractPoll = canRetractPoll,
    )
}

/** Содержимое карточкой: правки текста у него нет. */
private val ChatMessage.isCard: Boolean
    get() = poll != null || sticker != null || attachment?.stickerEmoji != null ||
        arrivalMark != null || location != null || sos != null

/** Правила опроса: автор закрывает свой открытый, проголосовавший отзывает свой голос. */
private fun ChatMessage.pollRules(context: RowContext, sent: Boolean): Pair<Boolean, Boolean> {
    // Открытый опрос: закрытый голосов больше не принимает.
    val active = poll?.takeIf { !it.closed } ?: return false to false
    return (sent && outgoing) to (sent && active.choicesOf(context.myMemberId).isNotEmpty())
}

/** Цитата сообщения: начало текста, название вложения или «Сообщение удалено». */
private fun ChatMessage.quote(): UiText? = when {
    deleted -> UiText.Res(R.string.chat_message_deleted)
    displayArrival != null -> UiText.Raw(displayArrival?.phrase.orEmpty())
    displayText != null -> UiText.Raw(snippet(displayText.orEmpty()))
    else -> attachment?.kindTitle()
}

/** Галочки своего сообщения. */
private fun ChatMessage.statusOf(): InlyMessageStatus = when (delivery) {
    MessageDelivery.SENDING -> InlyMessageStatus.SENDING
    MessageDelivery.FAILED -> if (waitingForNetwork) InlyMessageStatus.SENDING else InlyMessageStatus.FAILED
    MessageDelivery.SENT -> when {
        readAt != null -> InlyMessageStatus.READ
        deliveredAt != null -> InlyMessageStatus.DELIVERED
        else -> InlyMessageStatus.SENT
    }
}

/** Сервис повторит доставку сам, когда восстановится соединение. */
private val ChatMessage.waitingForNetwork: Boolean
    get() = sealedOnly && location?.ended != true &&
        delivery == MessageDelivery.FAILED && failureCode == MessageFailure.NETWORK.code

/** Подпись для TalkBack и видимый статус своей быстрой фразы. */
private fun ChatMessage.statusLabel(): UiText = UiText.Res(
    when (statusOf()) {
        InlyMessageStatus.SENDING -> if (waitingForNetwork) {
            R.string.chat_arrival_waiting
        } else {
            R.string.chat_status_sending
        }
        InlyMessageStatus.FAILED -> R.string.chat_status_failed
        InlyMessageStatus.READ -> if (sealedOnly && GroupChat.isGroup(contactId)) {
            R.string.chat_arrival_readGroup
        } else {
            R.string.chat_status_read
        }
        InlyMessageStatus.DELIVERED -> R.string.chat_status_delivered
        else -> R.string.chat_status_sent
    },
)

/** Для отметки и геопозиции статус всегда виден словами. Для остальных сообщений показываем только причину отказа. */
private fun ChatMessage.footnote(failure: MessageFailure, maxFileBytes: Long): UiText? = when {
    outgoing && sealedOnly && !deleted && (waitingForNetwork || delivery != MessageDelivery.FAILED) -> statusLabel()
    outgoing && delivery == MessageDelivery.FAILED -> failure.sendText(maxFileBytes)
    else -> null
}

/** Реакции пары (моя и собеседника) одной строкой; в группе — `null`: там сводка участников. */
private fun ChatMessage.pairReaction(context: RowContext): String? {
    if (context.isGroup) return null
    return listOfNotNull(reactionPeer, reactionMine).joinToString("").ifEmpty { null }
}

/** Значок таймера перед временем исчезающего сообщения (C-0068): символ, а не строка интерфейса. */
private const val TIMER_MARK = "⏱ "

/** Процентов в целом: доля варианта опроса считается в процентах (C-0070). */
private const val PERCENT = 100
