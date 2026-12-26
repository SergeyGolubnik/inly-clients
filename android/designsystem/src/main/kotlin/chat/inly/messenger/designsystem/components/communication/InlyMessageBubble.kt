/*
 * InlyMessageBubble.kt
 * Inly Android · Кит «Sova» · Компоненты · Общение
 *
 * Что делает: пузырь сообщения «как в WhatsApp»: «Переслано» и цитата ответа, вложение, текст (перевод или оригинал),
 * оригинал мелко под переводом, время, «изменено» и галочки; реакция — капсулой под пузырём; ошибка отправки — подписью
 * под ним. Своё — справа с акцентной заливкой, чужое — слева на карточке; хвостик у первого пузыря подряд
 * (InlyBubbleShape).
 * Зачем: ленты чатов и субтитры звонка (блоки D–H паритета) строятся из одного элемента кита; поля по бокам и хвостик
 * отодвигают пузыри от края (владелец 16.10, iOS); все тексты приходят готовыми.
 * Связи: InlyBubbleShape, InlyAttachmentView, InlyText, InlyHintText; ширина — до `bubbleMaxWidth`. Аналог на iOS —
 * InlyMessageBubble.swift.
 */

package chat.inly.messenger.designsystem.components.communication

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import chat.inly.messenger.designsystem.components.content.InlyIconImage
import chat.inly.messenger.designsystem.components.layout.InlyParagraphDirection
import chat.inly.messenger.designsystem.components.layout.inlyContrastBorder
import chat.inly.messenger.designsystem.components.text.InlyHintKind
import chat.inly.messenger.designsystem.components.text.InlyHintText
import chat.inly.messenger.designsystem.components.text.InlyMarkdown
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlyOpacity
import chat.inly.messenger.designsystem.tokens.InlyRadius
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing

/** Предельная ширина пузыря: длинный текст переносится, а не растягивает пузырь на весь экран. */
private val bubbleMaxWidth = 300.dp

/**
 * Пузырь сообщения. [text] — показанный текст (перевод или оригинал); [secondaryText] — оригинал под переводом;
 * [meta] — время и пометки; [isMine] — своё сообщение; [showsTail] — хвостик (первый пузырь подряд с этой стороны).
 *
 * Необязательное: [status] и [statusLabel] — галочки своего сообщения; [header] — метка над текстом («Переслано»);
 * [quoteTitle] и [quoteText] — цитата ответа ([onQuoteClick] — к исходному сообщению); [reaction] — капсула под
 * пузырём; [footnote] — подпись под пузырём ([footnoteIsError] — цвет предупреждения, [onFootnoteClick] — «Повторить»);
 * [isMuted] — приглушённый вид (удалено); [highlighted] — подсветка перехода из цитаты или закрепа; [attachment] —
 * вложение ([onAttachmentClick] — открыть или скачать, [onVoicePlay] — играть, [onVoiceSpeed] — скорость);
 * [markdown] — ответ Inly с разметкой (жирный, список, нажимаемые ссылки); [onLongClick] — меню;
 * [annotatedText] — текст с готовыми отрезками стиля (подсветка упоминаний, C-0052): важнее [markdown];
 * [linkPreview] — карточка под текстом (превью ссылки, C-0053), пустая — пузырь без неё.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
public fun InlyMessageBubble(
    text: String,
    meta: String,
    modifier: Modifier = Modifier,
    secondaryText: String? = null,
    isMine: Boolean = false,
    showsTail: Boolean = true,
    status: InlyMessageStatus = InlyMessageStatus.NONE,
    statusLabel: String? = null,
    header: String? = null,
    quoteTitle: String? = null,
    quoteText: String? = null,
    onQuoteClick: (() -> Unit)? = null,
    reaction: String? = null,
    footnote: String? = null,
    footnoteIsError: Boolean = false,
    onFootnoteClick: (() -> Unit)? = null,
    isMuted: Boolean = false,
    highlighted: Boolean = false,
    attachment: InlyAttachmentModel? = null,
    onAttachmentClick: () -> Unit = {},
    onVoicePlay: () -> Unit = {},
    onVoiceSpeed: () -> Unit = {},
    markdown: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    annotatedText: AnnotatedString? = null,
    linkPreview: (@Composable () -> Unit)? = null,
) {
    // Фото и видео: поля узкие, подпись и время — со своим отступом.
    val isMedia = attachment?.kind == InlyAttachmentKind.PHOTO || attachment?.kind == InlyAttachmentKind.VIDEO
    val shape = InlyBubbleShape(isMine = isMine, hasTail = showsTail)
    // Своё сообщение — в конце строки, чужое — в начале.
    val side = if (isMine) Alignment.CenterEnd else Alignment.CenterStart
    Box(modifier = modifier.fillMaxWidth(), contentAlignment = side) {
        Column(
            modifier = Modifier.widthIn(max = bubbleMaxWidth),
            horizontalAlignment = if (isMine) Alignment.End else Alignment.Start,
            verticalArrangement = Arrangement.spacedBy(InlySpacing.xxs),
        ) {
            Column(
                modifier = Modifier
                    .background(color = bubbleFill(isMine, highlighted), shape = shape)
                    .inlyContrastBorder(shape)
                    .then(highlightBorder(highlighted, shape))
                    .combinedClickable(onClick = {}, onLongClick = onLongClick)
                    .padding(bubblePadding(isMine, isMedia)),
                verticalArrangement = Arrangement.spacedBy(InlySpacing.xxs),
            ) {
                header?.let { label -> ForwardedLabel(label) }
                quoteTitle?.let { title -> Quote(title, quoteText, onQuoteClick) }
                attachment?.let { model ->
                    InlyAttachmentView(model, onClick = onAttachmentClick, onPlay = onVoicePlay, onSpeed = onVoiceSpeed)
                }
                BodyText(text, secondaryText, isMuted, if (isMedia) InlySpacing.s else 0.dp, markdown, annotatedText)
                linkPreview?.invoke()
                MetaRow(meta, status, statusLabel, if (isMedia) InlySpacing.s else 0.dp)
            }
            reaction?.let { emoji -> ReactionCapsule(emoji) }
            footnote?.let { note ->
                InlyText(
                    text = note,
                    modifier = Modifier.clickableIf(onFootnoteClick),
                    style = InlyTheme.typography.caption,
                    color = if (footnoteIsError) InlyTheme.colors.warning else InlyTheme.colors.textSecondary,
                )
            }
        }
    }
}

/** Заливка пузыря: своё — акцент с прозрачностью, чужое — карточка; подсвеченное — ярче. */
@Composable
private fun bubbleFill(isMine: Boolean, highlighted: Boolean): Color {
    // Палитра темы.
    val colors = InlyTheme.colors
    return when {
        highlighted -> colors.accent.copy(alpha = InlyOpacity.chipFill * 2).compositeOver(colors.screenBackground)
        isMine -> colors.accent.copy(alpha = InlyOpacity.bannerFill).compositeOver(colors.screenBackground)
        else -> colors.surfaceCard
    }
}

/**
 * Поля пузыря. Поле хвостика берёт та сторона, где он нарисован: текст не заходит под него; у фото и видео поля
 * узкие.
 */
private fun bubblePadding(isMine: Boolean, isMedia: Boolean): PaddingValues {
    // Боковое поле и поле хвостика.
    val side = if (isMedia) InlySpacing.xxs else InlySpacing.m
    val tail = InlySize.bubbleTail
    return PaddingValues(
        start = side + if (isMine) 0.dp else tail,
        end = side + if (isMine) tail else 0.dp,
        top = if (isMedia) InlySpacing.xxs else InlySpacing.s,
        bottom = InlySpacing.xs,
    )
}

/** Нажимается, только если [onClick] задан. */
private fun Modifier.clickableIf(onClick: (() -> Unit)?): Modifier =
    if (onClick == null) this else clickable(onClick = onClick)

/** Рамка подсвеченного пузыря; у обычного её нет. */
@Composable
private fun highlightBorder(highlighted: Boolean, shape: InlyBubbleShape): Modifier =
    if (highlighted) Modifier.border(InlySize.selectionStroke, InlyTheme.colors.accent, shape) else Modifier

/** Метка «Переслано» над текстом. */
@Composable
private fun ForwardedLabel(label: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(InlySpacing.xxs), verticalAlignment = Alignment.CenterVertically) {
        InlyIconImage(
            icon = InlyIcon.FORWARD,
            contentDescription = null,
            tint = InlyTheme.colors.textSecondary,
            size = InlySize.iconSmall,
        )
        InlyHintText(text = label)
    }
}

/** Цитата ответа: полоска, кому, начало текста. */
@Composable
private fun Quote(title: String, text: String?, onClick: (() -> Unit)?) {
    // Палитра темы.
    val colors = InlyTheme.colors
    Row(
        modifier = Modifier.height(IntrinsicSize.Min).clickableIf(onClick),
        horizontalArrangement = Arrangement.spacedBy(InlySpacing.xs),
    ) {
        Box(modifier = Modifier.width(InlySize.quoteBar).fillMaxHeight().background(colors.accent))
        Column {
            InlyText(text = title, style = InlyTheme.typography.captionBold, color = colors.accent, maxLines = 1)
            text?.let { InlyText(it, style = InlyTheme.typography.caption, color = colors.textSecondary, maxLines = 2) }
        }
    }
}

/** Текст сообщения на своём письме и оригинал мелко под ним; пустого текста нет (вложение без подписи). */
@Composable
private fun BodyText(
    text: String,
    secondaryText: String?,
    isMuted: Boolean,
    inset: Dp,
    markdown: Boolean,
    annotated: AnnotatedString? = null,
) {
    if (text.isEmpty() && secondaryText == null) return
    // Сообщение на чужом письме выравнивается по своему письму (арабское в русском интерфейсе).
    InlyParagraphDirection(text = text) {
        Column(
            // Ширина — по тексту: короткое сообщение не растягивает пузырь на всю строку (C-0126).
            modifier = Modifier.padding(horizontal = inset),
            verticalArrangement = Arrangement.spacedBy(InlySpacing.xxs),
        ) {
            if (text.isNotEmpty()) {
                // Стиль и цвет основного текста.
                val style = InlyTheme.typography.body.copy(
                    fontStyle = if (isMuted) FontStyle.Italic else FontStyle.Normal,
                )
                val color = if (isMuted) InlyTheme.colors.textSecondary else InlyTheme.colors.textPrimary
                when {
                    annotated != null -> InlyText(annotated, style = style, color = color)
                    markdown -> {
                        // Ответ с разметкой: жирный, списки и ссылки кита.
                        val marked = InlyMarkdown.annotate(text, InlyTheme.colors.accent)
                        InlyText(marked, style = style, color = color)
                    }
                    else -> InlyText(text = text, style = style, color = color)
                }
            }
            secondaryText?.let { original -> InlyHintText(text = original) }
        }
    }
}

/** Время и галочки внизу пузыря. */
@Composable
private fun MetaRow(meta: String, status: InlyMessageStatus, label: String?, inset: Dp) {
    Row(
        modifier = Modifier.padding(horizontal = inset),
        horizontalArrangement = Arrangement.spacedBy(InlySpacing.xxs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        InlyHintText(text = meta, kind = InlyHintKind.META)
        statusIcon(status)?.let { icon ->
            InlyIconImage(
                icon = icon,
                contentDescription = label,
                tint = when (status) {
                    InlyMessageStatus.READ -> InlyTheme.colors.accent
                    InlyMessageStatus.FAILED -> InlyTheme.colors.warning
                    else -> InlyTheme.colors.textSecondary
                },
                size = InlySize.iconSmall,
            )
        }
    }
}

/** Значок состояния; у чужого сообщения его нет. */
private fun statusIcon(status: InlyMessageStatus): InlyIcon? = when (status) {
    InlyMessageStatus.NONE -> null
    InlyMessageStatus.SENDING -> InlyIcon.RETENTION
    InlyMessageStatus.SENT -> InlyIcon.MESSAGE_SENT
    InlyMessageStatus.DELIVERED, InlyMessageStatus.READ -> InlyIcon.MESSAGE_DELIVERED
    InlyMessageStatus.FAILED -> InlyIcon.ERROR_CIRCLE
}

/** Реакция капсулой под пузырём. */
@Composable
private fun ReactionCapsule(emoji: String) {
    // Палитра темы.
    val colors = InlyTheme.colors
    InlyText(
        text = emoji,
        modifier = Modifier
            .background(colors.surfaceCard, InlyRadius.capsule)
            .border(InlySize.hairline, colors.surfaceCardStroke, InlyRadius.capsule)
            .padding(horizontal = InlySpacing.badgeHorizontal, vertical = InlySpacing.badgeVertical),
        style = InlyTheme.typography.footnote,
    )
}

@InlyPreviews
@Composable
private fun InlyMessageBubblePreview() {
    InlyPreviewSurface {
        InlyMessageBubble(text = "Hi! How are you?", meta = "12:30", isMine = true, status = InlyMessageStatus.READ)
        InlyMessageBubble(
            text = "Hello! How are you?",
            secondaryText = "Salut ! Comment ça va ?",
            meta = "12:31",
            isMine = false,
        )
        InlyMessageBubble(
            text = "Fine",
            meta = "12:32 · edited",
            isMine = true,
            showsTail = false,
            status = InlyMessageStatus.DELIVERED,
            header = "Forwarded",
            quoteTitle = "Anna",
            quoteText = "Hello! How are you?",
            reaction = "👍",
        )
        InlyMessageBubble(text = "مرحبا، كيف حالك؟", meta = "12:33", isMine = false)
        InlyMessageBubble(text = "This message was deleted", meta = "12:34", isMuted = true)
        InlyMessageBubble(
            text = "See you",
            meta = "12:35",
            isMine = true,
            status = InlyMessageStatus.FAILED,
            footnote = "Not sent — tap to retry",
            footnoteIsError = true,
        )
        InlyMessageBubble(
            text = "Look at this",
            meta = "12:36",
            isMine = true,
            status = InlyMessageStatus.SENT,
            attachment = InlyAttachmentModel(InlyAttachmentKind.PHOTO, detail = "1,2 MB", aspect = 1.3f),
        )
        InlyMessageBubble(
            text = "",
            meta = "12:37",
            attachment = InlyAttachmentModel(InlyAttachmentKind.VOICE, detail = "0:07", speedTitle = "1×"),
        )
        InlyMessageBubble(
            text = "### Weather\n**Sunny**, 21 °C\n- wind *light*\n\nSources:\n• [ARSO](https://meteo.arso.gov.si/)",
            meta = "12:38",
            markdown = true,
        )
    }
}
