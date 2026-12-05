/*
 * GroupPresentation.kt
 * Inly Android · Десктоп · Группы в списке чатов
 *
 * Что делает: чистые функции показа группы на десктопе — строка группы в списке чатов и свежесть её чата, имя
 * отправителя входящего сообщения, сводка реакций участников, превью последнего сообщения; без Compose.
 * Зачем: решения «что показать» проверяет тест без окна (GroupRowsTest), а вёрстка остаётся в ChatListPane и ChatPane.
 * Связи: читают DesktopAppState (строки списка, имя отправителя) и ChatPane (имя, реакции); данные — GroupEntry,
 * MessagesState, ChatMessage.
 */
package chat.inly.desktop.ui

import chat.inly.messenger.models.groups.GroupChat
import chat.inly.messenger.models.messages.ChatMessage
import chat.inly.messenger.services.groups.GroupEntry
import chat.inly.messenger.services.messages.MessagesState

/** Вторая строка списка: первая строка текста, вид вложения или «Сообщение удалено». */
internal fun chatPreview(message: ChatMessage?): String {
    if (message == null) return ""
    // Своё сообщение начинается с «Ты: », как в списке чатов Android.
    val prefix = if (message.outgoing) DesktopStrings.you else ""
    val body = when {
        message.deleted -> DesktopStrings.deletedMessage
        !message.displayText.isNullOrBlank() -> message.displayText.orEmpty().lineSequence().firstOrNull().orEmpty()
        message.attachment != null -> DesktopStrings.attachment
        else -> ""
    }
    return prefix + body
}

/** Строка группы в списке чатов: ключ `g:<id>`, название, превью, непрочитанные, черновик и время. */
internal fun groupRow(entry: GroupEntry, state: MessagesState, draft: String = ""): ChatListRow {
    // Ключ чата группы: по нему ядро хранит ленту и черновик.
    val key = GroupChat.key(entry.group.id)
    // Последнее сообщение ленты: его текст и время видны в строке.
    val last = state.messages(key).lastOrNull()
    return ChatListRow(
        id = key,
        title = entry.group.title,
        preview = chatPreview(last),
        unread = state.unread(key),
        draft = draft,
        time = last?.let { message -> TimeLabels.short(message.createdAt) }.orEmpty(),
        isGroup = true,
    )
}

/** Свежесть чата группы: последнее сообщение, иначе когда группу создали (секунды Unix, как у контактов). */
internal fun groupActivity(entry: GroupEntry, state: MessagesState): Long =
    state.messages(GroupChat.key(entry.group.id)).lastOrNull()?.createdAt ?: entry.group.createdAt

/**
 * Имя отправителя входящего сообщения группы: метка моего контакта, имя, которое он сам написал, иначе «Участник».
 * `null` — личный чат или своё сообщение: подписи над пузырём нет.
 */
internal fun senderTitleOf(message: ChatMessage, entry: GroupEntry?, labelOf: (String) -> String?): String? {
    // Своё сообщение и личный чат подписи не несут.
    if (entry == null || message.outgoing) return null
    // Метка моего контакта: участник группы может быть записан в контактах телефона.
    val label = entry.member(message.senderMemberId)?.contactId?.let(labelOf)
    // Имя, которое отправитель сам написал в содержимое сообщения.
    val written = message.senderName
    return when {
        label != null -> label
        written.isNullOrBlank() -> DesktopStrings.memberUnknown
        else -> written
    }
}

/** Имя над сообщением [index] ленты: подряд идущие сообщения одного участника подписаны один раз. */
internal fun senderNameAt(messages: List<ChatMessage>, index: Int, senderTitle: (ChatMessage) -> String?): String? {
    // Имя текущего сообщения: у своего и в личном чате его нет.
    val title = senderTitle(messages[index]) ?: return null
    // Предыдущее сообщение ленты: с него начинается или продолжается серия отправителя.
    val previous = messages.getOrNull(index - 1) ?: return title
    return title.takeIf { previous.outgoing || previous.senderMemberId != messages[index].senderMemberId }
}

/** Сводка реакций участников «👍 2 ❤️ 1» по убыванию числа; `null` — реакций нет. */
internal fun reactionSummary(reactions: Map<String, String>): String? {
    if (reactions.isEmpty()) return null
    // Сколько участников поставили каждый эмодзи.
    val counts = reactions.values.groupingBy { emoji -> emoji }.eachCount()
    return counts.entries
        .sortedWith(compareByDescending<Map.Entry<String, Int>> { entry -> entry.value }.thenBy { entry -> entry.key })
        .joinToString(separator = " ") { (emoji, count) -> "$emoji $count" }
}
