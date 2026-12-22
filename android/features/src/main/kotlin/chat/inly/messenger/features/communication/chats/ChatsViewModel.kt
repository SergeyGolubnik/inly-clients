/*
 * ChatsViewModel.kt
 * Inly Android · Общение · Чаты · ViewModel
 *
 * Что делает: собирает вкладку «Чаты» из контактов сервера, меток телефона и фото профилей: имя, подпись, аватар;
 * сортирует по последнему звонку, затем по давности добавления; заблокированных в списке нет; при запросе ищет чаты по
 * имени и сообщения всех чатов (C-0045).
 * Зачем: список контактов — единственный вход в «Общение» (iOS 2.0, ADR-0035); имена живут только на телефоне.
 * Связи: пользуется CommunicationService, CommunicationPreferences, AvatarService, ChatServices; показывает
 * ChatsScreen; текст — ContactDisplay; найденные сообщения — MessageSearchResult. Аналог на iOS —
 * CommunicationViewModel.
 */

package chat.inly.messenger.features.communication.chats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.core.util.WallClock
import chat.inly.messenger.features.communication.channels.channelChatSubtitle
import chat.inly.messenger.features.communication.groups.memberCountText
import chat.inly.messenger.features.communication.model.ChatRow
import chat.inly.messenger.features.communication.presentation.generalText
import chat.inly.messenger.features.communication.presentation.initialsOf
import chat.inly.messenger.features.communication.presentation.nameOf
import chat.inly.messenger.features.communication.presentation.subtitle
import chat.inly.messenger.models.communication.AvatarPhoto
import chat.inly.messenger.models.communication.Contact
import chat.inly.messenger.models.groups.GroupChat
import chat.inly.messenger.models.messages.ChatMessage
import chat.inly.messenger.services.call.CallLauncher
import chat.inly.messenger.services.call.CallState
import chat.inly.messenger.services.communication.AvatarService
import chat.inly.messenger.services.communication.CommunicationPreferences
import chat.inly.messenger.services.communication.CommunicationResult
import chat.inly.messenger.services.communication.CommunicationService
import chat.inly.messenger.services.communication.CommunicationState
import chat.inly.messenger.services.groupcall.GroupCallInfo
import chat.inly.messenger.services.groupcall.GroupCalls
import chat.inly.messenger.services.groups.GroupEntry
import chat.inly.messenger.services.groups.GroupResult
import chat.inly.messenger.services.groups.GroupsService
import chat.inly.messenger.services.messages.ChatPreferences
import chat.inly.messenger.services.messages.ChatPrefs
import chat.inly.messenger.services.messages.ChatServices
import chat.inly.messenger.services.messages.MessagesState
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.ZoneId
import java.util.Locale

/**
 * ViewModel вкладки «Чаты».
 *
 * @property communication контакты и приглашения.
 * @property preferences метки контактов на телефоне.
 * @property avatars фото контактов.
 * @property chat сообщения и закрепы чатов: последнее сообщение, непрочитанные, порядок списка.
 * @param personalCall состояние личного звонка для доступности кнопки на карточке.
 * @param callLauncher штатный запуск личного аудиозвонка, как на экране набора.
 * @property groups группы (C-0051): строки в списке и «Без звука»; `null` — сборка без групп (тесты).
 * @property wallClock часы телефона: «был в сети» считается от них.
 * @property locale язык интерфейса: названия языков.
 * @property zone часовой пояс: время последнего сообщения.
 * @param channelPostTimes время последнего поста каждого канала для сортировки чатов.
 * @property groupCalls известные активные комнаты для подписи группы.
 */
@OptIn(ExperimentalCoroutinesApi::class)
public class ChatsViewModel(
    private val communication: CommunicationService,
    private val preferences: CommunicationPreferences,
    private val avatars: AvatarService,
    private val chat: ChatServices,
    callLauncher: CallLauncher,
    personalCall: StateFlow<CallState>,
    private val groups: GroupsService? = null,
    private val wallClock: WallClock = WallClock { System.currentTimeMillis() / MILLIS_PER_SECOND },
    private val locale: () -> Locale = Locale::getDefault,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
    channelPostTimes: Flow<Map<String, Long>> = chat.channels?.lastPostTimes ?: flowOf(emptyMap()),
    private val groupCalls: GroupCalls? = null,
) : ViewModel() {
    /** Фото контактов: загружаются по мере появления контактов и версий фото, не блокируя список. */
    private val photos: Flow<Map<String, AvatarPhoto>> = communication.state
        .map { it.contacts }
        .distinctUntilChanged()
        .mapLatest { contacts ->
            contacts.mapNotNull { contact -> avatars.contactPhoto(contact)?.let { contact.id to it } }.toMap()
        }
        .onStart { emit(emptyMap()) }

    /** Что изменилось в сообщениях: список перестраивается с последним сообщением, числом непрочитанных и закрепами. */
    private val messageSource: Flow<Pair<MessagesState, ChatPrefs>> =
        combine(chat.messages.state, chat.preferences.prefs, ::Pair)

    /** Сообщение пользователю о закрепе: «можно закрепить не больше трёх». */
    private val notice = MutableStateFlow<UiText?>(null)

    /** Чат, о котором открыт вопрос об удалении. */
    private val deleting = MutableStateFlow<ChatDeleteCandidate?>(null)

    /** Запрос поиска по чатам и сообщениям; пусто — поиска нет. */
    private val query = MutableStateFlow("")

    /** Сверка звонков относится к одному показу вкладки. */
    private var groupRefresh: Job? = null

    /** Состав звонка меняется независимо от каталога групп и сообщений. */
    private val groupSource = combine(
        groups?.groups ?: flowOf(emptyList()),
        groupCalls?.active ?: flowOf(emptyMap()),
        ::GroupRows,
    )

    /** Показываем список сразу, пока с диска читаются времена постов. */
    private val extras: Flow<Extras> =
        combine(notice, deleting, query, groupSource, channelPostTimes.onStart { emit(emptyMap()) }, ::Extras)

    /** Состояние вкладки. */
    public val uiState: StateFlow<ChatsUiState> =
        combine(communication.state, preferences.prefs, photos, messageSource, extras) {
                state, prefs, photoMap, (messages, chatPrefs), own ->
            // Состояние вкладки; сообщение о закрепе важнее ошибки загрузки.
            val base = stateOf(state, prefs.names, photoMap, messages, chatPrefs, own)
            base.copy(
                failure = own.notice ?: state.failure?.generalText(),
                deleteCandidate = own.deleting,
            )
        }.stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            ChatsUiState(),
        )

    /** Управление карточками и начало звонка с них. */
    internal val simple = SimpleChatActions(
        chat.preferences,
        communication,
        callLauncher,
        personalCall,
        groupCalls?.state,
        viewModelScope,
    )

    /** Закрепить чат [id] вверху списка или открепить; больше трёх закрепить нельзя — об этом сообщается. */
    public fun onTogglePin(id: String) {
        // Закреплён ли чат сейчас и итог смены.
        val pinned = id in chat.preferences.prefs.value.pinnedChats
        if (!chat.preferences.setPinnedChat(id, !pinned)) {
            notice.value = UiText.Res(R.string.chat_list_pinLimit, ChatPreferences.PINNED_CHATS_LIMIT)
        }
    }

    /** Запрос поиска по чатам и сообщениям изменился: список и блок «Сообщения» пересобираются. */
    public fun onSearchText(text: String) {
        query.value = text
    }

    /** «Без звука» / «Со звуком» у чата [id]: у группы — в настройках группы, у контакта — на сервере контактов. */
    public fun onToggleMute(id: String) {
        // Группа: «без звука» живёт в её настройках (C-0051).
        val groupId = GroupChat.groupId(id)
        if (groupId != null) {
            muteGroup(groupId)
            return
        }
        // Сейчас ли чат без звука; нет контакта — менять нечего.
        val muted = communication.state.value.contacts.firstOrNull { it.id == id }?.muted ?: return
        viewModelScope.launch {
            if (communication.updateContact(id, muted = !muted) is CommunicationResult.Failed) {
                notice.value = UiText.Res(R.string.chat_list_failed)
            }
        }
    }

    /** «Без звука» группы [groupId] переключается на сервере групп; отказ — сообщение над списком. */
    private fun muteGroup(groupId: String) {
        // Сервис групп; `null` — сборка без групп, менять нечего.
        val service = groups ?: return
        // Группа в списке: её «без звука» и переключается.
        val entry = service.groups.value.firstOrNull { it.group.id.equals(groupId, ignoreCase = true) } ?: return
        viewModelScope.launch {
            if (service.setMuted(groupId, !entry.group.muted) is GroupResult.Failed) {
                notice.value = UiText.Res(R.string.chat_list_failed)
            }
        }
    }

    /** «В архив» / «Из архива» у чата [id]: архив только на этом телефоне, закреп при архивации снимается. */
    public fun onToggleArchive(id: String) {
        chat.preferences.setArchivedChat(id, id !in chat.preferences.prefs.value.archivedChats)
    }

    /** «Удалить» у чата [id]: открывает вопрос с именем собеседника. */
    public fun onAskDelete(id: String) {
        // Группу из списка не удаляют: из неё выходят в «Инфо о группе» (C-0051).
        if (GroupChat.isGroup(id)) return
        // Строка чата для имени в вопросе.
        val row = uiState.value.rows.firstOrNull { it.id == id } ?: return
        deleting.value = ChatDeleteCandidate(id, row.title)
    }

    /** Ответ на вопрос об удалении: «Удалить чат» стирает контакт на сервере и переписку на телефоне. */
    public fun onDeleteAnswered(confirmed: Boolean) {
        // Выбранный чат; вопрос закрывается при любом ответе.
        val candidate = deleting.value ?: return
        deleting.value = null
        if (!confirmed) return
        viewModelScope.launch {
            when (communication.deleteContact(candidate.id)) {
                is CommunicationResult.Done -> {
                    chat.messages.clearChat(candidate.id)
                    chat.calls.forget(candidate.id)
                }
                is CommunicationResult.Failed -> notice.value = UiText.Res(R.string.chat_list_failed)
            }
        }
    }

    /** Вкладка появилась на экране: список обновляется с сервера (новый контакт, смена фото собеседника, группы). */
    public fun onAppear() {
        notice.value = null
        viewModelScope.launch { communication.refresh() }
        groupRefresh?.cancel()
        groupRefresh = viewModelScope.launch {
            groups?.refresh()
            refreshKnownCalls()
        }
    }

    /** Уход с вкладки прерывает сверку комнат. */
    public fun onDisappear() {
        groupRefresh?.cancel()
        groupRefresh = null
    }

    /** После паузы сверить только известные комнаты в доступных группах. */
    private suspend fun refreshKnownCalls() {
        // Пока ждём ответ одной комнаты, другую группу могли удалить или звонок в ней мог закончиться.
        val calls = groupCalls ?: return
        val directory = groups ?: return
        for (id in calls.active.value.keys) {
            // Идентификаторы в active хранятся в нижнем регистре.
            val available = directory.groups.value.any {
                !it.group.isChannel && it.group.id.equals(id, ignoreCase = true)
            }
            if (available && id in calls.active.value) calls.refreshActive(id)
        }
    }

    /** Повторить загрузку списка после отказа. */
    public fun onRetry() {
        onAppear()
    }

    /**
     * Состояние вкладки по контактам [state], меткам [labels], фото [photoMap], сообщениям [messages], закрепам
     * [chatPrefs] и тому, что пришло извне списка ([own]: поиск и группы).
     */
    private fun stateOf(
        state: CommunicationState,
        labels: Map<String, String>,
        photoMap: Map<String, AvatarPhoto>,
        messages: MessagesState,
        chatPrefs: ChatPrefs,
        own: Extras,
    ): ChatsUiState {
        // Закрепы по порядку: закреплённые чаты идут первыми.
        val pins = chatPrefs.pinnedChats
        // Последняя активность личного чата: сообщение, звонок или создание контакта.
        val contactActivity = { contact: Contact ->
            maxOf(
                messages.messages(contact.id).lastOrNull { !it.isUnsent }?.createdAt ?: 0L,
                contact.lastCallAt ?: contact.createdAt ?: 0L,
            )
        }
        // Строки контактов с последней активностью: заблокированные в списке не показываются.
        val contactRows = state.contacts
            .filterNot { it.blocked }
            .map { contact -> contactRow(contact, labels, photoMap, messages, chatPrefs) to contactActivity(contact) }
        // Лента канала хранится отдельно от истории сообщений группы.
        val groupRows = own.groups.entries.map { entry ->
            // Звонок влияет только на подпись, порядок остаётся по сообщениям и постам.
            val row = groupRow(entry, messages, chatPrefs, own.groups.calls[entry.group.id.lowercase()])
            row to groupActivity(entry, messages, own.postTimes[entry.group.id])
        }
        // Строки контактов и групп в общем порядке: закрепы, затем последняя активность.
        val all = (contactRows + groupRows)
            .sortedWith(
                compareBy<Pair<ChatRow, Long>> { (row, _) ->
                    pins.indexOf(row.id).let { if (it < 0) Int.MAX_VALUE else it }
                }.thenByDescending { (_, activity) -> activity },
            )
            .map { (row, _) -> row }
        // Имена чатов по id: фильтр списка и блок «Сообщения» (включая архив, удалённые контакты и группы).
        val names = state.contacts.associate { contact -> contact.id to nameOf(labels[contact.id]) } +
            own.groups.entries.associate { entry -> GroupChat.key(entry.group.id) to UiText.Raw(entry.group.title) }
        // Запрос поиска без пробелов по краям.
        val needle = own.search.trim()
        // Строки: при поиске — только совпадения по имени (архивные вместе с остальными), иначе без архива.
        val rows = if (needle.isEmpty()) all.filterNot { it.isArchived } else all.filter { matches(it.title, needle) }
        // Архив при поиске не показывается: найденные чаты уже в общем списке.
        val archived = if (needle.isEmpty()) all.filter { it.isArchived } else emptyList()
        // Поиск в обычном списке не должен скрывать избранное или менять его порядок.
        val choices = all.filter { chatPrefs.simpleMode && it.canFavorite && !it.isArchived }.associateBy { it.id }
        return ChatsUiState(
            simpleMode = chatPrefs.simpleMode,
            choices = choices.values.toImmutableList(),
            favorites = chatPrefs.favorites.mapNotNull(choices::get).toImmutableList(),
            rows = rows.toImmutableList(),
            archived = archived.toImmutableList(),
            isLoaded = state.isLoaded,
            searchText = own.search,
            messageResults = messageResultsOf(messages, names, needle),
            showsSearch = state.contacts.size > SEARCH_THRESHOLD ||
                messages.chats.isNotEmpty() ||
                own.groups.entries.isNotEmpty(),
        )
    }

    /** Строка личного чата [contact]: имя, подпись, фото, время последнего сообщения и непрочитанные. */
    private fun contactRow(
        contact: Contact,
        labels: Map<String, String>,
        photoMap: Map<String, AvatarPhoto>,
        messages: MessagesState,
        chatPrefs: ChatPrefs,
    ): ChatRow {
        // Метка пользователя, если он записал контакт, и последнее сообщение чата.
        val label = labels[contact.id]
        // Отложенное не считается последним: до отправки его не видно никому (C-0069, ADR-076).
        val last = messages.messages(contact.id).lastOrNull { !it.isUnsent }
        return ChatRow(
            id = contact.id,
            title = nameOf(label),
            // Неотправленный текст важнее последнего сообщения (C-0046).
            subtitle = draftPreview(chatPrefs.drafts[contact.id])
                ?: last?.previewText()
                ?: contact.subtitle(wallClock.nowEpochSeconds()),
            initials = initialsOf(label),
            photo = photoMap[contact.id],
            time = last?.previewTime(wallClock.nowEpochSeconds(), locale(), zone()),
            unread = messages.unread(contact.id),
            isPinned = contact.id in chatPrefs.pinnedChats,
            isMuted = contact.muted,
            canFavorite = !contact.deleted,
            isArchived = contact.id in chatPrefs.archivedChats,
        )
    }

    /**
     * Строка группы [entry]: название, подпись, время, непрочитанные, закреп, «без звука» (C-0051) и значок «@»
     * у непрочитанного упоминания меня (C-0052).
     */
    private fun groupRow(
        entry: GroupEntry,
        messages: MessagesState,
        chatPrefs: ChatPrefs,
        call: GroupCallInfo?,
    ): ChatRow {
        // Ключ чата группы: под ним лежат её сообщения.
        val key = GroupChat.key(entry.group.id)
        // Часы и язык на момент сборки строки.
        val now = wallClock.nowEpochSeconds()
        val language = locale()
        // Последнее сообщение группы.
        val last = messages.messages(key).lastOrNull { !it.isUnsent }
        return ChatRow(
            id = key,
            title = UiText.Raw(entry.group.title),
            // Активный звонок важнее черновика и обычного превью. У каналов звонков нет.
            subtitle = call?.takeUnless { entry.group.isChannel }?.let {
                UiText.Res(R.string.groupCall_bannerAndroid, it.participants.size)
            } ?: draftPreview(chatPrefs.drafts[key])
                ?: if (entry.group.isChannel) {
                    channelChatSubtitle(entry.group.subscriberCount)
                } else {
                    last?.previewText() ?: memberCountText(entry.group.memberCount)
                },
            initials = initialsOf(entry.group.title),
            time = last?.previewTime(now, language, zone()),
            unread = messages.unread(key),
            isPinned = key in chatPrefs.pinnedChats,
            isMuted = entry.group.muted,
            canFavorite = !entry.group.isChannel,
            isArchived = key in chatPrefs.archivedChats,
            hasMention = mentionOf(entry, messages),
        )
    }

    /** У группы непрочитанное упоминание меня: «@Имя» в тексте или ответ на моё сообщение (C-0052, ADR-072). */
    private fun mentionOf(entry: GroupEntry, messages: MessagesState): Boolean {
        // Лента группы: под ключом `g:<id>` лежат её сообщения.
        val chat = messages.messages(GroupChat.key(entry.group.id))
        // Мой `member_id`: по нему узнаётся упоминание.
        val me = entry.group.myMemberId
        return chat.any { message -> message.isUnread && (message.mentions(me) || repliesToMe(message, chat)) }
    }

    /** Сообщение [message] — ответ на моё: цитата указывает на моё отправленное сообщение этого чата. */
    private fun repliesToMe(message: ChatMessage, chat: List<ChatMessage>): Boolean {
        // Id сообщения из цитаты.
        val replied = message.replyTo ?: return false
        return chat.any { it.outgoing && it.matches(replied) }
    }

    /** Последняя активность группы [entry]: сообщение, пост канала [lastPostAt] или создание группы. */
    private fun groupActivity(entry: GroupEntry, messages: MessagesState, lastPostAt: Long?): Long = maxOf(
        messages.messages(GroupChat.key(entry.group.id)).lastOrNull { !it.isUnsent }?.createdAt ?: 0L,
        lastPostAt ?: 0L,
        entry.group.createdAt,
    )

    /** Найденные сообщения всех чатов по запросу [needle]; имена — [names] по id контакта. */
    private fun messageResultsOf(
        messages: MessagesState,
        names: Map<String, UiText>,
        needle: String,
    ): ImmutableList<MessageSearchResult> =
        if (needle.isEmpty()) {
            persistentListOf()
        } else {
            MessageSearchResult.search(messages.chats, needle, names::get).toImmutableList()
        }

    /**
     * Имя строки [title] содержит [needle] без учёта регистра. Имя по умолчанию («Контакт Inly») живёт в ресурсах,
     * а ViewModel их не видит (conventions §7), поэтому ищется только записанная метка — как у iOS.
     */
    private fun matches(title: UiText, needle: String): Boolean =
        title is UiText.Raw && title.value.contains(needle, ignoreCase = true)

    /** Значения вкладки. */
    private companion object {
        /** Сколько держать подписку после ухода с экрана. */
        const val STOP_TIMEOUT_MILLIS = 5_000L

        /** С какого числа контактов показывать поиск. */
        const val SEARCH_THRESHOLD = 5

        /** Миллисекунд в секунде. */
        const val MILLIS_PER_SECOND = 1_000L
    }

    /**
     * В списке видны только группы из каталога, даже если комната осталась в памяти после исключения.
     *
     * @property entries доступные группы и каналы.
     * @property calls активные звонки по идентификатору группы.
     */
    private data class GroupRows(val entries: List<GroupEntry>, val calls: Map<String, GroupCallInfo>)

    /**
     * Сообщение над списком, вопрос об удалении, запрос поиска и группы: вместе они — одно изменение вкладки.
     *
     * @property notice сообщение пользователю над списком; `null` — нет.
     * @property deleting чат, о котором открыт вопрос об удалении; `null` — вопроса нет.
     * @property search запрос поиска по чатам и сообщениям; пусто — поиска нет.
     * @property groups группы для списка; пусто — групп нет или сборка без них.
     * @property postTimes время последнего поста по id канала.
     */
    private data class Extras(
        val notice: UiText?,
        val deleting: ChatDeleteCandidate?,
        val search: String,
        val groups: GroupRows,
        val postTimes: Map<String, Long>,
    )
}
