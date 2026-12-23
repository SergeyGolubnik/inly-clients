/*
 * ChatMessageRow.kt
 * Inly Android · Features · Общение · Чат
 *
 * Что делает: сообщение ленты, готовое для пузыря и меню долгого касания: текст, время и «изменено», галочки с
 * подписью для TalkBack, «Переслано», имя отправителя группы, цитата ответа, реакции, подпись ошибки, карточка превью
 * ссылки (C-0053); что можно сделать (ответить, копировать, изменить, удалить у всех, повторить, закрепить,
 * переслать, пожаловаться).
 * Зачем: форматирование и правила «что можно» — не в экране (ADR-0009 iOS), поэтому проверяются тестом; подсветка и
 * закреп лежат в данных строки, чтобы ленивая лента их перерисовала (15.10 iOS).
 * Связи: строит ChatRowBuilder; рисует ChatTimeline; аналог на iOS — ChatMessageRow.swift.
 */

package chat.inly.messenger.features.communication.chat.model

import androidx.compose.runtime.Immutable
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.designsystem.components.communication.InlyMessageStatus
import chat.inly.messenger.models.messages.ChatMention
import chat.inly.messenger.models.messages.ChatSticker
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/**
 * Строка сообщения.
 *
 * @property id id сообщения (до ответа сервера — `client_id`).
 * @property isMine своё.
 * @property text текст в пузыре или «Сообщение удалено».
 * @property meta время и «изменено».
 * @property status галочки своего сообщения.
 * @property statusLabel подпись галочек для TalkBack.
 * @property header «Переслано».
 * @property quoteTitle цитата: кому отвечали.
 * @property quoteText цитата: начало текста.
 * @property replyToId id сообщения, на которое ответили (касание цитаты ведёт к нему).
 * @property highlighted подсвечено (переход из цитаты или закрепа).
 * @property isPinned закреплено.
 * @property showsTail хвостик пузыря: первое сообщение подряд с этой стороны.
 * @property reaction реакции собеседника и моя вместе.
 * @property footnote подпись под пузырём (ошибка отправки).
 * @property footnoteIsError подпись — ошибка.
 * @property isDeleted удалено у всех.
 * @property copyText текст для «Копировать».
 * @property attachment вложение.
 * @property canReply можно ответить цитатой.
 * @property canEdit можно изменить.
 * @property canDeleteForEveryone можно удалить у всех.
 * @property canRetry можно повторить отправку.
 * @property canReact можно поставить реакцию, переслать и закрепить.
 * @property canForward можно переслать (в чате с Inly нельзя).
 * @property canPin можно закрепить (в чате с Inly нельзя).
 * @property canShare можно поделиться текстом ответа (чат с Inly).
 * @property canReadAloud можно прочитать ответ вслух системным голосом (чат с Inly).
 * @property isReadingAloud ответ сейчас читается вслух.
 * @property rendersMarkdown текст — markdown ответа Inly: жирный, списки, нажимаемые ссылки.
 * @property senderName имя отправителя группы над текстом; `null` — не показывать (своё, подряд идущее, личный чат).
 * @property senderMemberId `member_id` отправителя группы: по нему лента склеивает сообщения подряд идущих.
 * @property reactions сводка реакций группы: эмодзи, число и моя; пусто — реакций нет или чат личный.
 * @property canReport можно пожаловаться на чужое сообщение группы.
 * @property mentions отрезки упоминаний участников в тексте группы (`@Имя`, C-0052); пусто — упоминаний нет.
 * @property mentionsMe в тексте упомянут я: отрезки подсвечиваются сильнее (C-0052).
 * @property linkPreview превью ссылки для карточки под текстом (C-0053); `null` — карточки нет.
 * @property linkImage картинка превью: вложение сообщения, нарисованное карточкой, а не фотографией (C-0053).
 * @property poll опрос в пузыре (C-0070): вместо текста рисуется карточка; `null` — сообщение не опрос.
 * @property sticker стикер сообщения (C-0072): вместо пузыря рисуется картинка 160 dp; `null` — сообщение не стикер.
 * @property canClosePoll можно закрыть опрос: свой и открытый (C-0070).
 * @property canRetractPoll можно отменить свой голос: опрос открыт и я голосовал (C-0070).
 * @property sos карточка SOS вместо текста (C-0117).
 * @property arrival карточка «Я дома / доехал» вместо текста (C-0121).
 * @property location карточка геопозиции вместо текста (C-0118).
 */
@Immutable
public data class ChatMessageRow(
    val id: String,
    val isMine: Boolean,
    val text: UiText,
    val meta: UiText,
    val status: InlyMessageStatus,
    val statusLabel: UiText?,
    val header: UiText?,
    val quoteTitle: UiText?,
    val quoteText: UiText?,
    val replyToId: String?,
    val reaction: String?,
    val footnote: UiText?,
    val footnoteIsError: Boolean,
    val isDeleted: Boolean,
    val copyText: String?,
    val attachment: ChatAttachmentUi?,
    val canReply: Boolean,
    val canEdit: Boolean,
    val canDeleteForEveryone: Boolean,
    val canRetry: Boolean,
    val canReact: Boolean,
    val highlighted: Boolean = false,
    val isPinned: Boolean = false,
    val showsTail: Boolean = true,
    val canForward: Boolean = true,
    val canPin: Boolean = true,
    val canShare: Boolean = false,
    val canReadAloud: Boolean = false,
    val isReadingAloud: Boolean = false,
    val rendersMarkdown: Boolean = false,
    val senderName: UiText? = null,
    val senderMemberId: String? = null,
    val reactions: ImmutableList<ChatReactionChip> = persistentListOf(),
    val canReport: Boolean = false,
    val mentions: ImmutableList<ChatMention> = persistentListOf(),
    val mentionsMe: Boolean = false,
    val linkPreview: ChatLinkPreviewUi? = null,
    val linkImage: ChatAttachmentUi? = null,
    val poll: ChatPollUi? = null,
    val canClosePoll: Boolean = false,
    val canRetractPoll: Boolean = false,
    val sticker: ChatSticker? = null,
    val arrival: ChatArrivalUi? = null,
    val sos: ChatSosUi? = null,
    val location: ChatLocationUi? = null,
) {
    /**
     * Карточка превью ссылки в пузыре (C-0053).
     *
     * @property url ссылка, открывается касанием карточки.
     * @property title заголовок страницы.
     * @property description описание страницы; `null` — без описания.
     * @property site сайт; `null` — показывается хост ссылки.
     */
    @Immutable
    public data class ChatLinkPreviewUi(
        val url: String,
        val title: String,
        val description: String?,
        val site: String?,
    )
}
