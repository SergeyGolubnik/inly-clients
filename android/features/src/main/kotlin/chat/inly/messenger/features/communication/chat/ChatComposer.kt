/*
 * ChatComposer.kt
 * Inly Android · Features · Общение · Чат
 *
 * Что делает: поле ввода и отправка: текст (с «печатает…» собеседнику), ответ с цитатой, изменение своего сообщения,
 * отмена полоски, отправка текста, подсказки «@» в группе и упоминания участников в уходящем сообщении; слишком
 * длинный текст не уходит.
 * Зачем: после отправки поле очищается сразу, а не после ответа сервера (ERR-0228 iOS); неотправленное остаётся в ленте
 * «Не отправлено» с повтором; упоминания размечаются смещениями в тексте, а не поиском имён на сервере (ADR-072).
 * Связи: ChatContext, MessagesService, группы (C-0052); пользуется ChatViewModel; аналог на iOS —
 * ContactChatViewModel+Messages (send, composerChanged).
 */

package chat.inly.messenger.features.communication.chat

import chat.inly.messenger.features.communication.chat.model.ChatMessageRow
import chat.inly.messenger.models.groups.GroupChat
import chat.inly.messenger.models.groups.GroupMember
import chat.inly.messenger.models.messages.ChatMention
import chat.inly.messenger.services.groups.GroupEntry
import chat.inly.messenger.services.messages.MessageFailure
import kotlinx.coroutines.launch

/**
 * Поле ввода.
 *
 * @property ctx основа контроллеров.
 */
public class ChatComposer internal constructor(private val ctx: ChatContext) {
    /** Текст изменился: поле запоминает его, подсказки «@» пересобираются, собеседнику уходит «печатает…». */
    public fun onTextChange(text: String) {
        // Подсказки «@» считаются по новому тексту: набранное имя участника подбирается с конца.
        ctx.update { it.copy(composerText = text, mentionSuggestions = suggestions(text)) }
        if (text.isNotBlank() && ctx.local.editingId == null) ctx.deps.messages.userTyped(ctx.contactId)
    }

    /** Выбран участник [suggestion]: хвост «@запрос» в поле становится «@Имя » (C-0052). */
    public fun onMentionPicked(suggestion: ChatUiState.MentionSuggestion) {
        // Где в тексте начинается «@запрос»; пустое имя экран подменяет на «Участник», иначе вставлять нечего.
        val start = mentionStart(ctx.local.composerText)
        if (start == null || suggestion.name.isBlank()) {
            ctx.update { it.copy(mentionSuggestions = emptyList()) }
            return
        }
        ctx.update { state ->
            state.copy(
                composerText = state.composerText.take(start) + "@" + suggestion.name + " ",
                pickedMentions = state.pickedMentions + (suggestion.memberId to suggestion.name),
                mentionSuggestions = emptyList(),
            )
        }
    }

    /** «Отправить»: изменение, ответ или обычный текст (в группе — с упоминаниями). */
    public fun onSend() {
        // Текст без пробелов по краям и состояние ответа или изменения.
        val text = ctx.local.composerText.trim()
        val local = ctx.local
        if (text.isEmpty()) return
        if (text.length > ctx.env.maxChars()) {
            ctx.failed(MessageFailure.TOO_LONG)
            return
        }
        // Упоминания: смещения — в неурезанном тексте поля; изменение своих упоминаний не добавляет (C-0052).
        val mentions = if (local.editingId == null) mentionsOf(local) else emptyList()
        // Поле очищается сразу (ERR-0228 iOS); ответ, изменение и упоминания сброшены.
        ctx.update {
            it.copy(
                composerText = "",
                replyingToId = null,
                editingId = null,
                pickedMentions = emptyList(),
                mentionSuggestions = emptyList(),
            )
        }
        ctx.scope.launch {
            // Отказ изменения или отправки.
            val failure = when {
                local.editingId != null -> ctx.deps.messages.edit(local.editingId, ctx.contactId, text)
                else -> ctx.deps.messages.send(text, ctx.contactId, replyTo = local.replyingToId, mentions = mentions)
            }
            if (failure != null && local.editingId != null) ctx.failed(failure)
        }
    }

    /** Ответ на сообщение [row]: полоска «Ответ …» над полем. */
    public fun onReply(row: ChatMessageRow) {
        ctx.update { it.copy(replyingToId = row.id, editingId = null) }
    }

    /** Изменение своего сообщения [row]: текст идёт в поле, полоска «Изменение сообщения». */
    public fun onEdit(row: ChatMessageRow) {
        ctx.update {
            it.copy(
                editingId = row.id,
                replyingToId = null,
                composerText = row.copyText.orEmpty(),
                pickedMentions = emptyList(),
                mentionSuggestions = emptyList(),
            )
        }
    }

    /** Крестик полоски: ответ или изменение отменены; текст изменения из поля убирается. */
    public fun onCancelAccessory() {
        ctx.update {
            it.copy(
                replyingToId = null,
                editingId = null,
                composerText = if (it.editingId != null) "" else it.composerText,
                pickedMentions = emptyList(),
                mentionSuggestions = emptyList(),
            )
        }
    }

    /** Группа чата: `null` — личный чат или группы нет в каталоге, упоминать некого. */
    private fun group(): GroupEntry? {
        // id группы по ключу чата `g:<id>`.
        val groupId = GroupChat.groupId(ctx.contactId) ?: return null
        return ctx.deps.groups?.groups?.value?.firstOrNull { it.group.id.equals(groupId, ignoreCase = true) }
    }

    /** Подсказки «@» по тексту [text]: участники группы, кроме меня, чьё имя начинается с набранного. */
    private fun suggestions(text: String): List<ChatUiState.MentionSuggestion> {
        // Личный чат и изменение прежнего сообщения подсказок не дают (новые упоминания при правке не появляются).
        val entry = group() ?: return emptyList()
        if (ctx.local.editingId != null) return emptyList()
        // Начало «@запроса» в конце текста.
        val start = mentionStart(text) ?: return emptyList()
        // Набранное после «@» — начало имени участника.
        val query = text.substring(start + 1)
        // Участники, кроме меня, по порядку состава группы.
        val me = entry.group.myMemberId
        return entry.members
            .filter { it.memberId != me }
            .map { member -> ChatUiState.MentionSuggestion(member.memberId, nameOf(member)) }
            .filter { it.name.startsWith(query, ignoreCase = true) }
            .take(SUGGESTION_LIMIT)
    }

    /** Имя участника [member]: метка моего контакта, имя из его сообщений группы или пусто («Участник»). */
    private fun nameOf(member: GroupMember): String {
        // Метка моего контакта: у участника есть строка контакта.
        val label = member.contactId?.let { ctx.deps.preferences.prefs.value.label(it) }
        if (!label.isNullOrBlank()) return label
        // Имя, которое участник сам писал в группе: последнее сообщение с именем.
        return ctx.deps.messages.state.value.messages(ctx.contactId)
            .lastOrNull { it.senderMemberId == member.memberId && !it.senderName.isNullOrBlank() }
            ?.senderName
            .orEmpty()
    }

    /** Упоминания к отправке: «@Имя» каждого выбранного ищется в неурезанном тексте по порядку выбора. */
    private fun mentionsOf(local: ChatLocal): List<ChatMention> {
        // С какого места текста искать следующее «@Имя».
        var from = 0
        return local.pickedMentions.mapNotNull { (memberId, name) ->
            // Отрезок упоминания; текст после выбора поправили — упоминания нет.
            val token = "@$name"
            val at = local.composerText.indexOf(token, from)
            if (at < 0) return@mapNotNull null
            from = at + token.length
            ChatMention(memberId, at, token.length)
        }
    }

    /** Начало «@запроса» в конце [text]; `null` — текст не кончается упоминанием. */
    private fun mentionStart(text: String): Int? {
        // Последнее «@»: перед ним начало текста или пробел, после — только буквы и цифры (пусто — все участники).
        val at = text.lastIndexOf('@')
        if (at < 0) return null
        if (at > 0 && !text[at - 1].isWhitespace()) return null
        return at.takeIf { text.substring(it + 1).all(Char::isLetterOrDigit) }
    }

    /** Значения подсказок. */
    private companion object {
        /** Сколько участников показывать в подсказках. */
        const val SUGGESTION_LIMIT: Int = 8
    }
}
