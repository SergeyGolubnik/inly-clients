/*
 * LastMessagePreview.kt
 * Inly Android · Общение · Чаты
 *
 * Что делает: из последнего сообщения чата делает вторую строку списка («Вы: …», название вложения, «Сообщение
 * удалено», текст строки таймера исчезающих) и время справа (время сегодня, «Вчера» или дата).
 * Зачем: список «Чатов» показывает, чем закончилась переписка, как WhatsApp и iOS.
 * Связи: пользуется ChatsViewModel; формат времени — ChatFormat из чата.
 */

package chat.inly.messenger.features.communication.chats

import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.features.communication.chat.presentation.ChatFormat
import chat.inly.messenger.features.communication.chat.presentation.kindTitle
import chat.inly.messenger.features.communication.chat.presentation.servicePreviewText
import chat.inly.messenger.models.messages.ChatMessage
import java.time.ZoneId
import java.util.Locale

/** Вторая строка списка по сообщению: текст или вид вложения; своё сообщение — с «Вы: ». */
internal fun ChatMessage.previewText(): UiText {
    // Строка таймера исчезающих (C-0068) — свой текст, без «Вы:».
    if (isService) return servicePreviewText()
    // Текст сообщения или название вложения.
    val text = displayText?.lineSequence()?.firstOrNull().orEmpty()
    val file = attachment
    val sticker = displaySticker
    val body: UiText = when {
        deleted -> UiText.Res(R.string.chat_message_deleted)
        // Стикер (C-0072): «Стикер 👋».
        sticker != null -> UiText.Res(R.string.chat_preview_sticker, UiText.Raw(sticker.emoji))
        text.isNotBlank() -> UiText.Raw(text)
        file != null -> file.kindTitle()
        else -> UiText.Raw(text)
    }
    return if (outgoing && !deleted) UiText.Res(R.string.chat_preview_you, body) else body
}

/** Время последнего сообщения в строке списка: сегодня — часы, иначе день. */
internal fun ChatMessage.previewTime(now: Long, locale: Locale, zone: ZoneId): UiText {
    // Дни сообщения и «сегодня».
    val day = ChatFormat.day(createdAt, zone)
    val today = ChatFormat.day(now, zone)
    return if (day == today) {
        UiText.Raw(ChatFormat.time(createdAt, locale, zone))
    } else {
        ChatFormat.dayTitle(day, today, locale)
    }
}

/** «Черновик: …» по неотправленному тексту [draft] (первая строка); `null` — черновика нет (C-0046). */
internal fun draftPreview(draft: String?): UiText? =
    draft?.takeIf { it.isNotBlank() }?.let { text ->
        UiText.Res(R.string.chat_preview_draft, UiText.Raw(text.trim().lineSequence().first()))
    }
