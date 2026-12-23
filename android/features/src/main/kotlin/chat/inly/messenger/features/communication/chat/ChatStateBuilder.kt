/*
 * ChatStateBuilder.kt
 * Inly Android · Features · Общение · Чат
 *
 * Что делает: строит состояние чата из входов: шапка (подпись «печатает…», «в сети», «был(а) …» или «Говорит на …»;
 * в группе — название и число участников), лента (или найденное при поиске), закреп, композер (ответ или изменение,
 * голосовое или видеокружок, C-0054), круг предпросмотра кружка, «почему писать нельзя», окна и просьбы экрана,
 * отложенные сообщения — в список над полем, а не в ленту (C-0069).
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
import chat.inly.messenger.features.communication.chat.presentation.hostOf
import chat.inly.messenger.features.communication.chat.presentation.kindTitle
import chat.inly.messenger.features.communication.chat.presentation.snippet
import chat.inly.messenger.features.communication.groups.memberCountText
import chat.inly.messenger.features.communication.presentation.initialsOf
import chat.inly.messenger.features.communication.presentation.nameOf
import chat.inly.messenger.models.albums.GroupAlbums
import chat.inly.messenger.models.albums.canJoinAlbum
import chat.inly.messenger.models.calendar.CalendarReminder
import chat.inly.messenger.models.calendar.GroupCalendar
import chat.inly.messenger.models.communication.Contact
import chat.inly.messenger.models.groups.GroupChat
import chat.inly.messenger.models.messages.ChatMessage
import chat.inly.messenger.models.messages.MessagesTuning
import chat.inly.messenger.models.messages.ShoppingList
import chat.inly.messenger.models.messages.SosMark
import chat.inly.messenger.services.groups.GroupEntry
import chat.inly.messenger.services.groups.missingAlbums
import chat.inly.messenger.services.groups.missingEvents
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
    /** id группы по ключу чата `g:<id>`; `null` — личный чат. */
    private val groupId: String? = GroupChat.groupId(contactId)

    /**
     * Состояние чата по входам [inputs]; [disappearTimer] — таймер личного чата из истории (C-0068),
     * [disappearSheet] — открыт лист выбора таймера.
     */
    fun build(inputs: ChatInputs, disappearTimer: Int = 0, disappearSheet: Boolean = false): ChatUiState {
        // Контакт и его метка; сообщения чата.
        val contact = inputs.contacts.contacts.firstOrNull { it.id == contactId }
        val label = inputs.labels.label(contactId)
        val messages = inputs.messages.messages(contactId)
        // Группа из каталога: `null` — личный чат или меня в группе больше нет.
        val group = inputs.group
        // Названия, инициалы и фото шапки: в группе — её название, звонков и присутствия нет.
        val groupName = group?.group?.title ?: inputs.groupTitle
        val peerName = if (groupId == null) nameOf(label) else groupNameOf(groupName)
        val canCall = groupId == null && contact != null && !contact.blocked && !contact.deleted
        val messagesEnabled = env.messagesEnabled()
        val canWrite = messagesEnabled && if (groupId == null) canCall else group != null
        val canShop = allowsShopping(group, canWrite)
        // Таймер исчезающих (C-0068) чата и право его менять.
        val timer = timerOf(group, disappearTimer)
        val canChangeTimer = canChangeTimer(group)
        return ChatUiState(
            isFound = groupId != null || !inputs.contacts.isLoaded || contact != null,
            header = ChatUiState.Header(
                peerName,
                if (groupId != null) initialsOf(groupName) else initialsOf(label),
                inputs.photo.takeIf { groupId == null },
                subtitle(contact, inputs, group),
                disappearing = timer > 0,
            ),
            entries = entries(messages, inputs, rowContext(inputs, peerName, SosMark.ended(messages))),
            emptyText = emptyText(inputs.local.searchText, messagesEnabled, groupId != null),
            pinned = pinned(messages, inputs),
            searchText = inputs.local.searchText,
            composer = composer(messages, inputs, canWrite, peerName),
            canWrite = canWrite,
            writeBlocked = if (groupId == null) writeBlocked(contact, messagesEnabled) else null,
            canCall = canCall,
            messagesEnabled = messagesEnabled,
            notice = inputs.local.notice,
            deleteTarget = inputs.local.deleteTarget,
            reportTarget = inputs.local.reportTarget,
            forward = forward(inputs),
            pending = inputs.local.pending,
            viewer = inputs.local.viewer,
            request = inputs.local.request,
            scrollRequest = inputs.local.scrollRequest,
            playback = inputs.playback,
            // Меня удалили из группы: писать некуда, история остаётся.
            hidesComposer = groupId != null && group == null,
            linkPreviewBar = linkPreviewBar(inputs.local),
            videoNote = videoNote(inputs),
            disappearTimer = timer,
            canChangeTimer = canChangeTimer,
            disappearSheet = disappearSheet,
            scheduled = scheduled(messages),
            scheduleSheet = inputs.local.schedule.sheet,
            scheduledList = inputs.local.schedule.list,
            rescheduleId = inputs.local.schedule.rescheduleId,
            simpleMode = inputs.chatPrefs.simpleMode,
            arrivalTarget = arrivalTarget(canWrite, group),
            canShop = canShop,
            shopping = shopping(messages, canShop, inputs.local.shoppingOpen),
            calendar = calendar(messages, group.takeIf { canShop }, inputs),
            albums = albums(messages, group.takeIf { canShop && inputs.local.albumsOpen }),
        )
    }

    /** Сводим операции только пока список открыт. */
    private fun shopping(messages: List<ChatMessage>, allowed: Boolean, open: Boolean): ShoppingList? =
        if (allowed && open) ShoppingList.from(messages) else null

    /** Альбомы и фото, которые можно в них добавить; считаем только при открытом листе. */
    private fun albums(messages: List<ChatMessage>, group: GroupEntry?): AlbumsUi? = group?.let {
        AlbumsUi(
            albums = GroupAlbums.from(messages),
            photos = messages.filter(ChatMessage::canJoinAlbum).sortedByDescending(ChatMessage::createdAt),
            canShare = !it.missingAlbums(messages).isEmpty,
        )
    }

    /** События и личные напоминания открытого календаря. */
    private fun calendar(messages: List<ChatMessage>, group: GroupEntry?, inputs: ChatInputs): CalendarUi? {
        if (group == null || !inputs.local.calendarOpen) return null
        // Ключи напоминаний хранят и чат, и событие.
        val prefix = CalendarReminder.prefix(contactId)
        return CalendarUi(
            calendar = GroupCalendar.from(messages),
            reminders = inputs.chatPrefs.reminders.filterKeys { it.startsWith(prefix) }
                .mapKeys { it.key.removePrefix(prefix) },
            canShare = group.missingEvents(messages, env.wallClock.nowEpochSeconds(), env.zone()).isNotEmpty(),
        )
    }

    /** Меню передаёт ключ именно того чата, для которого было показано. */
    private fun arrivalTarget(canWrite: Boolean, group: GroupEntry?): String? =
        contactId.takeIf { canWrite && (groupId == null || group?.allowsArrival(contactId) == true) }

    /** Покупки и календарь доступны только участникам обычной группы, открытой сейчас. */
    private fun allowsShopping(entry: GroupEntry?, canWrite: Boolean): Boolean {
        // У покинутой группы и в личном чате нет записи в каталоге.
        val group = entry?.group ?: return false
        return canWrite && !group.isChannel && group.chatKey == contactId
    }

    /**
     * Отложенные сообщения (C-0069): свои, ещё не доставленные сервером, ближайшие первыми. В ленту они не попадают:
     * собеседник их не видит, да и время отправки ещё не наступило.
     */
    private fun scheduled(messages: List<ChatMessage>): ImmutableList<ChatUiState.ScheduledItem> =
        messages.filter(ChatMessage::isScheduled)
            .sortedBy { it.deliverAt ?: 0L }
            .mapNotNull { message ->
                // Текст строки: начало текста или название вложения.
                val text = message.displayText?.let { UiText.Raw(snippet(it)) } ?: message.attachment?.kindTitle()
                text?.let { ChatUiState.ScheduledItem(message.id, it, message.deliverAt ?: 0L) }
            }
            .toImmutableList()

    /** Таймер исчезающих (C-0068): личный — из истории [personal], группа — её открытое поле `disappear_s`. */
    private fun timerOf(group: GroupEntry?, personal: Int): Int =
        if (groupId == null) personal else group?.group?.disappearS ?: 0

    /** Менять таймер: в личном чате любой из двоих, в группе — владелец и админ. */
    private fun canChangeTimer(group: GroupEntry?): Boolean =
        if (groupId == null) true else group?.group?.myRole?.canManage == true

    /**
     * Круг предпросмотра записи видеокружка (C-0054): пока идёт сеанс — прогресс до предела записи и время словами.
     */
    private fun videoNote(inputs: ChatInputs): ChatUiState.VideoNote? {
        if (!inputs.local.videoNoteActive) return null
        // Сколько записано кружка и предел записи, секунд.
        val elapsed = inputs.videoNoteRecording.elapsedMs
        val limitMs = MessagesTuning.VIDEO_NOTE_MAX_SECONDS * MILLIS
        return ChatUiState.VideoNote(
            progress = (elapsed.toFloat() / limitMs).coerceIn(0f, 1f),
            elapsed = ChatFormat.duration(elapsed.toInt()),
        )
    }

    /**
     * Плашка превью ссылки над полем ввода (C-0053): готовый черновик, загрузка или ничего. При правке превью нет:
     * оно относится к новому сообщению.
     */
    private fun linkPreviewBar(local: ChatLocal): ChatUiState.LinkPreviewBar? {
        if (local.editingId != null) return null
        // Готовый черновик: заголовок, сайт и картинка из него.
        local.linkDraft?.let { draft ->
            // Поля превью и хост ссылки, если сайт не указан.
            val preview = draft.preview
            val host = hostOf(preview.url)
            return ChatUiState.LinkPreviewBar(
                url = preview.url,
                title = preview.title?.takeIf(String::isNotBlank) ?: preview.site ?: host,
                site = preview.site?.takeIf(String::isNotBlank) ?: host,
                imageFile = draft.image?.localFile,
                loading = false,
            )
        }
        // Идёт загрузка: хост ссылки вместо заголовка и сайта.
        val loadingUrl = local.linkLoadingUrl ?: return null
        // Хост загружаемой ссылки: его видно, пока нет заголовка.
        val host = hostOf(loadingUrl)
        return ChatUiState.LinkPreviewBar(
            url = loadingUrl,
            title = host,
            site = host,
            imageFile = null,
            loading = true,
        )
    }

    /** Название группы; группы уже нет в каталоге и название неизвестно — «Группа», не «Контакт Inly» (C-0066). */
    private fun groupNameOf(title: String?): UiText =
        if (title.isNullOrBlank()) UiText.Res(R.string.groups_chat_untitled) else UiText.Raw(title)

    /** Окружение строк ленты: язык, пояс, предел файла и, в группе, отправители и права моей роли. */
    private fun rowContext(
        inputs: ChatInputs,
        peerName: UiText,
        endedSos: Set<Pair<Boolean, String>>,
    ): RowContext {
        // Группа чата: её участники решают, чьё имя показать над сообщением.
        val group = inputs.group
        return RowContext(
            peerName = peerName,
            locale = env.locale(),
            zone = env.zone(),
            maxFileBytes = env.maxFileBytes(),
            senderName = { message -> group?.let { entry -> senderNameOf(message, inputs, entry) } },
            myMemberId = group?.group?.myMemberId,
            canManage = group?.group?.myRole?.canManage == true,
            members = group?.members?.map { it.memberId }?.toSet(),
            endedSos = endedSos,
        )
    }

    /** Имя отправителя сообщения группы: метка моего контакта, его собственное имя из содержимого или «Участник». */
    private fun senderNameOf(message: ChatMessage, inputs: ChatInputs, group: GroupEntry): UiText {
        // Моя строка контакта: участник группы может быть моим контактом (protocol/groups.md).
        val contactId = group.member(message.senderMemberId)?.contactId
        // Имя, которое отправитель сам написал в содержимое (`n`).
        val written = message.senderName
        return when {
            contactId != null -> nameOf(inputs.labels.label(contactId))
            written.isNullOrBlank() -> UiText.Res(R.string.groups_member_unknown)
            else -> UiText.Raw(written)
        }
    }

    /** Подпись под именем: блок или удалён, «печатает…», «в сети», «был(а) …»; иначе нечего показать. */
    private fun subtitle(contact: Contact?, inputs: ChatInputs, group: GroupEntry?): UiText? {
        // Группа: «печатает…» или число участников; меня удалили — так и пишем.
        if (groupId != null) return groupSubtitle(inputs, group)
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

    /** Подпись шапки группы: «Вы больше не участник», «печатает…» или «N участников». */
    private fun groupSubtitle(inputs: ChatInputs, group: GroupEntry?): UiText = when {
        group == null -> UiText.Res(R.string.groups_chat_left)
        contactId in inputs.messages.typing -> UiText.Res(R.string.chat_header_typing)
        else -> memberCountText(group.group.memberCount)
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
    private fun entries(
        messages: List<ChatMessage>,
        inputs: ChatInputs,
        context: RowContext,
    ): ImmutableList<ChatEntry> {
        // Поиск с непустым запросом показывает только найденное.
        val query = inputs.local.searchText.orEmpty()
        val searching = inputs.local.searchText != null && query.isNotBlank()
        // Отложенные доставки в ленте нет — ни при поиске, ни без него (C-0069).
        val sent = messages.filterNot(ChatMessage::isUnsent)
        val shown = if (searching) ChatTimelineBuilder.matching(sent, query) else sent
        // Закреплённые сообщения чата.
        val pinnedIds = inputs.chatPrefs.pinnedMessages[contactId].orEmpty().toSet()
        return ChatTimelineBuilder.entries(
            messages = shown,
            context = context,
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
    private fun emptyText(search: String?, messagesEnabled: Boolean, isGroup: Boolean): UiText = when {
        search != null -> UiText.Res(R.string.chat_search_empty)
        isGroup -> UiText.Res(R.string.groups_chat_empty)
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
            .filter { !it.deleted && !it.isUnsent && (it.id in ids || it.clientId in ids) }
            .mapNotNull { message ->
                // Текст закрепа: начало текста или название вложения.
                val text = message.displayText?.let { UiText.Raw(snippet(it)) } ?: message.attachment?.kindTitle()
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
            voice = if (canWrite && env.attachmentsEnabled()) voice(inputs) else null,
            mentions = local.mentionSuggestions.toImmutableList(),
            editing = local.editingId != null,
        )
    }

    /**
     * Запись кнопкой: голосовое или кружок (C-0054). Во время сеанса кружка полоса записи показывает его таймер и
     * «замок», иначе — голосового.
     */
    private fun voice(inputs: ChatInputs): ChatUiState.Voice {
        // Идёт сеанс кружка: круг показан, запись ведёт VideoNoteRecorder.
        val note = inputs.local.videoNoteActive
        val elapsed = if (note) inputs.videoNoteRecording.elapsedMs else inputs.recording.elapsedMs
        return ChatUiState.Voice(
            isRecording = note || inputs.recording.isRecording,
            isLocked = if (note) inputs.local.videoNoteLocked else inputs.local.voiceLocked,
            elapsed = ChatFormat.duration(elapsed.toInt()),
            videoMode = inputs.videoNotesAvailable && inputs.chatPrefs.videoNoteMode,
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

    /** Значения состояний. */
    private companion object {
        /** Миллисекунд в секунде: предел записи кружка задан в секундах. */
        const val MILLIS = 1_000
    }
}
