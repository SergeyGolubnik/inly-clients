/*
 * ServiceLine.kt
 * Inly Android · Features · Общение · Чат · Представление
 *
 * Что делает: собирает текст сервисной строки «таймер исчезающих сообщений изменён» (C-0068, ADR-075): кто менял
 * таймер и на какой срок — «Ты включил(а) исчезающие сообщения: 1 день», «Аня выключила…», без имени — безлично.
 * Зачем: одна подпись для ленты и списка чатов; сервисное сообщение не несёт текста (`text == null`), его строку
 * собирает представление по `disappearSet`, автору и сроку.
 * Связи: пользуются ChatTimelineBuilder и LastMessagePreview; срок — DisappearLabels; аналог на iOS — Ф5 C-0068.
 */

package chat.inly.messenger.features.communication.chat.presentation

import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.models.messages.ChatMessage

/**
 * Текст сервисной строки в ленте: своя — от меня, чужая — именем собеседника (личный чат) или участника (группа);
 * без имени — безличной строкой.
 */
internal fun ChatMessage.serviceText(context: RowContext): UiText {
    // Новый срок строки: `0` — таймер выключили.
    val seconds = disappearSet ?: 0
    // Включение показывается со сроком, выключение — без него.
    val on = seconds > 0
    // Срок словами: «1 день», «7 дней», «30 дней».
    val duration = DisappearLabels.label(seconds)
    // Автор строки: `null` — своя (от меня) или, у чужой, имя неизвестно.
    val author = if (outgoing) null else serviceAuthorName(context)
    return when {
        outgoing && on -> UiText.Res(R.string.chat_disappear_onYou, duration)
        outgoing -> UiText.Res(R.string.chat_disappear_offYou)
        author != null && on -> UiText.Res(R.string.chat_disappear_onPeer, author, duration)
        author != null -> UiText.Res(R.string.chat_disappear_offPeer, author)
        on -> UiText.Res(R.string.chat_disappear_onUnknown, duration)
        else -> UiText.Res(R.string.chat_disappear_offUnknown)
    }
}

/**
 * Текст сервисной строки для списка чатов: имя собеседника там не показывается — своя строка от меня, чужая
 * безлично (C-0068).
 */
internal fun ChatMessage.servicePreviewText(): UiText {
    // Новый срок строки: `0` — таймер выключили.
    val seconds = disappearSet ?: 0
    // Срок словами: «1 день», «7 дней», «30 дней».
    val duration = DisappearLabels.label(seconds)
    return when {
        outgoing && seconds > 0 -> UiText.Res(R.string.chat_disappear_onYou, duration)
        outgoing -> UiText.Res(R.string.chat_disappear_offYou)
        seconds > 0 -> UiText.Res(R.string.chat_disappear_onUnknown, duration)
        else -> UiText.Res(R.string.chat_disappear_offUnknown)
    }
}

/** Автор чужой сервисной строки: имя собеседника в личном чате, отправителя — в группе; `null` — неизвестен. */
private fun ChatMessage.serviceAuthorName(context: RowContext): UiText? =
    if (context.isGroup) context.senderName(this) else context.peerName
