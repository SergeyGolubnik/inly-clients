/*
 * AppState.kt
 * Inly · Десктоп · Состояние окна
 *
 * Что делает: держит состояние окна десктопа поверх сервисов DesktopGraph: контакты и группы, сообщения, выбранный
 * чат, ссылку приглашения, отказ кода, «Нет сети» и сообщение об ошибке; отправляет текст и файлы, скачивает и открывает
 * вложения, хранит настройки (имя, фото, тема, адрес сервера) и стирает данные; звонит выбранному контакту, отвечает
 * на входящий, управляет звонком (микрофон, камера) и закрывает экран конца (C-0027 Ф4); группы (C-0051) — строки
 * списка, имя отправителя и выход из группы.
 * Зачем: панели и содержимое настроек остаются без состояния (их рисует и тест кадров), а сеть и корутины живут
 * в одном месте — как ViewModel на Android, но без Android API.
 * Связи: создаёт Main; читают DesktopApp и SettingsDialog; сервисы — DesktopGraph (communication, chat.messages,
 * chat.preparer, avatars, appearance, communicationPrefs, dataEraser, settings, calls, callLauncher).
 */
package chat.inly.desktop.ui

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import chat.inly.messenger.models.call.CallTarget
import chat.inly.messenger.models.communication.AvatarPhoto
import chat.inly.messenger.models.communication.Contact
import chat.inly.messenger.models.groups.GroupChat
import chat.inly.messenger.models.messages.ArrivalKind
import chat.inly.messenger.models.messages.ChatMention
import chat.inly.messenger.models.messages.ChatMessage
import chat.inly.messenger.models.messages.ChatSticker
import chat.inly.messenger.models.messages.LinkPreview
import chat.inly.messenger.models.messages.SosKind
import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.call.CallControl
import chat.inly.messenger.services.call.CallPlacement
import chat.inly.messenger.services.call.CallState
import chat.inly.messenger.services.call.video.CallVideoSurfaces
import chat.inly.messenger.services.channels.ChannelPost
import chat.inly.messenger.services.communication.CommunicationFailure
import chat.inly.messenger.services.communication.CommunicationResult
import chat.inly.messenger.services.desktop.DesktopGraph
import chat.inly.messenger.services.desktop.DesktopInstall
import chat.inly.messenger.services.desktop.DesktopLink
import chat.inly.messenger.services.desktop.DesktopPaths
import chat.inly.messenger.services.desktop.DesktopUpdate
import chat.inly.messenger.services.desktop.DesktopVersion
import chat.inly.messenger.services.devices.HistoryTransferState
import chat.inly.messenger.services.groupcall.GroupCallInfo
import chat.inly.messenger.services.groups.GroupEntry
import chat.inly.messenger.services.groups.GroupFailure
import chat.inly.messenger.services.groups.GroupResult
import chat.inly.messenger.services.linkpreview.LinkPreviewDraft
import chat.inly.messenger.services.maps.MapTiles
import chat.inly.messenger.services.messages.MessageFailure
import chat.inly.messenger.services.messages.MessagesState
import chat.inly.messenger.services.messages.PrepareFailure
import chat.inly.messenger.services.messages.PrepareOutcome
import chat.inly.messenger.services.settings.AppAppearance
import chat.inly.messenger.services.settings.ReadingSettings
import chat.inly.messenger.services.stickers.StickerStore
import chat.inly.messenger.services.stickers.ownAttachment
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.Desktop
import java.io.File
import java.io.IOException
import java.util.Locale
import org.jetbrains.skia.Image as SkiaImage

/** Размер файла, после которого он показывается в мегабайтах. */
private const val BYTES_IN_KILO = 1024L

/** Мегабайт в байтах: предел показа размера. */
private const val BYTES_IN_MEGA = BYTES_IN_KILO * BYTES_IN_KILO

/** Сколько миллисекунд висит полоса с ошибкой над чатом. */
private const val NOTICE_MILLIS = 6_000L

/** Как часто обновляется код QR привязки, мс (код живёт 120 с). */
private const val LINK_CODE_REFRESH_MILLIS = 100_000L

/** Как часто десктоп на QR спрашивает, привязали ли его, мс. */
private const val LINK_POLL_MILLIS = 3_000L

/** Наносекунд в миллисекунде: `System.nanoTime` → мс для таймера звонка. */
private const val NANOS_IN_MILLI = 1_000_000L

/** Расширения, которые уходят фотообработчиком: остальное — как есть, документом. */
private val PHOTO_EXTENSIONS = setOf("jpg", "jpeg", "png", "heic", "webp")

/** Расширения видео: сервер ждёт MP4, десктоп копирует файл как есть. */
private val VIDEO_EXTENSIONS = setOf("mp4", "mov")

/**
 * Состояние окна десктопа.
 *
 * @property contacts контакты с сервера (в том числе заблокированные и удалившие данные).
 * @property messages сообщения: история по контактам, кто печатает, идёт ли синхронизация.
 * @property selected выбранный контакт; `null` — чат не выбран.
 * @property rows строки левой панели: имя из метки, последнее сообщение, непрочитанные.
 * @property invite ссылка приглашения, созданного в диалоге «Пригласить»; `null` — ещё нет.
 * @property codeRejected введённый код не подошёл.
 * @property offline нет связи с сервером: последняя загрузка контактов или отправка не прошли.
 * @property notice ошибка поверх чата (файл не прочитался, не отправился); `null` — ошибки нет.
 * @property displayName имя в профиле: показывается собеседнику по ссылке.
 * @property myPhoto своё фото профиля; `null` — его нет.
 * @property appearance выбранная тема оформления.
 * @property serverUrl адрес сервера; в окне только показывается, меняется в client-config.
 * @property callState звонок: фаза, собеседник, звук и видео; `phase = Idle` — звонка нет.
 * @property videoSurfaces экраны видео текущего звонка; `null` — видео нет или оно ещё не началось.
 * @property callPeerName имя собеседника звонка для экрана звонка и уведомления в трее.
 */
class DesktopAppState(private val graph: DesktopGraph, private val scope: CoroutineScope) {
    /** Контакты: то же, что `graph.communication.state`, без загрузки и отказа. */
    val contacts: StateFlow<List<Contact>> = graph.communication.state
        .map { state -> state.contacts }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    /** Сообщения: лента и «печатает…» из сервиса сообщений. */
    val messages: StateFlow<MessagesState> = graph.chat.messages.state

    /** Группы этой учётной записи (C-0051): поток ядра; в сборке без групп — пустой список. */
    val groups: StateFlow<List<GroupEntry>> = graph.chat.groups?.groups ?: MutableStateFlow(emptyList<GroupEntry>())

    /** Имена контактов на этом устройстве: метки и имена из телефонной книги (ADR-043). */
    private val names: StateFlow<Map<String, String>> = graph.communicationPrefs.prefs
        .map { prefs -> prefs.names }
        .stateIn(scope, SharingStarted.Eagerly, emptyMap())

    /** Выбранный контакт. */
    val selected = MutableStateFlow<String?>(null)

    /** Группа выбранного чата (C-0051); `null` — личный чат, чат не выбран или меня в группе больше нет. */
    val selectedGroup: StateFlow<GroupEntry?> = combine(selected, groups) { id, entries ->
        // id группы по ключу чата: у личного чата его нет.
        val groupId = GroupChat.groupId(id)
        groupId?.let { wanted -> entries.firstOrNull { entry -> entry.group.id.equals(wanted, ignoreCase = true) } }
    }.stateIn(scope, SharingStarted.Eagerly, null)

    /** Канал выбранного чата (C-0073 Ф7); `null` — личный чат, обычная группа или чат не выбран. */
    val selectedChannel: StateFlow<GroupEntry?> = combine(selected, groups) { id, entries ->
        val groupId = GroupChat.groupId(id)
        groupId?.let { wanted ->
            entries.firstOrNull { entry -> entry.group.id.equals(wanted, ignoreCase = true) && entry.group.isChannel }
        }
    }.stateIn(scope, SharingStarted.Eagerly, null)

    /** Данные выбранного канала с его id (посты по `num`, ожидание ключа); смена канала сбрасывает чужие данные. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val channelData: StateFlow<ChannelData?> = selectedChannel
        .map { entry -> entry?.group?.id }
        .distinctUntilChanged()
        .flatMapLatest { groupId ->
            val channels = graph.chat.channels
            if (groupId == null || channels == null) {
                flowOf(null)
            } else {
                combine(channels.posts(groupId), channels.waitingKey(groupId)) { posts, waiting ->
                    ChannelData(groupId, channelRootPosts(posts), waiting)
                }.onStart { emit(ChannelData(groupId)) }
            }
        }
        .stateIn(scope, SharingStarted.Eagerly, null)

    /** Короткий отказ последнего действия канала с его id (C-0073 Ф7); `null` — ошибки нет. */
    private val channelError = MutableStateFlow<ChannelNotice?>(null)

    /** Состояние экрана выбранного канала: шапка и данные/ошибка только этого канала (C-0073 Ф7). */
    val channelView: StateFlow<ChannelView> = combine(selectedChannel, channelData, channelError) { channel, data, notice ->
        channelViewOf(channel, data, notice)
    }.stateIn(scope, SharingStarted.Eagerly, ChannelView())

    /** После исключения ключ открытого чата остаётся, но группа больше недоступна для звонков (ERR-0160). */
    private val callGroupId = selectedGroup
        .map { entry -> entry?.group?.takeUnless { it.isChannel }?.id?.lowercase() }
        .distinctUntilChanged()

    /** Показываем плашку и запрашиваем состояние только для доступной группы. */
    val selectedGroupCall: StateFlow<GroupCallInfo?> = combine(callGroupId, graph.groupCallWatch.active) { id, active ->
        id?.let(active::get)
    }.stateIn(scope, SharingStarted.Eagerly, null)

    /** Ссылка приглашения для диалога «Пригласить». */
    val invite = MutableStateFlow<String?>(null)

    /** Введённый код не подошёл: диалог показывает ошибку. */
    val codeRejected = MutableStateFlow(false)

    /** Отправка не прошла из-за сети: поверх отказа загрузки контактов. */
    private val sendOffline = MutableStateFlow(false)

    /** Нет связи с сервером: полоса «Нет сети» над панелями. */
    val offline: StateFlow<Boolean> = combine(
        graph.communication.state.map { state -> state.failure == CommunicationFailure.NETWORK },
        sendOffline,
    ) { loadOffline, sendFailed -> loadOffline || sendFailed }
        .stateIn(scope, SharingStarted.Eagerly, false)

    /** Ошибка поверх чата: файл не прочитался или не отправился; сама гаснет через несколько секунд. */
    val notice = MutableStateFlow<String?>(null)

    /** Имя в профиле: в одну строку, не длиннее `CommunicationPreferences.MAX_NAME_LENGTH`. */
    val displayName: StateFlow<String> = graph.communicationPrefs.prefs
        .map { prefs -> prefs.displayName }
        .stateIn(scope, SharingStarted.Eagerly, "")

    /** Фото контактов по id: своё фото собеседника в Inly; нет фото — нет ключа (в окне — буквы). Перечитываются при
     *  каждом изменении списка контактов (новая версия фото приходит кадром `profile` → список заново) и снимка фото книги. */
    val photos = MutableStateFlow<Map<String, AvatarPhoto>>(emptyMap())

    init {
        // Сверять плашку при открытии чата и после восстановления связи, без запросов для каналов.
        scope.launch {
            graph.groupCallWatch.watchSelection(callGroupId)
        }
        // Выбран канал (C-0073 Ф7): сбросить ошибку, догнать ленту и отметить прочитанным до последнего поста.
        scope.launch {
            selectedChannel.map { entry -> entry?.group?.id }.distinctUntilChanged().collectLatest { groupId ->
                channelError.value = null
                if (groupId == null) return@collectLatest
                val channels = graph.chat.channels ?: return@collectLatest
                when (val result = channels.refresh(groupId)) {
                    is GroupResult.Done -> {
                        val last = channels.posts(groupId).first()
                            .mapNotNull { post -> post.takeIf { it.parentId == null }?.num }
                            .maxOrNull() ?: 0L
                        channelReadTarget(activeChannelId(), groupId, last)?.let { num ->
                            channels.markRead(groupId, num)
                        }
                    }
                    is GroupResult.Failed -> reportChannelError(groupId, result.failure)
                }
            }
        }
        scope.launch {
            // Фото из книги телефона (C-0043) пришли новым снимком — тоже пересчитать.
            combine(contacts, graph.avatars.phoneBookPhotos) { list, _ -> list }.collect { list ->
                photos.value = list.mapNotNull { contact -> graph.avatars.contactPhoto(contact)?.let { contact.id to it } }.toMap()
            }
        }
    }

    /** Своё фото профиля: `null` — его нет, кнопка «Убрать» погашена. */
    val myPhoto: StateFlow<AvatarPhoto?> = graph.avatars.myPhoto

    /** Тема оформления: выбор в настройках перекрашивает окно сразу. */
    val appearance: StateFlow<AppAppearance> = graph.appearance.appearance

    /** Своя версия десктопа. */
    val appVersion: String get() = DesktopVersion.current

    /** Новая версия из client-config или null (C-0027 Ф6). */
    fun desktopUpdate(): DesktopUpdate? = graph.desktopUpdate()

    /** Открыть ссылку в браузере системы. */
    fun openInBrowser(url: String) {
        runCatching { java.awt.Desktop.getDesktop().browse(java.net.URI(url)) }
    }

    /** Адрес сервера: из client-config, только для показа в настройках. */
    val serverUrl: StateFlow<String> = graph.settings.backendUrl
        .stateIn(scope, SharingStarted.Eagerly, "")

    /** Простой режим и выбор чатов локальны для этой установки. */
    internal val chatPreferences get() = graph.chat.preferences.prefs

    /** Переключатель в настройках сохраняет выбор карточек. */
    internal fun setSimpleMode(enabled: Boolean) = graph.chat.preferences.setSimpleMode(enabled)

    /** Сохраняем ключ строки, чтобы переименование не меняло выбор. */
    internal fun setFavorite(id: String, favorite: Boolean) = graph.chat.preferences.setFavorite(id, favorite)

    /** Черновики по чатам (C-0046): id контакта → текст; хранятся в настройках чата, переживают перезапуск. */
    val drafts: StateFlow<Map<String, String>> = graph.chat.preferences.prefs
        .map { prefs -> prefs.drafts }
        .stateIn(scope, SharingStarted.Eagerly, emptyMap())

    /** Сохранить черновик [text] чата [contactId]; пустой удаляет. */
    fun setDraft(contactId: String, text: String) = graph.chat.preferences.setDraft(contactId, text)

    /** Строки контактов: без заблокированных; пара «строка — свежесть» нужна общей сортировке с группами. */
    private val contactRows: Flow<List<Pair<ChatListRow, Long>>> =
        combine(contacts, names, messages, photos, drafts) { list, labels, state, pictures, texts ->
            list.filterNot { contact -> contact.blocked }.map { contact ->
                // Свежесть чата: последнее сообщение, звонок или появление контакта (как на Android).
                val activity = activityOf(contact, state)
                // Последнее сообщение ленты: превью и время строки.
                val last = state.messages(contact.id).lastOrNull { !it.isUnsent }
                ChatListRow(
                    id = contact.id,
                    title = labels[contact.id] ?: DesktopStrings.unnamedContact,
                    preview = chatPreview(last),
                    unread = state.unread(contact.id),
                    photo = pictures[contact.id],
                    draft = texts[contact.id].orEmpty(),
                    time = last?.let { message -> TimeLabels.short(message.createdAt) }.orEmpty(),
                ) to activity
            }
        }

    /** Строки групп: название, превью, непрочитанные и черновик по ключу чата `g:<id>` (C-0051). */
    private val groupRows: Flow<List<Pair<ChatListRow, Long>>> =
        combine(groups, messages, drafts) { entries, state, texts ->
            entries.map { entry ->
                // Ключ чата группы: по нему берутся черновик и свежесть строки.
                val key = GroupChat.key(entry.group.id)
                val row = groupRow(entry, state, texts[key].orEmpty())
                // Канал без последнего сообщения (C-0073 Ф7): вторая строка — «Канал · N подписчиков».
                val empty = state.messages(key).none { message -> !message.isUnsent }
                val preview = if (entry.group.isChannel && empty) {
                    DesktopStrings.channelSubtitle(entry.group.subscriberCount)
                } else {
                    row.preview
                }
                row.copy(preview = preview) to groupActivity(entry, state)
            }
        }

    /** Строки левой панели: контакты и группы вместе, свежие переписки сверху; фото — из [photos] (C-0042). */
    val rows: StateFlow<List<ChatListRow>> = combine(contactRows, groupRows) { people, chats ->
        (people + chats).sortedByDescending { row -> row.second }.map { row -> row.first }
    }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    /** Звонок: фаза, собеседник, звук и видео; экран звонка рисуется по этой фазе. */
    val callState: StateFlow<CallState> = graph.calls.state

    /**
     * Экраны видео текущего звонка; `null` — видео в звонке нет. Движок создаёт их на звонке, поэтому читается
     * свойством, а не запоминается: перерисовку даёт [callState].
     */
    val videoSurfaces: CallVideoSurfaces? get() = graph.calls.videoSurfaces

    /** Имя собеседника звонка: метка контакта, имя из ссылки, иначе «Контакт Inly» (ADR-043). */
    val callPeerName: StateFlow<String> = combine(callState, rows) { call, list ->
        list.firstOrNull { row -> row.id == call.peerContactId }?.title
            ?: call.linkCallerName
            ?: DesktopStrings.unnamedContact
    }.stateIn(scope, SharingStarted.Eagerly, DesktopStrings.unnamedContact)

    /** Перенос истории с телефона (C-0042): идёт, готово, не удалось — полоса в списке чатов. */
    val historyTransfer: StateFlow<HistoryTransferState> = graph.historyTransfer.state

    /** Метка контакта [contactId] на этом компьютере и на телефоне (C-0042); пустая — снять. */
    fun setLabel(contactId: String, label: String) {
        graph.setLabel(contactId, label.trim())
    }

    /** Метка контакта, данная здесь или на телефоне; `null` — без имени. */
    fun labelOf(contactId: String): String? = names.value[contactId]

    /** Таймер исчезающих чата [contactId], секунды; `0` — выкл. (C-0068; менять — с телефона). */
    fun disappearTimer(contactId: String): Int = graph.chat.messages.disappearTimer(contactId)

    /**
     * Имя отправителя сообщения группы (C-0051): метка моего контакта, имя из содержимого или «Участник».
     * `null` — личный чат или своё сообщение: подписи над пузырём нет.
     */
    fun senderTitle(message: ChatMessage): String? = senderTitleOf(message, selectedGroup.value, ::labelOf)

    /** Участники выбранной группы для «@»-списка по запросу [query] (C-0052). */
    fun mentionCandidates(query: String): List<MentionCandidate> {
        val key = selected.value ?: return emptyList()
        return chat.inly.desktop.ui.mentionCandidates(selectedGroup.value, messages.value.messages(key), ::labelOf, query)
    }

    /** «Загрузить историю с телефона» в настройках: телефон соберёт пакет заново. */
    fun requestHistory() {
        graph.requestHistory()
    }

    /** Привязка к телефону (C-0040): пока не LINKED, окно показывает QR. */
    val link: StateFlow<DesktopLink> = graph.link

    /** Содержимое QR привязки; `null` — кода ещё нет. */
    val linkQr = MutableStateFlow<String?>(null)

    /** Нет связи при получении кода. */
    val linkOffline = MutableStateFlow(false)

    /** Окно открылось: канал устройства включается; привязан — контакты загружаются, нет — QR, пока телефон не привяжет. */
    fun start() {
        graph.chat.messages.activate()
        // Другая копия Inly на диске (C-0062): постоянное предупреждение, пока пользователь её не удалит.
        scope.launch(Dispatchers.IO) {
            DesktopInstall.otherCopies().firstOrNull()?.let { path -> notice.value = DesktopStrings.otherCopy(path) }
        }
        scope.launch {
            while (true) {
                if (graph.checkLink() == DesktopLink.LINKED) {
                    graph.communication.refresh()
                    // Группы этой учётной записи: строки чатов и состав участников (C-0051).
                    graph.chat.groups?.refresh()
                    sendOffline.value = graph.communication.state.value.failure == CommunicationFailure.NETWORK
                    // Отвязали (с телефона или здесь) — снова QR.
                    graph.link.first { it != DesktopLink.LINKED }
                    continue
                }
                waitForLink()
            }
        }
    }

    /** QR с кодом, пока компьютер не привяжут: код — раз в [LINK_CODE_REFRESH_MILLIS], проверка — раз в [LINK_POLL_MILLIS]. */
    private suspend fun waitForLink() {
        var codeAt = 0L
        while (graph.link.value != DesktopLink.LINKED) {
            val now = System.currentTimeMillis()
            if (linkQr.value == null || now - codeAt > LINK_CODE_REFRESH_MILLIS) {
                when (val code = graph.linkedDevices.linkCode()) {
                    is BackendResult.Success -> { linkQr.value = code.value.qr; linkOffline.value = false; codeAt = now }
                    is BackendResult.Failure -> linkOffline.value = true
                }
            }
            delay(LINK_POLL_MILLIS)
            graph.checkLink()
        }
        linkQr.value = null
        // Канал переподключится сам (4011 relink); лента — после привязки, метки — у телефона.
        graph.chat.messages.sync()
        graph.requestLabels()
    }

    /** Отвязать этот компьютер: сервер забывает его, данные здесь стираются — снова QR. */
    fun unlinkThis() {
        scope.launch {
            val me = graph.linkedDevices.devices.value.firstOrNull { it.current }?.id
            if (me != null) graph.linkedDevices.unlink(me)
            graph.forgetLink()
        }
    }

    /** Сообщение, к которому прокрутить открытый чат (поиск, C-0045); `null` — некуда. */
    val focusMessage = MutableStateFlow<String?>(null)

    /** Открыть чат [contactId] на сообщении [messageId] из поиска. */
    fun selectMessage(contactId: String, messageId: String) {
        select(contactId)
        focusMessage.value = messageId
    }

    /** Выбран чат [id]: его входящие сразу «прочитаны», пуш не показывается. */
    fun select(id: String) {
        if (selected.value != id) {
            clearLinkPreview()
            linkDismissed = null
        }
        selected.value = id
        graph.chat.messages.openChat(id)
    }

    /** Позвонить выбранному контакту: [video] — видеозвонок, иначе голосовой (C-0027 Ф4). */
    fun startCall(video: Boolean) {
        val contactId = selected.value ?: return
        // В группе звонков нет: звонок возможен только в личном чате (C-0051).
        if (GroupChat.isGroup(contactId)) return
        scope.launch { graph.callLauncher.place(CallPlacement(CallTarget.Contact(contactId), video)) }
    }

    /** Выйти из выбранной группы (C-0051): чат закрывается, группа уходит из списка после ответа сервера. */
    fun leaveGroup() {
        // id группы по ключу чата: у личного чата выходить некуда.
        val groupId = GroupChat.groupId(selected.value) ?: return
        selected.value = null
        scope.launch { graph.chat.groups?.leave(groupId) }
    }

    /** Id открытого канала, если выбор уже совпал с его группой; иначе `null`. */
    private fun activeChannelId(): String? {
        val keyId = GroupChat.groupId(selected.value) ?: return null
        val entry = selectedChannel.value ?: return null
        return entry.group.id.takeIf { id -> id.equals(keyId, ignoreCase = true) }
    }

    /** Выбранный канал, если его id совпадает с [groupId]; иначе `null` — действие из старого канала не идёт. */
    private fun activeChannel(groupId: String): GroupEntry? =
        selectedChannel.value?.takeIf { entry ->
            entry.group.id == groupId && GroupChat.groupId(selected.value)?.equals(groupId, ignoreCase = true) == true
        }

    /** Записать отказ [failure] действия канала [groupId], только если он всё ещё открыт (C-0073 Ф7). */
    private fun reportChannelError(groupId: String, failure: GroupFailure) {
        channelNoticeFor(activeChannelId(), groupId, failure)?.let { notice ->
            channelError.value = notice
        }
    }

    /** Убрать ошибку канала [groupId], если она его (C-0073 Ф7). */
    private fun clearChannelError(groupId: String) {
        if (channelError.value?.channelId == groupId) channelError.value = null
    }

    /** Отправить пост [text] в канал [channelId] (C-0073 Ф7); `true` — ушло, `false` — текст остаётся в поле. */
    suspend fun sendPost(channelId: String, text: String): Boolean {
        val entry = activeChannel(channelId) ?: return false
        if (!entry.group.myRole.canManage || text.isBlank()) return false
        val channels = graph.chat.channels ?: return false
        clearChannelError(channelId)
        return when (val result = channels.send(channelId, text.trim())) {
            is GroupResult.Done -> true
            is GroupResult.Failed -> {
                reportChannelError(channelId, result.failure)
                false
            }
        }
    }

    /** Отправить пост с файлом [path] и подписью [text] в канал [channelId] (C-0073 Ф7); `false` — текст остаётся. */
    suspend fun sendPostFile(channelId: String, path: String, text: String = ""): Boolean {
        val entry = activeChannel(channelId) ?: return false
        if (!entry.group.myRole.canManage) return false
        val channels = graph.chat.channels ?: return false
        val file = File(path)
        clearChannelError(channelId)
        return when (val upload = channels.uploadAttachment(channelId, file, channelMimeOf(path), file.name)) {
            is GroupResult.Failed -> {
                reportChannelError(channelId, upload.failure)
                false
            }
            is GroupResult.Done -> {
                val caption = text.trim().takeIf { it.isNotEmpty() }
                when (val sent = channels.send(channelId, caption, attachmentId = upload.value)) {
                    is GroupResult.Done -> true
                    is GroupResult.Failed -> {
                        reportChannelError(channelId, sent.failure)
                        false
                    }
                }
            }
        }
    }

    /** Поставить или снять реакцию [emoji] на пост [postId] канала [channelId] (C-0073 Ф7); та же снимается. */
    fun reactPost(channelId: String, postId: String, emoji: String) {
        if (activeChannel(channelId) == null) return
        val post = channelData.value?.takeIf { value -> value.channelId == channelId }
            ?.posts?.firstOrNull { value -> value.id == postId } ?: return
        if (post.deleted) return
        val channels = graph.chat.channels ?: return
        clearChannelError(channelId)
        val next = toggledReaction(post.myReaction, emoji)
        scope.launch {
            when (val result = channels.react(channelId, postId, next)) {
                is GroupResult.Done -> Unit
                is GroupResult.Failed -> reportChannelError(channelId, result.failure)
            }
        }
    }

    /** Удалить пост [postId] канала [channelId] (C-0073 Ф7): автор поста или владелец/админ. */
    fun deletePost(channelId: String, postId: String) {
        val entry = activeChannel(channelId) ?: return
        val post = channelData.value?.takeIf { value -> value.channelId == channelId }
            ?.posts?.firstOrNull { value -> value.id == postId } ?: return
        if (!canDeleteChannelPost(entry.group.myRole.canManage, post)) return
        val channels = graph.chat.channels ?: return
        clearChannelError(channelId)
        scope.launch {
            when (val result = channels.delete(channelId, postId)) {
                is GroupResult.Done -> Unit
                is GroupResult.Failed -> reportChannelError(channelId, result.failure)
            }
        }
    }

    /** Закрепить ([pinned]) или открепить пост [postId] канала [channelId] (C-0073 Ф7); только владелец/админ. */
    fun pinPost(channelId: String, postId: String, pinned: Boolean) {
        val entry = activeChannel(channelId) ?: return
        val post = channelData.value?.takeIf { value -> value.channelId == channelId }
            ?.posts?.firstOrNull { value -> value.id == postId } ?: return
        if (!canPinChannelPost(entry.group.myRole.canManage, post)) return
        val channels = graph.chat.channels ?: return
        clearChannelError(channelId)
        scope.launch {
            when (val result = channels.pin(channelId, postId, pinned)) {
                is GroupResult.Done -> Unit
                is GroupResult.Failed -> reportChannelError(channelId, result.failure)
            }
        }
    }

    /** Лента канала [channelId] показана до [num]: отметить прочитанным, только если открыт ещё он (C-0073 Ф7). */
    fun markChannelRead(channelId: String, num: Long) {
        val target = channelReadTarget(activeChannelId(), channelId, num) ?: return
        val channels = graph.chat.channels ?: return
        scope.launch { channels.markRead(channelId, target) }
    }

    /** Скачать (дисковый кеш сервиса) и декодировать фото поста по id вложения; зовёт Compose при создании элемента. */
    suspend fun channelPhoto(attachmentId: String): ImageBitmap? {
        val channels = graph.chat.channels ?: return null
        val file = channels.media(attachmentId) ?: return null
        return withContext(Dispatchers.IO) {
            ensureActive()
            val bytes = try {
                file.readBytes()
            } catch (error: IOException) {
                null
            } ?: return@withContext null
            ensureActive()
            decodeChannelPhoto(bytes)
        }
    }

    /** «Позвонить по ссылке» (C-0027 Ф5): звонок ждёт гостя в браузере, ссылка — в `callState.linkUrl`. */
    fun startLinkCall() {
        scope.launch { graph.callLauncher.place(CallPlacement(CallTarget.Link(), video = false)) }
    }

    /** «Ответить» на входящий: отказ ответа виден в состоянии звонка (`failure`). */
    fun answer() {
        scope.launch { graph.calls.answerIncoming() }
    }

    /** Положить трубку, отменить вызов или отклонить входящий — решает фаза звонка. */
    fun hangUp() {
        graph.calls.hangUp()
    }

    /** Микрофон: выключить или включить. */
    fun toggleMute() {
        graph.calls.perform(CallControl.Mute(!callState.value.isMuted))
    }

    /** Камера: включить или выключить. */
    fun toggleCamera() {
        graph.calls.perform(CallControl.Camera(!callState.value.video.cameraOn))
    }

    /** «Закрыть» на экране конца звонка: состояние снова «нет звонка». */
    fun dismissEnded() {
        graph.calls.dismissEnded()
    }

    /** Повторяем проверку из шапки при выборе и при повторной отправке. */
    private fun canSendArrival(key: String): Boolean = selected.value == key &&
        arrivalTarget(key, graph.communication.state.value.contacts, groups.value.find { it.group.chatKey == key }) == key

    /** Самостоятельная отправка не меняет ни черновик, ни превью ссылки. */
    fun sendArrival(key: String, phrase: String) {
        if (!canSendArrival(key) || phrase !in DesktopStrings.arrivalPhrases) return
        val kind = if (phrase == DesktopStrings.arrivalPhrases.first()) ArrivalKind.HOME else ArrivalKind.ARRIVED
        scope.launch { graph.chat.messages.sendArrival(phrase, key, kind) }
    }

    /** Повтор использует прежний идентификатор. */
    fun retryArrival(message: ChatMessage) {
        if (!message.sealedOnly || !canSendArrival(message.contactId)) return
        scope.launch { graph.chat.messages.retry(message.id, message.contactId) }
    }

    /** Отправить [text] выбранному контакту; пустой текст не уходит. */
    fun send(text: String) {
        send(text, emptyList())
    }

    /** Отправить [text] с упоминаниями группы [mentions] (C-0052; смещения — в [text]); готовое превью ссылки — с ним. */
    fun send(text: String, mentions: List<ChatMention>) {
        val contactId = selected.value ?: return
        if (text.isBlank()) return
        val draft = linkPreview.value?.takeIf { it.preview.url == LinkPreview.firstLink(text.trim()) }
        clearLinkPreview(keepDraft = draft)
        linkDismissed = null
        scope.launch {
            val image = draft?.image?.takeIf { mentions.isEmpty() }
            val failure = if (draft != null && image != null) {
                graph.chat.linkPreviews?.consumed(draft)
                graph.chat.messages.sendAttachment(image, text, contactId, linkPreview = draft.preview)
            } else {
                draft?.let { graph.chat.linkPreviews?.discard(it) }
                val preview = draft?.preview?.copy(image = false)
                graph.chat.messages.send(text, contactId, mentions = mentions, linkPreview = preview)
            }
            sendOffline.value = failure == MessageFailure.NETWORK
        }
    }

    /** Превью ссылки для поля ввода (C-0053, ADR-073); `null` — плашки нет. */
    val linkPreview = MutableStateFlow<LinkPreviewDraft?>(null)

    /** Ссылка, превью которой грузится (плашка «Загрузка превью…»); `null` — не грузится. */
    val linkLoading = MutableStateFlow<String?>(null)

    /** Ссылка, превью которой человек убрал крестиком: для неё не строим, пока текст её содержит. */
    private var linkDismissed: String? = null
    private var linkJob: Job? = null

    /** Текст поля ввода изменился: превью первой ссылки — через паузу, другая ссылка — заново. */
    fun onComposerText(text: String) {
        val drafts = graph.chat.linkPreviews ?: return
        val url = drafts.linkIn(text)?.takeUnless { it == linkDismissed }
        if (url == null) {
            clearLinkPreview()
            return
        }
        if (url == linkPreview.value?.preview?.url || url == linkLoading.value) return
        linkJob?.cancel()
        linkLoading.value = url
        linkJob = scope.launch {
            delay(LINK_PREVIEW_PAUSE_MS)
            val draft = drafts.build(text)
            if (linkLoading.value != url) return@launch
            linkPreview.value?.takeIf { it != draft }?.let(drafts::discard)
            linkPreview.value = draft
            linkLoading.value = null
        }
    }

    /** Крестик плашки: для этой ссылки превью больше не строим. */
    fun dismissLinkPreview() {
        linkDismissed = linkPreview.value?.preview?.url ?: linkLoading.value
        clearLinkPreview()
    }

    /** Плашку убрать; черновик (кроме [keepDraft] — он уходит с сообщением) — выбросить. */
    private fun clearLinkPreview(keepDraft: LinkPreviewDraft? = null) {
        linkJob?.cancel()
        linkLoading.value = null
        linkPreview.value?.takeIf { it != keepDraft }?.let { graph.chat.linkPreviews?.discard(it) }
        linkPreview.value = null
    }

    /**
     * Отправить файл [path] выбранному контакту без подписи: фото, видео и документы готовит сервис вложений
     * (по расширению), отказ подготовки показывается полосой над чатом.
     */
    fun sendFile(path: String) {
        val contactId = selected.value ?: return
        notice.value = null
        scope.launch {
            when (val outcome = prepare(path)) {
                is PrepareOutcome.Ready -> {
                    val failure = graph.chat.messages.sendAttachment(outcome.attachment, caption = "", contactId = contactId)
                    sendOffline.value = failure == MessageFailure.NETWORK
                }
                is PrepareOutcome.Failed -> notify(noticeOf(outcome.reason))
            }
        }
    }

    /** Закрепы сообщений по чатам (C-0056): id контакта → id закреплённых; общие для пары, приходят с лентой. */
    val pinnedMessages: StateFlow<Map<String, List<String>>> = graph.chat.preferences.prefs
        .map { prefs -> prefs.pinnedMessages }
        .stateIn(scope, SharingStarted.Eagerly, emptyMap())

    /** Закрепить ([pinned]) или открепить сообщение [messageId] выбранного чата. */
    fun pin(messageId: String, pinned: Boolean) {
        val contactId = selected.value ?: return
        scope.launch { graph.chat.messages.pin(messageId, contactId, pinned) }
    }

    /** «Отправить сейчас» отложенного [messageId] выбранного чата: перенос на `null` — сервер доставит сразу (C-0069). */
    fun sendScheduledNow(messageId: String) {
        val contactId = selected.value ?: return
        scope.launch { scheduledFailure(graph.chat.messages.reschedule(messageId, contactId, null)) }
    }

    /** «Удалить» отложенное [messageId] до отправки: прежнее «удалить у всех», собеседник ничего не узнает (ADR-076 п.5). */
    fun deleteScheduled(messageId: String) {
        val contactId = selected.value ?: return
        scope.launch { scheduledFailure(graph.chat.messages.deleteForEveryone(messageId, contactId)) }
    }

    /** Наборы стикеров (C-0072). */
    val stickers: StickerStore get() = graph.stickers

    /** Плитки карты геопозиции (C-0118). */
    val mapTiles: MapTiles get() = graph.mapTiles

    /** Отправить стикер [sticker] в открытый чат (C-0072): в «недавние», отказ — полоса «нет сети». */
    fun sendSticker(sticker: ChatSticker) {
        val contactId = selected.value ?: return
        graph.stickers.used(sticker)
        scope.launch {
            if (!sticker.isOwn) return@launch pollFailure(graph.chat.messages.sendSticker(sticker, contactId))
            // Свой стикер (C-0126, ADR-115) уходит картинкой с признаком стикера.
            val picture = withContext(Dispatchers.IO) { graph.stickers.ownAttachment(sticker, graph.chat.messages.files) }
            if (picture != null) pollFailure(graph.chat.messages.sendAttachment(picture, "", contactId))
        }
    }

    /** Стикер из сообщения [message] — в «Мои» (C-0126). */
    fun keepSticker(message: ChatMessage) {
        val emoji = message.attachment?.stickerEmoji ?: return
        val name = message.attachment?.localFile ?: return
        scope.launch {
            val image = withContext(Dispatchers.IO) { runCatching { graph.chat.messages.files.file(name).readBytes() }.getOrNull() }
            if (image != null) graph.stickers.addOwn(image, emoji)
        }
    }

    /** Календарь открытой группы (C-0115). */
    val calendar: DesktopCalendar = DesktopCalendar(graph.chat, scope) {
        selectedGroup.value?.takeIf { it.group.chatKey == selected.value }
    }

    /** Альбомы открытой группы (C-0116). */
    val albums: DesktopAlbums = DesktopAlbums(graph.chat, scope) {
        selectedGroup.value?.takeIf { it.group.chatKey == selected.value }
    }

    /** SOS близких: уведомление в трее, даже если окно скрыто (C-0117). */
    val sosAlerts: chat.inly.desktop.SosAlerts =
        chat.inly.desktop.SosAlerts(now = { java.time.Instant.now().epochSecond })

    /** Показывает SOS и отбой через [show] — имя контакта и текст. */
    suspend fun watchSos(show: (String, String) -> Unit) {
        graph.chat.messages.state.collect { state ->
            for (item in sosAlerts.fresh(state.chats)) {
                val name = rows.value.firstOrNull { it.id == item.contactId }?.title ?: DesktopStrings.unnamedContact
                show(name, if (item.kind == SosKind.ON) DesktopStrings.sosNotice else DesktopStrings.sosNoticeOff)
            }
        }
    }

    /** Напоминания о событиях групп на этом компьютере. */
    val calendarAlerts: chat.inly.desktop.CalendarAlerts = chat.inly.desktop.CalendarAlerts(
        chat.inly.messenger.services.messages.ReminderPlanner(graph.chat, now = { java.time.Instant.now().epochSecond }),
    )

    /** Действия привязаны к ключу группы, даже если выделение чата уже сменилось. */
    fun changeShopping(key: String, change: chat.inly.messenger.models.messages.ShoppingChange) {
        if (selected.value != key || selectedGroup.value?.group?.chatKey != key) return
        scope.launch { graph.chat.messages.changeShopping(key, change) }
    }

    /** Повтор ожидающих операций с теми же client_id. */
    fun retryShopping(key: String, ids: List<String>) {
        if (selected.value != key || selectedGroup.value?.group?.chatKey != key) return
        scope.launch {
            for (id in ids) graph.chat.messages.retry(id, key)
        }
    }

    /** Голос в опросе [messageId] открытой группы (C-0070): номера вариантов, пусто — отозвать. */
    fun votePoll(messageId: String, choices: List<Int>) {
        val contactId = selected.value ?: return
        val me = selectedGroup.value?.group?.myMemberId ?: return
        scope.launch { pollFailure(graph.chat.messages.vote(contactId, messageId, choices, me)) }
    }

    /** Закрыть свой опрос [messageId] (C-0070): голоса больше не принимаются. */
    fun closePoll(messageId: String) {
        val contactId = selected.value ?: return
        val me = selectedGroup.value?.group?.myMemberId ?: return
        scope.launch { pollFailure(graph.chat.messages.closePoll(contactId, messageId, me)) }
    }

    /** Отказ голоса или закрытия: полоса «нет сети». */
    private fun pollFailure(failure: MessageFailure?) {
        if (failure != null) notify(DesktopStrings.offline)
    }

    /** Отказ действия с отложенным: уже ушло — своя подпись, без сети — полоса «нет сети», прочее — тоже она. */
    private fun scheduledFailure(failure: MessageFailure?) {
        when (failure) {
            null -> Unit
            MessageFailure.ALREADY_DELIVERED -> notify(DesktopStrings.scheduledAlready)
            else -> notify(DesktopStrings.offline)
        }
    }

    /** «Открепить все» в выбранном чате. */
    fun unpinAll() {
        val contactId = selected.value ?: return
        scope.launch { graph.chat.messages.unpinAll(contactId) }
    }

    /** Скачать вложение сообщения [messageId]: файл ложится в папку вложений, сервер стирает свою копию. */
    fun download(messageId: String) {
        val contactId = selected.value ?: return
        scope.launch { graph.chat.messages.download(messageId, contactId) }
    }

    /** Открыть вложение сообщения [message] системой: файл берётся из папки вложений этого компьютера. */
    fun openAttachment(message: ChatMessage) {
        val local = message.attachment?.localFile ?: return
        if (!Desktop.isDesktopSupported()) {
            notify(DesktopStrings.fileUnreadable)
            return
        }
        try {
            Desktop.getDesktop().open(attachmentFile(local))
        } catch (_: IOException) {
            notify(DesktopStrings.fileUnreadable)
        }
    }

    /** Запомнить имя профиля [name]; предел длины держит хранилище. */
    fun setDisplayName(name: String) {
        graph.communicationPrefs.setDisplayName(name)
    }

    /** Запомнить тему [value]: окно перекрашивается сразу. */
    fun setAppearance(value: AppAppearance) {
        graph.appearance.setAppearance(value)
    }

    /** Режим чтения (C-0126). */
    val reading: StateFlow<ReadingSettings> = graph.appearance.reading

    /** Запомнить режим чтения [value]. */
    fun setReading(value: ReadingSettings) {
        graph.appearance.setReading(value)
    }

    /** Поставить своё фото из файла [path]: байты читаются в фоне, сервис сам обрежет и отправит на сервер. */
    fun setMyPhoto(path: String) {
        scope.launch {
            val bytes = withContext(Dispatchers.IO) {
                runCatching { File(path).readBytes() }.getOrNull()
            }
            if (bytes == null || bytes.isEmpty()) {
                notify(DesktopStrings.fileUnreadable)
                return@launch
            }
            if (!graph.avatars.setMyPhoto(bytes)) notify(DesktopStrings.offline)
        }
    }

    /** Убрать своё фото с сервера и с компьютера. */
    fun removeMyPhoto() {
        scope.launch { graph.avatars.removeMyPhoto() }
    }

    /** «Удалить мои данные»: сервер, история, аватары, настройки; ключ устройства остаётся (как на Android). */
    fun eraseAll() {
        scope.launch {
            val result = graph.dataEraser.erase()
            if (result is BackendResult.Failure) notify(DesktopStrings.eraseFailed)
            // Привязанный компьютер этим отвязывается (сервер забыл его) — снова QR (C-0040).
            else graph.forgetLink()
        }
    }

    /** Новая ссылка приглашения; `null` — сервер не ответил (диалог покажет «Нет сети»). */
    suspend fun createInvite(): String? {
        invite.value = null
        return when (val result = graph.communication.createInvite()) {
            is CommunicationResult.Done -> result.value.url.also { url ->
                invite.value = url
                watchInvite(result.value.code, url)
            }
            is CommunicationResult.Failed -> {
                sendOffline.value = result.failure == CommunicationFailure.NETWORK
                null
            }
        }
    }

    /** Опрос выданного приглашения, как на телефоне: собеседник погасил код — список обновляется, его чат выбран. */
    private var inviteWatch: Job? = null

    private fun watchInvite(code: String, url: String) {
        inviteWatch?.cancel()
        inviteWatch = scope.launch {
            // Личная ссылка не гаснет: новый добавившийся виден по смене contact_id (как InviteViewModel телефона).
            var seen = (graph.communication.link(code) as? CommunicationResult.Done)?.value?.contactId
            repeat(INVITE_POLLS) {
                delay(INVITE_POLL_MILLIS)
                val link = (graph.communication.link(code) as? CommunicationResult.Done)?.value
                val joined = link?.contactId?.takeIf { it != seen }
                if (link?.reusable == true && joined != null) {
                    seen = joined
                    graph.communication.refresh()
                    select(joined)
                    return@repeat
                }
                if (link?.isRedeemed == true) {
                    graph.communication.refresh()
                    link.contactId?.let(::select)
                    if (invite.value == url) invite.value = null
                    return@launch
                }
            }
        }
    }

    /** Погасить код [code]: `true` — контакт появился и выбран, `false` — код не подошёл. */
    suspend fun redeem(code: String): Boolean {
        codeRejected.value = false
        return when (val result = graph.communication.redeem(code.trim())) {
            is CommunicationResult.Done -> {
                select(result.value.contact.id)
                true
            }
            is CommunicationResult.Failed -> {
                sendOffline.value = result.failure == CommunicationFailure.NETWORK
                codeRejected.value = true
                false
            }
        }
    }

    /** Готовит [path] к отправке: фото, видео или документ — по расширению файла. */
    private suspend fun prepare(path: String): PrepareOutcome {
        val extension = path.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return when (extension) {
            in PHOTO_EXTENSIONS -> graph.chat.preparer.photo(path, hd = false)
            in VIDEO_EXTENSIONS -> graph.chat.preparer.video(path)
            else -> graph.chat.preparer.document(path)
        }
    }

    /** Показать ошибку [text] над чатом; та же ошибка позже снимается сама. */
    private fun notify(text: String) {
        notice.value = text
        scope.launch {
            delay(NOTICE_MILLIS)
            if (notice.value == text) notice.value = null
        }
    }

    /** Текст отказа подготовки вложения. */
    private fun noticeOf(reason: PrepareFailure): String = when (reason) {
        PrepareFailure.UNREADABLE -> DesktopStrings.fileUnreadable
        PrepareFailure.TOO_LARGE -> DesktopStrings.fileTooLarge
        PrepareFailure.UNSUPPORTED -> DesktopStrings.fileUnsupported
    }

    /** Последняя активность чата: сообщение, звонок или создание контакта (как на Android ChatsViewModel). */
    private fun activityOf(contact: Contact, state: MessagesState): Long = maxOf(
        state.messages(contact.id).lastOrNull { !it.isUnsent }?.createdAt ?: 0L,
        contact.lastCallAt ?: contact.createdAt ?: 0L,
    )

}

/** Данные ленты канала с его id: корневые посты по `num` и ожидание ключа (C-0073 Ф7). */
internal data class ChannelData(
    val channelId: String,
    val posts: List<ChannelPost> = emptyList(),
    val waitingKey: Boolean = false,
)

/** Ошибка действия в канале с id того канала, где действие началось (C-0073 Ф7). */
internal data class ChannelNotice(val channelId: String, val text: String)

/** Состояние экрана канала: шапка и только данные/ошибка того же id (C-0073 Ф7). */
data class ChannelView(
    val channel: GroupEntry? = null,
    val posts: List<ChannelPost> = emptyList(),
    val waitingKey: Boolean = false,
    val error: String? = null,
)

/** Собрать состояние экрана [channel] только из данных и ошибки с тем же id — чужие не показываются. */
internal fun channelViewOf(channel: GroupEntry?, data: ChannelData?, notice: ChannelNotice?): ChannelView {
    val id = channel?.group?.id
    val same = data?.takeIf { value -> value.channelId == id }
    return ChannelView(
        channel = channel,
        posts = same?.posts.orEmpty(),
        waitingKey = same?.waitingKey == true,
        error = notice?.takeIf { value -> value.channelId == id }?.text,
    )
}

/** До какого `num` отметить прочитанным канал [fromChannelId], если открыт ещё он; иначе `null`. */
internal fun channelReadTarget(activeChannelId: String?, fromChannelId: String, num: Long): Long? =
    num.takeIf { it > 0 && activeChannelId == fromChannelId }

/** Ошибка отказа [failure] действия канала [groupId], если он ещё открыт; иначе `null`. */
internal fun channelNoticeFor(activeChannelId: String?, groupId: String, failure: GroupFailure): ChannelNotice? =
    if (activeChannelId == groupId) ChannelNotice(groupId, channelFailText(failure)) else null

/** Декодировать байты фото канала через Skia (штатный путь вместо устаревшего `loadImageBitmap`). */
internal fun decodeChannelPhoto(bytes: ByteArray): ImageBitmap? = try {
    SkiaImage.makeFromEncoded(bytes).toComposeImageBitmap()
} catch (_: Exception) {
    null
}

/** Расширения фото канала и их mime: остальное уходит как `application/octet-stream`. */
private val CHANNEL_PHOTO_MIME = mapOf(
    "jpg" to "image/jpeg",
    "jpeg" to "image/jpeg",
    "png" to "image/png",
    "webp" to "image/webp",
    "gif" to "image/gif",
    "heic" to "image/heic",
)

/** MIME файла поста по расширению пути [path] (C-0073 Ф7). */
internal fun channelMimeOf(path: String): String =
    CHANNEL_PHOTO_MIME[path.substringAfterLast('.', "").lowercase(Locale.ROOT)] ?: "application/octet-stream"

/** Реакция после клика: повтор моей реакции [emoji] снимает её (`null`), иначе ставит. */
internal fun toggledReaction(mine: String?, emoji: String): String? = if (mine == emoji) null else emoji

/** Короткий текст отказа GroupFailure для экрана канала (C-0073 Ф7). */
internal fun channelFailText(failure: GroupFailure): String = when (failure) {
    GroupFailure.NETWORK -> DesktopStrings.offline
    GroupFailure.NOT_FOUND -> DesktopStrings.channelNotFound
    GroupFailure.FORBIDDEN -> DesktopStrings.channelForbidden
    GroupFailure.FULL -> DesktopStrings.channelFull
    GroupFailure.OWNER_MUST_TRANSFER -> DesktopStrings.channelOwnerTransfer
    GroupFailure.INVITE_INVALID -> DesktopStrings.channelInviteInvalid
    GroupFailure.UNAVAILABLE -> DesktopStrings.channelUnavailable
    GroupFailure.NEEDS_UPDATE -> DesktopStrings.channelNeedsUpdate
    GroupFailure.NO_KEY -> DesktopStrings.channelWaitingKey
    GroupFailure.COMMENTS_OFF -> DesktopStrings.channelCommentsOff
    GroupFailure.OTHER -> DesktopStrings.channelFailed
}

/** Файл вложения [local] в папке вложений этого компьютера (её создаёт DesktopGraph). */
internal fun attachmentFile(local: String): File = File(DesktopPaths.root, "attachments/$local")

/**
 * «Сейчас» для таймера звонка, мс: та же монотонная шкала, что у `DesktopClock` (`System.nanoTime`), —
 * `answeredAtMillis` приходит от часов движка, календарное время с ним не сравнивается.
 */
internal fun monotonicMillis(): Long = System.nanoTime() / NANOS_IN_MILLI

/** Размер файла строкой: «125 КБ» или «2,4 МБ». */
internal fun sizeLabel(bytes: Long): String = if (bytes >= BYTES_IN_MEGA) {
    String.format(Locale.ROOT, "%.1f %s", bytes / BYTES_IN_MEGA.toDouble(), DesktopStrings.megaBytes)
} else {
    "${(bytes / BYTES_IN_KILO).coerceAtLeast(1)} ${DesktopStrings.kiloBytes}"
}

/** Пауза между опросами приглашения, мс (лимит сервера /v1/links — 30 в минуту с IP). */
private const val INVITE_POLL_MILLIS = 4_000L

/** Пауза после ввода, прежде чем строить превью ссылки (C-0053). */
private const val LINK_PREVIEW_PAUSE_MS = 600L

/** Сколько раз опрашивать приглашение: ~10 минут, дольше диалог не держат. */
private const val INVITE_POLLS = 150
