/*
 * MessageSearchResult.kt
 * Inly Android · Общение · Чаты · Модель
 *
 * Что делает: описывает найденное сообщение для блока «Сообщения» в поиске списка чатов: имя собеседника, фрагмент
 * текста вокруг совпадения, время; собирает результаты по всей локальной истории (свежие сверху, не больше `LIMIT`).
 * Зачем: C-0045 — поиск по сообщениям во всех чатах; история целиком в памяти, поиск локальный (E2E, сервер текста
 * не видит).
 * Связи: ChatTimelineBuilder.matching; строит ChatsViewModel; рисует ChatsMessageResultsSection. Аналог на iOS —
 * MessageSearchResult.swift.
 */

package chat.inly.messenger.features.communication.chats

import androidx.compose.runtime.Immutable
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.features.communication.chat.presentation.ChatTimelineBuilder
import chat.inly.messenger.models.messages.ChatMessage

/**
 * Найденное сообщение.
 *
 * @property id идентификатор сообщения.
 * @property contactId чат.
 * @property title имя собеседника: метка телефона или «Контакт Inly».
 * @property snippet фрагмент текста с совпадением.
 * @property createdAt время сообщения, секунды Unix.
 */
@Immutable
public data class MessageSearchResult(
    val id: String,
    val contactId: String,
    val title: UiText,
    val snippet: String,
    val createdAt: Long,
) {
    /** Сборка результатов и фрагмента. */
    public companion object {
        /** Больше результатов не показываем: список — подсказка, точный поиск — внутри чата. */
        public const val LIMIT: Int = 50

        /** Символов до совпадения во фрагменте. */
        public const val LEAD_CHARS: Int = 24

        /**
         * Результаты по всем чатам [chats]: совпадения из `ChatTimelineBuilder.matching`, свежие сверху.
         * [title] отдаёт имя чата по id; `null` — чата нет (контакт удалён), совпадения пропускаются.
         */
        public fun search(
            chats: Map<String, List<ChatMessage>>,
            query: String,
            title: (String) -> UiText?,
        ): List<MessageSearchResult> {
            // Запрос без пробелов по краям.
            val needle = query.trim()
            if (needle.isEmpty()) return emptyList()
            // Совпадения с именами чатов; чаты без имени пропускаем.
            val found = chats.flatMap { (contactId, messages) ->
                // Имя чата: `null` — контакта нет, совпадения не нужны.
                val name = title(contactId) ?: return@flatMap emptyList()
                // Отложенные (C-0069) до отправки не ищутся — их нет и в ленте чата.
                val sent = messages.filterNot { it.isUnsent }
                ChatTimelineBuilder.matching(sent, needle).map { message -> message to name }
            }
            // Свежие сверху, не больше предела.
            return found.sortedByDescending { (message, _) -> message.createdAt }.take(LIMIT)
                .map { (message, name) ->
                    MessageSearchResult(
                        id = message.id,
                        contactId = message.contactId,
                        title = name,
                        snippet = snippet(message.text.orEmpty(), needle),
                        createdAt = message.createdAt,
                    )
                }
        }

        /** Фрагмент: одна строка, начало — за [LEAD_CHARS] символов до совпадения (с «…»). */
        public fun snippet(text: String, needle: String): String {
            // Текст в одну строку.
            val flat = text.replace('\n', ' ')
            // Совпадение без учёта регистра; нет совпадения — весь текст.
            val index = flat.indexOf(needle, ignoreCase = true)
            if (index < 0) return flat
            // Начало фрагмента.
            val start = maxOf(0, index - LEAD_CHARS)
            return if (start == 0) flat else "…" + flat.substring(start)
        }
    }
}
