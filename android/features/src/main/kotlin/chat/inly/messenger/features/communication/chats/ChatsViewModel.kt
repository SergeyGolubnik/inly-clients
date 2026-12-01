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
import chat.inly.messenger.features.communication.model.ChatRow
import chat.inly.messenger.features.communication.presentation.generalText
import chat.inly.messenger.features.communication.presentation.initialsOf
import chat.inly.messenger.features.communication.presentation.nameOf
import chat.inly.messenger.features.communication.presentation.subtitle
import chat.inly.messenger.models.communication.AvatarPhoto
import chat.inly.messenger.models.communication.Contact
import chat.inly.messenger.services.communication.AvatarService
import chat.inly.messenger.services.communication.CommunicationPreferences
import chat.inly.messenger.services.communication.CommunicationResult
import chat.inly.messenger.services.communication.CommunicationService
import chat.inly.messenger.services.communication.CommunicationState
import chat.inly.messenger.services.messages.ChatPreferences
import chat.inly.messenger.services.messages.ChatPrefs
import chat.inly.messenger.services.messages.ChatServices
import chat.inly.messenger.services.messages.MessagesState
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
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
 * @property wallClock часы телефона: «был в сети» считается от них.
 * @property locale язык интерфейса: названия языков.
 * @property zone часовой пояс: время последнего сообщения.
 */
@OptIn(ExperimentalCoroutinesApi::class)
public class ChatsViewModel(
    private val communication: CommunicationService,
    private val preferences: CommunicationPreferences,
    private val avatars: AvatarService,
    private val chat: ChatServices,
    private val wallClock: WallClock = WallClock { System.currentTimeMillis() / MILLIS_PER_SECOND },
    private val locale: () -> Locale = Locale::getDefault,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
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

    /** Сообщение над списком, вопрос об удалении и запрос поиска вместе: так число потоков в `combine` не растёт. */
    private val extras: Flow<Extras> = combine(notice, deleting, query, ::Extras)

    /** Состояние вкладки. */
    public val uiState: StateFlow<ChatsUiState> =
        combine(communication.state, preferences.prefs, photos, messageSource, extras) {
                state, prefs, photoMap, (messages, chatPrefs), (message, candidate, search) ->
            // Состояние вкладки; сообщение о закрепе важнее ошибки загрузки.
            val base = stateOf(state, prefs.names, photoMap, messages, chatPrefs, search)
            base.copy(
                failure = message ?: state.failure?.generalText(),
                deleteCandidate = candidate,
            )
        }.stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            ChatsUiState(),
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

    /** «Без звука» / «Со звуком» у чата [id]: сервер перестаёт слать пуш; отказ — сообщение над списком. */
    public fun onToggleMute(id: String) {
        // Сейчас ли чат без звука; нет контакта — менять нечего.
        val muted = communication.state.value.contacts.firstOrNull { it.id == id }?.muted ?: return
        viewModelScope.launch {
            if (communication.updateContact(id, muted = !muted) is CommunicationResult.Failed) {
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

    /** Вкладка появилась на экране: список обновляется с сервера (новый контакт, смена фото собеседника). */
    public fun onAppear() {
        notice.value = null
        viewModelScope.launch { communication.refresh() }
    }

    /** Повторить загрузку списка после отказа. */
    public fun onRetry() {
        onAppear()
    }

    /** Состояние вкладки по контактам [state], меткам [labels], фото [photoMap] и запросу поиска [query]. */
    private fun stateOf(
        state: CommunicationState,
        labels: Map<String, String>,
        photoMap: Map<String, AvatarPhoto>,
        messages: MessagesState,
        chatPrefs: ChatPrefs,
        query: String,
    ): ChatsUiState {
        // Часы и язык на момент сборки состояния.
        val now = wallClock.nowEpochSeconds()
        val language = locale()
        // Закрепы по порядку и последняя активность чата: сообщение, звонок или создание контакта.
        val pins = chatPrefs.pinnedChats
        val activity = { contact: Contact ->
            maxOf(
                messages.messages(contact.id).lastOrNull()?.createdAt ?: 0L,
                contact.lastCallAt ?: contact.createdAt ?: 0L,
            )
        }
        val archivedIds = chatPrefs.archivedChats
        val all = state.contacts
            .filterNot { it.blocked }
            .sortedWith(
                compareBy<Contact> { contact -> pins.indexOf(contact.id).let { if (it < 0) Int.MAX_VALUE else it } }
                    .thenByDescending(activity),
            )
            .map { contact ->
                // Метка пользователя, если он записал контакт, и последнее сообщение чата.
                val label = labels[contact.id]
                val last = messages.messages(contact.id).lastOrNull()
                ChatRow(
                    id = contact.id,
                    title = nameOf(label),
                    // Неотправленный текст важнее последнего сообщения (C-0046).
                    subtitle = draftPreview(chatPrefs.drafts[contact.id])
                        ?: last?.previewText()
                        ?: contact.subtitle(now),
                    initials = initialsOf(label),
                    photo = photoMap[contact.id],
                    time = last?.previewTime(now, language, zone()),
                    unread = messages.unread(contact.id),
                    isPinned = contact.id in pins,
                    isMuted = contact.muted,
                    isArchived = contact.id in archivedIds,
                )
            }
        // Имена чатов по id: фильтр списка и блок «Сообщения» (включая архив и удалённые контакты).
        val names = state.contacts.associate { contact -> contact.id to nameOf(labels[contact.id]) }
        // Запрос поиска без пробелов по краям.
        val needle = query.trim()
        // Строки: при поиске — только совпадения по имени (архивные вместе с остальными), иначе без архива.
        val rows = if (needle.isEmpty()) all.filterNot { it.isArchived } else all.filter { matches(it.title, needle) }
        // Архив при поиске не показывается: найденные чаты уже в общем списке.
        val archived = if (needle.isEmpty()) all.filter { it.isArchived } else emptyList()
        return ChatsUiState(
            rows = rows.toImmutableList(),
            archived = archived.toImmutableList(),
            isLoaded = state.isLoaded,
            searchText = query,
            messageResults = messageResultsOf(messages, names, needle),
            showsSearch = state.contacts.size > SEARCH_THRESHOLD || messages.chats.isNotEmpty(),
        )
    }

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
     * Сообщение над списком, вопрос об удалении и запрос поиска: вместе они — одно изменение вкладки.
     *
     * @property notice сообщение пользователю над списком; `null` — нет.
     * @property deleting чат, о котором открыт вопрос об удалении; `null` — вопроса нет.
     * @property search запрос поиска по чатам и сообщениям; пусто — поиска нет.
     */
    private data class Extras(
        val notice: UiText?,
        val deleting: ChatDeleteCandidate?,
        val search: String,
    )
}
