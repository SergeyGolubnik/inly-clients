/*
 * ChatStateBuilder.kt
 * Inly Android · Features · Общение · Чат
 *
 * Что делает: строит состояние чата из входов: шапка (подпись «печатает…», «в сети», «был(а) …» или «Говорит на …»),
 * лента (или найденное при поиске), закреп, композер (ответ или изменение, голосовое), «почему писать нельзя»,
 * окна и просьбы экрана.
 * Зачем: все правила показа — в одной чистой функции, проверяемой тестом (ADR-0009 iOS); ViewModel только собирает
 * потоки и вызывает её.
 * Связи: ChatInputs, ChatTimelineBuilder, ChatFormat; пользуется ChatViewModel; аналог на iOS — вычисляемые свойства
 * ContactChatViewModel.
 */

package chat.inly.messenger.features.communication.chat

import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.features.communication.chat.model.ChatEntry
import chat.inly.messenger.features.communication.chat.presentation.ChatFormat
import chat.inly.messenger.features.communication.chat.presentation.ChatTimelineBuilder
import chat.inly.messenger.features.communication.chat.presentation.RowContext
import chat.inly.messenger.features.communication.chat.presentation.TimelineMarks
import chat.inly.messenger.features.communication.chat.presentation.snippet
import chat.inly.messenger.features.communication.chat.presentation.title
import chat.inly.messenger.features.communication.presentation.initialsOf
import chat.inly.messenger.features.communication.presentation.nameOf
import chat.inly.messenger.models.communication.Contact
import chat.inly.messenger.models.messages.ChatMessage
import chat.inly.messenger.services.messages.PeerPresence
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import java.time.LocalDate

/**
 * Построитель состояния чата.
 *
 * @property contactId контакт чата.
 * @property env окружение: часы, язык, пояс, пределы.
 */
internal class ChatStateBuilder(private val contactId: String, private val env: ChatEnvironment) {
    /** Состояние чата по входам [inputs]. */
    fun build(inputs: ChatInputs): ChatUiState {
        // Контакт и имя; сообщения чата и сегодняшний день.
        val contact = inputs.contacts.contacts.firstOrNull { it.id == contactId }
        val label = inputs.labels.label(contactId)
        val messages = inputs.messages.messages(contactId)
        val canCall = contact != null && !contact.blocked && !contact.deleted
        val messagesEnabled = env.messagesEnabled()
        val canWrite = messagesEnabled && canCall
        return ChatUiState(
            isFound = !inputs.contacts.isLoaded || contact != null,
            header = ChatUiState.Header(nameOf(label), initialsOf(label), inputs.photo, subtitle(contact, inputs)),
            entries = entries(messages, inputs, nameOf(label)),
            emptyText = emptyText(inputs.local.searchText, messagesEnabled),
            pinned = pinned(messages, inputs),
            searchText = inputs.local.searchText,
            composer = composer(messages, inputs, canWrite, nameOf(label)),
            canWrite = canWrite,
            writeBlocked = writeBlocked(contact, messagesEnabled),
            canCall = canCall,
            messagesEnabled = messagesEnabled,
            notice = inputs.local.notice,
            deleteTarget = inputs.local.deleteTarget,
            forward = forward(inputs),
            pending = inputs.local.pending,
            viewer = inputs.local.viewer,
            request = inputs.local.request,
            scrollRequest = inputs.local.scrollRequest,
            playback = inputs.playback,
        )
    }

    /** Подпись под именем: блок или удалён, «печатает…», «в сети», «был(а) …»; иначе нечего показать. */
    private fun subtitle(contact: Contact?, inputs: ChatInputs): UiText? {
        if (contact == null) return null
        // Присутствие собеседника.
        val presence = inputs.messages.presence[contactId]
        return when {
            contact.deleted -> UiText.Res(R.string.communication_contact_deleted)
            contact.blocked -> UiText.Res(R.string.communication_contact_blocked)
            contactId in inputs.messages.typing -> UiText.Res(R.string.chat_header_typing)
            presence?.online == true -> UiText.Res(R.string.chat_header_online)
            presence?.lastSeenAt != null -> UiText.Res(R.string.chat_header_lastSeen, lastSeen(presence))
            else -> null
        }
    }

    /** «Был(а) в сети»: сегодня — время, иначе дата. */
    private fun lastSeen(presence: PeerPresence): String {
        // Секунды последнего захода.
        val seconds = presence.lastSeenAt ?: return ""
        // Сегодня ли заходил собеседник.
        val zone = env.zone()
        val today = LocalDate.now(zone)
        return if (ChatFormat.day(seconds, zone) == today) {
            ChatFormat.time(seconds, env.locale(), zone)
        } else {
            (ChatFormat.dayTitle(ChatFormat.day(seconds, zone), today, env.locale()) as? UiText.Raw)?.value
                ?: ChatFormat.time(seconds, env.locale(), zone)
        }
    }

    /** Лента: все сообщения или найденные по запросу. */
    private fun entries(messages: List<ChatMessage>, inputs: ChatInputs, peerName: UiText): ImmutableList<ChatEntry> {
        // Поиск с непустым запросом показывает только найденное.
        val query = inputs.local.searchText.orEmpty()
        val searching = inputs.local.searchText != null && query.isNotBlank()
        val shown = if (searching) ChatTimelineBuilder.matching(messages, query) else messages
        // Закреплённые сообщения чата.
        val pinnedIds = inputs.chatPrefs.pinnedMessages[contactId].orEmpty().toSet()
        return ChatTimelineBuilder.entries(
            messages = shown,
            context = RowContext(peerName, env.locale(), env.zone(), env.maxFileBytes()),
            marks = TimelineMarks(
                firstUnreadId = if (searching) null else inputs.local.firstUnreadId,
                pinnedIds = pinnedIds,
                highlightedId = inputs.local.highlightedId,
            ),
            today = LocalDate.now(env.zone()),
            // Звонки — в обычной ленте; при поиске ищутся только сообщения.
            calls = if (searching) emptyList() else inputs.calls,
        ).toImmutableList()
    }

    /** Пустая лента: при поиске — «Ничего не найдено»; иначе подсказка. */
    private fun emptyText(search: String?, messagesEnabled: Boolean): UiText = when {
        search != null -> UiText.Res(R.string.chat_search_empty)
        messagesEnabled -> UiText.Res(R.string.chat_empty)
        else -> UiText.Res(R.string.communication_chat_empty)
    }

    /**
     * Закреплённые (C-0056): самые новые по ленте первыми; у каждого начало текста или название вложения.
     * Сообщения нет в ленте или оно удалено — его закрепа не видно.
     */
    private fun pinned(messages: List<ChatMessage>, inputs: ChatInputs): ImmutableList<ChatUiState.Pinned> {
        // Id закреплённых сообщений.
        val ids = inputs.chatPrefs.pinnedMessages[contactId].orEmpty().toSet()
        if (ids.isEmpty()) return persistentListOf()
        return messages.asReversed()
            .filter { !it.deleted && (it.id in ids || it.clientId in ids) }
            .mapNotNull { message ->
                // Текст закрепа: начало текста или название вложения.
                val text = message.displayText?.let { UiText.Raw(snippet(it)) } ?: message.attachment?.kind?.title()
                text?.let { ChatUiState.Pinned(message.id, it) }
            }
            .toImmutableList()
    }

    /** Композер: текст, ответ или изменение, «скрепка» и голосовое. */
    private fun composer(
        messages: List<ChatMessage>,
        inputs: ChatInputs,
        canWrite: Boolean,
        peerName: UiText,
    ): ChatUiState.Composer {
        // Локальное состояние экрана.
        val local = inputs.local
        // Сообщение, на которое ответ или которое правится.
        val target = (local.editingId ?: local.replyingToId)?.let { id -> messages.firstOrNull { it.matches(id) } }
        return ChatUiState.Composer(
            text = local.composerText,
            canSend = local.composerText.isNotBlank(),
            accessoryTitle = when {
                local.editingId != null -> UiText.Res(R.string.chat_composer_editing)
                target != null -> UiText.Res(
                    R.string.chat_composer_replyTo,
                    if (target.outgoing) UiText.Res(R.string.chat_you) else peerName,
                )
                else -> null
            },
            accessoryText = target?.displayText?.let(::snippet) ?: target?.attachment?.let { null },
            canAttach = canWrite && env.attachmentsEnabled(),
            voice = if (canWrite && env.attachmentsEnabled()) {
                ChatUiState.Voice(
                    isRecording = inputs.recording.isRecording,
                    isLocked = local.voiceLocked,
                    elapsed = ChatFormat.duration(inputs.recording.elapsedMs.toInt()),
                )
            } else {
                null
            },
        )
    }

    /** Почему писать нельзя; `null` — можно или сообщений нет вовсе. */
    private fun writeBlocked(contact: Contact?, messagesEnabled: Boolean): UiText? = when {
        !messagesEnabled || contact == null -> null
        contact.deleted -> UiText.Res(R.string.chat_composer_peerDeleted)
        contact.blocked -> UiText.Res(R.string.chat_composer_blocked)
        else -> null
    }

    /** Лист «Переслать»: другие доступные контакты. */
    private fun forward(inputs: ChatInputs): ChatUiState.Forward? {
        // Сообщение, для которого открыт лист.
        val target = inputs.local.forwardTarget ?: return null
        // Другие доступные контакты.
        val rows = inputs.contacts.contacts
            .filter { it.id != contactId && !it.blocked && !it.deleted }
            .map { contact ->
                // Метка контакта.
                val label = inputs.labels.label(contact.id)
                ChatUiState.ForwardRow(contact.id, nameOf(label), initialsOf(label))
            }
        return ChatUiState.Forward(target, rows.toImmutableList())
    }
}
