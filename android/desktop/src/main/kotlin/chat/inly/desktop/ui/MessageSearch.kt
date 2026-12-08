/*
 * MessageSearch.kt
 * Inly · Десктоп · Чаты · Поиск
 *
 * Что делает: поиск по сообщениям всех чатов для левой панели: совпадения в тексте без учёта регистра, без удалённых,
 * свежие сверху, не больше LIMIT; фрагмент текста вокруг совпадения.
 * Зачем: C-0045 — поиск по всей локальной истории (E2E: сервер текста не видит); логика 1:1 с iOS MessageSearchResult
 * и Android MessageSearchResult (десктоп не зависит от :features, поэтому своя копия).
 * Связи: ChatListPane (блок «Сообщения»), DesktopApp (сборка по MessagesState.chats), AppState.selectMessage.
 */
package chat.inly.desktop.ui

import androidx.compose.runtime.Immutable
import chat.inly.messenger.models.messages.ChatMessage

/**
 * Найденное сообщение.
 *
 * @property id сообщение.
 * @property contactId чат.
 * @property title имя собеседника.
 * @property snippet фрагмент текста с совпадением.
 * @property createdAt время сообщения, мс Unix.
 */
@Immutable
data class FoundMessage(
    val id: String,
    val contactId: String,
    val title: String,
    val snippet: String,
    val createdAt: Long,
)

/** Поиск по сообщениям всех чатов. */
object MessageSearch {
    /** Больше результатов не показываем: список — подсказка. */
    const val LIMIT: Int = 50

    /** Символов до совпадения во фрагменте. */
    const val LEAD_CHARS: Int = 24

    /** Результаты по чатам [chats] на запрос [query]; [title] даёт имя чата, `null` — чат пропускается. */
    fun search(chats: Map<String, List<ChatMessage>>, query: String, title: (String) -> String?): List<FoundMessage> {
        // Запрос без пробелов по краям.
        val needle = query.trim()
        if (needle.isEmpty()) return emptyList()
        // Совпадения с именами чатов.
        val found = chats.flatMap { (contactId, messages) ->
            // Имя чата: `null` — контакта нет.
            val name = title(contactId) ?: return@flatMap emptyList()
            messages.filter { !it.deleted && !it.isUnsent && it.text?.contains(needle, ignoreCase = true) == true }.map { it to name }
        }
        return found.sortedByDescending { (message, _) -> message.createdAt }.take(LIMIT).map { (message, name) ->
            FoundMessage(message.id, message.contactId, name, snippet(message.text.orEmpty(), needle), message.createdAt)
        }
    }

    /** Фрагмент: одна строка, начало — за [LEAD_CHARS] символов до совпадения (с «…»). */
    fun snippet(text: String, needle: String): String {
        // Текст в одну строку.
        val flat = text.replace('\n', ' ')
        // Позиция совпадения.
        val at = flat.indexOf(needle, ignoreCase = true)
        return if (at <= LEAD_CHARS) flat else "…" + flat.substring(at - LEAD_CHARS)
    }
}
