/*
 * ChatViewModel.kt
 * Inly Android · Features · Общение · Чат
 *
 * Что делает: экран чата с контактом «как в WhatsApp»: шапка («печатает…», «в сети», «Говорит на …»), лента с днями и
 * «Новые сообщения», закреп, поиск, композер с ответом, изменением, голосовым и видеокружком (C-0054), вложения, меню
 * сообщения. Тем же экраном открывается чат группы (ключ `g:<id>`): шапка группы и её участники приходят из каталога
 * групп. Плашка «Запланировано» и список отложенных: «Отправить сейчас», «Изменить время», «Удалить» (C-0069).
 * Состояние собирает ChatStateBuilder из сервисов и локальных значений; действия делят контроллеры.
 * Зачем: владелец 12.10 — сначала контакт, в нём всё. Открытый чат помечает входящие прочитанными, черновик
 * переживает выход.
 * Связи: ChatDependencies, ChatEnvironment, ChatStateBuilder, контроллеры ChatComposer, ChatMessageMenu,
 * ChatMessageDialogs, ChatAttachments, ChatVoice, ChatSearch, ChatPolls, ChatStickers; читает ChatScreen; аналог на
 * iOS — ContactChatViewModel.swift; тест — ChatViewModelTest.
 */

package chat.inly.messenger.features.communication.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import chat.inly.messenger.features.communication.groups.text
import chat.inly.messenger.models.communication.AvatarPhoto
import chat.inly.messenger.models.groups.GroupChat
import chat.inly.messenger.models.messages.ChatMessage
import chat.inly.messenger.services.groupcall.GroupCallInfo
import chat.inly.messenger.services.groupcall.GroupCallState
import chat.inly.messenger.services.groups.GroupEntry
import chat.inly.messenger.services.groups.GroupResult
import chat.inly.messenger.services.maps.MapTiles
import chat.inly.messenger.services.messages.videonote.VideoNoteRecordingState
import chat.inly.messenger.services.messages.voice.VoicePlayback
import chat.inly.messenger.services.messages.voice.VoiceRecordingState
import chat.inly.messenger.services.stickers.StickerStore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

/**
 * ViewModel чата с контактом.
 *
 * @property contactId контакт чата.
 * @property deps сервисы.
 * @property env окружение: часы, язык, пределы.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Suppress("TooManyFunctions") // по функции на намерение экрана, как у ChatAttachments
public class ChatViewModel(
    public val contactId: String,
    private val deps: ChatDependencies,
    private val env: ChatEnvironment = ChatEnvironment(),
) : ViewModel() {
    /** Локальное состояние экрана. */
    private val local = MutableStateFlow(ChatLocal())

    /** Основа контроллеров. */
    private val ctx = ChatContext(contactId, deps, env, viewModelScope, local)

    /** id группы по ключу чата `g:<id>`; `null` — личный чат. */
    private val groupId: String? = GroupChat.groupId(contactId)

    /** Сверка звонка нужна только видимому чату, включая восстановление доступа по заявке. */
    private var groupObservation: Job? = null

    /** Поле ввода, ответ и изменение. */
    public val composer: ChatComposer = ChatComposer(ctx)

    /** Действия меню сообщения. */
    public val menu: ChatMessageMenu = ChatMessageMenu(ctx)

    /** Окна сообщения: удалить, переслать. */
    public val dialogs: ChatMessageDialogs = ChatMessageDialogs(ctx)

    /** Запись и проигрывание голосовых. */
    public val voice: ChatVoice = ChatVoice(ctx)

    /** Запись видеокружков (C-0054): круг предпросмотра и отправка. */
    public val videoNote: ChatVideoNote = ChatVideoNote(ctx)

    /** Вложения. */
    public val attachments: ChatAttachments = ChatAttachments(ctx, voice)

    /** Поиск, переходы и закрытие уведомлений. */
    public val search: ChatSearch = ChatSearch(ctx)

    /** Листы опросов (C-0070): создание, список проголосовавших, подтверждение закрытия. */
    private val pollState = MutableStateFlow(ChatUiState.Polls())

    /** Опросы групп (C-0070): создать, проголосовать, отозвать голос, закрыть, список проголосовавших. */
    public val polls: ChatPolls = ChatPolls(ctx, pollState)

    /** Быстрые сообщения текущего чата. */
    internal val arrival = ChatArrival(ctx)

    /** Геопозиция: отправка, трансляция и карта (C-0118). */
    internal val geo = ChatGeo(ctx)

    /** Плитки карты; `null` — сборка без карты. */
    internal val mapTiles: MapTiles? get() = deps.mapTiles

    /** Покупки этой группы. */
    internal val shopping = ChatShopping(ctx)

    /** Календарь этой группы. */
    internal val calendar = ChatCalendar(ctx)

    /** Альбомы этой группы. */
    internal val albums = ChatAlbums(ctx)

    /** Лист стикеров открыт (C-0072). */
    private val stickerSheet = MutableStateFlow(false)

    /** Стикеры (C-0072): лист выбора и отправка стикера. */
    public val stickers: ChatStickers = ChatStickers(ctx, stickerSheet)

    /** Хранилище стикеров: картинки ленты и листа; `null` — сборка без стикеров (C-0072). */
    public val stickerStore: StickerStore? get() = deps.stickers

    /** Наборы, недавние и открытый лист стикеров: без хранилища — пусто (C-0072). */
    private val stickersUi: Flow<ChatUiState.Stickers> = deps.stickers?.let { store ->
        combine(stickerSheet, store.packs, store.recent, store.own) { open, packs, recent, own ->
            ChatUiState.Stickers(sheet = open, packs = packs, recent = recent, own = own)
        }
    } ?: flowOf(ChatUiState.Stickers())

    /** Построитель состояния. */
    private val builder = ChatStateBuilder(contactId, env)

    /** Фото собеседника: загружается по версии, не блокируя ленту. */
    private val photo: Flow<AvatarPhoto?> = deps.communication.state
        .map { state -> state.contacts.firstOrNull { it.id == contactId } }
        .distinctUntilChanged()
        .mapLatest { contact -> contact?.let { deps.avatars.contactPhoto(it) } }
        .onStart { emit(null) }

    /** Группа чата: меня в ней больше нет — `null` (каталог убрал её после `group_changed`). */
    private val group: Flow<GroupEntry?> = deps.groups?.let { groups ->
        groups.groups.map { entries -> entries.firstOrNull { it.group.id == groupId } }
    } ?: flowOf(null)

    /** Последнее известное название группы: каталог убрал группу — шапка не становится «Контакт Inly» (C-0066). */
    private var groupTitle: String? = null

    /** Запись кружка: записи нет в этой сборке — пустое состояние. */
    private val videoNoteState: Flow<VideoNoteRecordingState> =
        deps.videoNotes?.state ?: flowOf(VideoNoteRecordingState())

    /** Лист выбора срока исчезающих сообщений открыт (C-0068). */
    private val disappearSheet = MutableStateFlow(false)

    /** Таймер исчезающих личного чата: пересчитывается при каждом обновлении истории (C-0068). */
    private val disappearSeconds: Flow<Int> = deps.messages.state
        .map { deps.messages.disappearTimer(contactId) }
        .distinctUntilChanged()

    /** Один снимок комнаты для плашки и журнала: после 45 с и при позднем входе id остаётся активным. */
    private val groupCall: Flow<Pair<String?, ChatUiState.GroupCallBanner?>> = deps.groupCalls?.let { calls ->
        combine(calls.state, calls.active) { mine, active ->
            groupId?.let { active[it]?.id } to bannerOf(mine, active)
        }.distinctUntilChanged()
    } ?: flowOf(null to null)

    /** Всё, из чего строится состояние, кроме записи, проигрывания и фото. */
    private val sources: Flow<ChatInputs> = combine(
        deps.communication.state,
        deps.preferences.prefs,
        deps.messages.state,
        deps.chatPrefs.prefs,
        local,
    ) { contacts, labels, messages, prefs, state ->
        ChatInputs(contacts, labels, messages, prefs, state, VoiceRecordingState(), VoicePlayback())
    }.combine(group) { inputs, entry ->
        if (entry != null) groupTitle = entry.group.title
        inputs.copy(group = entry, groupTitle = groupTitle)
    }
        .combine(videoNoteState) { inputs, note ->
            inputs.copy(videoNoteRecording = note, videoNotesAvailable = deps.videoNotes != null)
        }

    /** Входы состояния и таймер личного чата: его пересчитывает история. */
    private val inputsWithTimer: Flow<Pair<ChatInputs, Int>> = combine(
        sources,
        deps.recorder.state,
        deps.player.state,
        photo,
        deps.chat.calls.entries,
    ) { inputs, recording, playback, picture, calls ->
        inputs.copy(
            recording = recording,
            playback = playback,
            photo = picture,
            calls = calls.filter { it.contactId == contactId },
        )
    }.combine(disappearSeconds) { inputs, timer -> inputs to timer }

    /** Состояние чата. */
    public val uiState: StateFlow<ChatUiState> = combine(
        inputsWithTimer,
        disappearSheet,
        groupCall,
    ) { (inputs, timer), open, (activeId, banner) ->
        // После исключения или удаления группы кадр конца комнаты может уже не прийти (ERR-0160).
        val canGroupCall = inputs.group?.group?.isChannel == false && deps.groupCalls != null
        // До конца доступной комнаты не показываем промежуточный пропуск от тайм-аута ОС.
        val visible = if (!canGroupCall || activeId == null) {
            inputs
        } else {
            inputs.copy(calls = inputs.calls.filterNot { it.id == activeId })
        }
        builder.build(visible, timer, open).copy(
            canGroupCall = canGroupCall,
            groupCallBanner = banner.takeIf { canGroupCall },
        )
    }
        // Листы опросов и «в группе опрос можно создать» — поверх состояния (C-0070).
        .combine(pollState) { state, pollSheets ->
            state.copy(
                pollSheet = pollSheets.sheet,
                pollVoters = pollSheets.voters,
                pollCloseConfirm = pollSheets.closeConfirm,
                pollAvailable = groupId != null,
            )
        }
        // Стикеры: лист выбора, наборы и недавние — поверх состояния (C-0072).
        .combine(stickersUi) { state, stickers -> state.copy(stickers = stickers) }
        .combine(geo.state) { state, geo -> state.copy(geo = geo) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), ChatUiState())

    // Запись кружка дошла до предела записи: она уходит сама, один раз — дальше ChatVideoNote.onFinish держит
    // повторный вызов при себе (C-0054).
    init {
        viewModelScope.launch {
            videoNoteState.collect { note ->
                if (note.limitReached && local.value.videoNoteActive) videoNote.onFinish()
            }
        }
    }

    /** Кнопка записи пишет кружок, а не голосовое: так запомнил человек (C-0054). */
    public fun isVideoNoteMode(): Boolean = deps.videoNotes != null && deps.chatPrefs.prefs.value.videoNoteMode

    /**
     * Плашка звонка группы (C-0071): идущий звонок этой группы и я не в нём. В личном чате плашки нет; я в этом
     * звонке — вход не нужен.
     */
    private fun bannerOf(mine: GroupCallState, active: Map<String, GroupCallInfo>): ChatUiState.GroupCallBanner? {
        // Группа чата: только у неё бывает плашка.
        val id = groupId ?: return null
        // Идущий звонок группы.
        val call = active[id] ?: return null
        if (mine.busy && mine.call?.id == call.id) return null
        return ChatUiState.GroupCallBanner(call.id, call.participants.size, call.video)
    }

    /** Экран появился: «Новые сообщения», черновик, чат открыт (входящие прочитаны), свежие контакты и лента. */
    public fun onAppear() {
        arrival.visible = true
        geo.refresh()
        // Сообщения чата на момент открытия.
        val messages = deps.messages.state.value.messages(contactId)
        local.value = local.value.copy(
            firstUnreadId = messages.firstOrNull(ChatMessage::isUnread)?.id,
            composerText = local.value.composerText.ifEmpty { deps.chatPrefs.prefs.value.drafts[contactId].orEmpty() },
        )
        deps.messages.openChat(contactId)
        groupObservation?.cancel()
        groupObservation = groupId?.let { id ->
            viewModelScope.launch {
                deps.groups?.refresh(id)
                // Одобрение меняет членство, но не состав комнаты. Кадр group_call может не прийти.
                group.map { entry -> entry?.group?.takeUnless { it.isChannel }?.myMemberId }
                    .distinctUntilChanged()
                    .collectLatest { member -> if (member != null) deps.groupCalls?.refreshActive(id) }
            }
        }
        viewModelScope.launch {
            deps.communication.refresh()
            deps.messages.sync()
        }
    }

    /** Экран ушёл: запись отменена, проигрывание остановлено, чат закрыт, черновик сохранён. */
    public fun onDisappear() {
        arrival.visible = false
        geo.pause()
        groupObservation?.cancel()
        groupObservation = null
        if (deps.recorder.state.value.isRecording) voice.onCancel()
        if (local.value.videoNoteActive) videoNote.onCancel()
        deps.player.stop()
        deps.messages.openChat(null)
        if (local.value.editingId == null) deps.chatPrefs.setDraft(contactId, local.value.composerText)
        composer.onLeave()
    }

    /**
     * Подставляет присланное другим приложением: текст — в поле ввода, первый файл — в лист «Отправить» (остальные не
     * берутся: лист готовит один файл за раз).
     */
    public fun onShared(share: ChatShare) {
        share.text?.takeIf(String::isNotBlank)?.let(composer::onTextChange)
        // Первый файл и его тип.
        val uri = share.uris.firstOrNull() ?: return
        val mime = share.mimes.firstOrNull().orEmpty()
        when {
            mime.startsWith("image/") -> attachments.onMediaPicked(uri, isVideo = false)
            mime.startsWith("video/") -> attachments.onMediaPicked(uri, isVideo = true)
            else -> attachments.onDocumentPicked(uri)
        }
    }

    /** Файл вложения по имени в папке вложений: для картинки в ленте, просмотра и «Открыть». */
    public fun fileOf(name: String): File = deps.messages.files.file(name)

    /** «Исчезающие сообщения»: открывается лист выбора срока, если таймер мне доступен (C-0068). */
    public fun onDisappearOpen() {
        if (!uiState.value.canChangeTimer) return
        disappearSheet.value = true
    }

    /** Лист выбора срока закрыт без изменений. */
    public fun onDisappearDismiss() {
        disappearSheet.value = false
    }

    /** Срок [seconds] выбран: лист закрыт; тот же срок ничего не меняет (C-0068). */
    public fun onDisappearPick(seconds: Int) {
        // Таймер и права на момент выбора.
        val state = uiState.value
        disappearSheet.value = false
        if (!state.canChangeTimer || seconds == state.disappearTimer) return
        viewModelScope.launch {
            if (groupId == null) {
                // Личный чат: сервисная строка `svc: "dt"` уходит собеседнику, отказ — уведомлением экрана.
                deps.messages.setDisappearTimer(contactId, seconds)?.let(ctx::failed)
            } else {
                // Группа: открытое поле `disappear_s` меняют владелец и админ.
                val result = deps.groups?.setDisappear(groupId, seconds)
                if (result is GroupResult.Failed) ctx.notice(result.failure.text())
            }
        }
    }

    /** Плашка «Запланировано»: лист со списком отложенных; отложенных нет — листа нет (C-0069). */
    public fun onScheduledOpen() {
        if (uiState.value.scheduled.isEmpty()) return
        ctx.update { it.copy(schedule = ChatUiState.Schedule(list = true)) }
    }

    /** Лист списка отложенных закрыт. */
    public fun onScheduledDismiss() {
        ctx.update { it.copy(schedule = it.schedule.copy(list = false)) }
    }

    /** Лист выбора времени закрыт без изменений (C-0069). */
    public fun onScheduleDismiss() {
        ctx.update { it.copy(schedule = ChatUiState.Schedule()) }
    }

    /** «Отправить сейчас»: перенос на `null` — сервер доставляет сообщение сразу (ADR-076 п.5). */
    public fun onScheduledSendNow(messageId: String) {
        viewModelScope.launch { deps.messages.reschedule(messageId, contactId, null)?.let(ctx::failed) }
    }

    /** «Изменить время»: тот же лист выбора времени, но для своего отложенного (C-0069). */
    public fun onScheduledChangeTime(messageId: String) {
        ctx.update { it.copy(schedule = ChatUiState.Schedule(sheet = true, rescheduleId = messageId)) }
    }

    /** «Удалить» до отправки: прежнее «удалить у всех» — собеседник ничего не узнает (ADR-076 п.5). */
    public fun onScheduledDelete(messageId: String) {
        viewModelScope.launch { deps.messages.deleteForEveryone(messageId, contactId)?.let(ctx::failed) }
    }

    /** Значения ViewModel. */
    private companion object {
        /** Сколько держать подписку после ухода с экрана. */
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
