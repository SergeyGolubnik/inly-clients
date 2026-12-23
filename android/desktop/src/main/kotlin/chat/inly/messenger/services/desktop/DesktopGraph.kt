// Граф сервисов десктопа (C-0027 Ф2): то же, что ServicesGraph на Android, без пушей, звука и звонков (звонки — Ф4). Общие классы — исходники services/ (см. desktop/build.gradle.kts).
package chat.inly.messenger.services.desktop

import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.models.call.CallIncoming
import chat.inly.messenger.models.communication.AvatarPhoto
import chat.inly.messenger.models.groups.GroupChat
import chat.inly.messenger.models.messages.MessagesTuning
import chat.inly.messenger.services.ServicesConfig
import chat.inly.messenger.services.backend.BackendClient
import chat.inly.messenger.services.backend.BackendEndpoint
import chat.inly.messenger.services.backend.BackendError
import chat.inly.messenger.services.backend.BackendRequest
import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.backend.BackendTransport
import chat.inly.messenger.services.backend.DeviceDataEraser
import chat.inly.messenger.services.backend.DeviceIdentity
import chat.inly.messenger.services.backend.HttpBackendClient
import chat.inly.messenger.services.backend.OkHttpBackendTransport
import chat.inly.messenger.services.backend.StoredDeviceDataEraser
import chat.inly.messenger.services.call.CallEnvironment
import chat.inly.messenger.services.call.CallJournal
import chat.inly.messenger.services.call.CallJournalWatcher
import chat.inly.messenger.services.call.CallLauncher
import chat.inly.messenger.services.call.CallService
import chat.inly.messenger.services.call.HttpCallBackend
import chat.inly.messenger.services.call.LiveCallEngine
import chat.inly.messenger.services.call.LiveCallLauncher
import chat.inly.messenger.services.call.NoCallSystem
import chat.inly.messenger.services.call.OkHttpCallSignalTransport
import chat.inly.messenger.services.call.StoredCallJournal
import chat.inly.messenger.services.channels.ChannelKeyChannel
import chat.inly.messenger.services.channels.ChannelPostStore
import chat.inly.messenger.services.channels.ChannelService
import chat.inly.messenger.services.channels.DirChannelFiles
import chat.inly.messenger.services.channels.HttpChannelsBackend
import chat.inly.messenger.services.communication.AvatarService
import chat.inly.messenger.services.communication.BackendAvatarService
import chat.inly.messenger.services.communication.BackendCommunicationService
import chat.inly.messenger.services.communication.CommunicationPreferences
import chat.inly.messenger.services.communication.CommunicationService
import chat.inly.messenger.services.communication.CommunicationSettings
import chat.inly.messenger.services.communication.FileAvatarFiles
import chat.inly.messenger.services.communication.HttpAvatarBackend
import chat.inly.messenger.services.communication.HttpCommunicationBackend
import chat.inly.messenger.services.communication.InterfaceLanguage
import chat.inly.messenger.services.communication.StoredCommunicationPreferences
import chat.inly.messenger.services.communication.StoredCommunicationSettings
import chat.inly.messenger.services.config.DataStoreConfigCache
import chat.inly.messenger.services.config.ServerDirectory
import chat.inly.messenger.services.desktop.call.DesktopAudioPipeline
import chat.inly.messenger.services.desktop.call.JavaWebRtcVideoMediaProvider
import chat.inly.messenger.services.devices.ContactNames
import chat.inly.messenger.services.devices.HistoryReady
import chat.inly.messenger.services.devices.HistoryTransferService
import chat.inly.messenger.services.devices.LABELS_KEY
import chat.inly.messenger.services.devices.LinkedDevicesService
import chat.inly.messenger.services.e2e.E2eWiring
import chat.inly.messenger.services.groupcall.GroupCallWatch
import chat.inly.messenger.services.groupcall.HttpGroupCallsBackend
import chat.inly.messenger.services.groups.FileGroupSnapshot
import chat.inly.messenger.services.groups.GroupDirectory
import chat.inly.messenger.services.groups.HttpGroupsBackend
import chat.inly.messenger.services.linkpreview.HttpLinkPreviewLoader
import chat.inly.messenger.services.linkpreview.LinkPreviewDrafts
import chat.inly.messenger.services.maps.MapTiles
import chat.inly.messenger.services.messages.BackendMessagesService
import chat.inly.messenger.services.messages.ChatPreferences
import chat.inly.messenger.services.messages.ChatServices
import chat.inly.messenger.services.messages.DeviceChannel
import chat.inly.messenger.services.messages.DeviceChannelEvent
import chat.inly.messenger.services.messages.DeviceChannelTicket
import chat.inly.messenger.services.messages.FileAttachmentFiles
import chat.inly.messenger.services.messages.HttpAttachmentsBackend
import chat.inly.messenger.services.messages.HttpMessagePrivacy
import chat.inly.messenger.services.messages.HttpMessagesBackend
import chat.inly.messenger.services.messages.LabelsCipher
import chat.inly.messenger.services.messages.MessagePrivacyService
import chat.inly.messenger.services.messages.MessagesEnvironment
import chat.inly.messenger.services.messages.MessagesParts
import chat.inly.messenger.services.messages.MessagesService
import chat.inly.messenger.services.messages.MessagesStore
import chat.inly.messenger.services.messages.OkHttpDeviceChannelTransport
import chat.inly.messenger.services.messages.StoredChatPreferences
import chat.inly.messenger.services.messages.noteGroupTimer
import chat.inly.messenger.services.settings.AppSettings
import chat.inly.messenger.services.settings.AppearanceSettings
import chat.inly.messenger.services.settings.DataStoreAppSettings
import chat.inly.messenger.services.settings.StoredAppearanceSettings
import chat.inly.messenger.services.stickers.HttpStickerBackend
import chat.inly.messenger.services.stickers.StickerService
import chat.inly.messenger.services.stickers.StickerStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.util.Locale

/** Сервисы десктопа поверх папки данных [dataDir]. */
public class DesktopGraph(
    private val config: ServicesConfig,
    private val dataDir: File = DesktopPaths.root,
    /** Звуковое устройство WebRTC: null — системное; тесты дают HeadlessAudioDeviceModule (без микрофона). */
    private val audioModule: () -> dev.onvoid.webrtc.media.audio.AudioDeviceModuleBase? = { null },
    /** Платформа при регистрации; тесты с живым сервером изображают ею телефон (C-0064). */
    private val platform: String = DESKTOP_PLATFORM,
) {
    private val settingsStore: DataStore<Preferences> = PreferenceDataStoreFactory.create(
        corruptionHandler = ReplaceFileCorruptionHandler {
            AppLog.note("настройки: файл испорчен и заменён пустым")
            emptyPreferences()
        },
        scope = config.scope + config.dispatchers.io,
        produceFile = { File(dataDir, "settings.preferences_pb") },
    )

    private val secureStore = FileSecureStore(File(dataDir, "secure.properties"))

    private val transport: BackendTransport = OkHttpBackendTransport()

    private val serverDirectory = ServerDirectory(
        cache = DataStoreConfigCache(settingsStore),
        fetch = { url -> fetchConfig(url) },
        clock = config.wallClock,
        defaultUrl = config.backendUrl,
    )

    /** Ссылка на новую версию десктопа из client-config или null, если своя не старше (C-0027 Ф6). */
    public fun desktopUpdate(): DesktopUpdate? = if (System.getProperty("inly.store") == "mas") null else serverDirectory.current?.desktop?.let { d ->
        val url = if (System.getProperty("os.name").lowercase().contains("win")) d.winUrl else d.macUrl
        DesktopUpdate(d.version, url).takeIf { DesktopVersion.isNewer(d.version, DesktopVersion.current) }
    }

    public val settings: AppSettings = DataStoreAppSettings(settingsStore, serverDirectory.activeUrl)

    init {
        config.scope.launch(config.dispatchers.io) { serverDirectory.keepFresh() }
    }

    private val deviceKey = SoftwareDeviceKey(secureStore)

    private val identity = DeviceIdentity(secureStore, deviceKey, config.dispatchers)

    /** Сквозное шифрование (C-0049, ADR-059): ключи — в secure.properties. */
    private val e2e: E2eWiring by lazy {
        E2eWiring.of(secureStore, httpBackend.gateway, config.wallClock::nowEpochSeconds, config.scope)
    }

    internal val httpBackend = HttpBackendClient(
        transport = transport,
        identity = identity,
        baseUrl = { settings.backendUrl.first() },
        onNetworkFailure = serverDirectory::reportNetworkFailure,
        platform = platform,
    )

    public val backend: BackendClient = httpBackend

    public val communicationPrefs: CommunicationPreferences =
        StoredCommunicationPreferences(settingsStore, config.scope, config.dispatchers.io)

    public val communicationSettings: CommunicationSettings =
        StoredCommunicationSettings(settingsStore, config.scope, config.dispatchers.io)

    public val messagePrivacy: MessagePrivacyService by lazy { HttpMessagePrivacy(httpBackend.gateway) }

    public val communication: CommunicationService = BackendCommunicationService(
        backend = HttpCommunicationBackend(httpBackend.gateway),
        preferences = communicationPrefs,
        interfaceLanguage = ::interfaceLanguage,
    )

    private val callJournal: CallJournal by lazy { StoredCallJournal(settingsStore, config.scope, config.dispatchers.io) }

    private val files = FileAttachmentFiles(File(dataDir, "attachments"))

    private val chatPrefs: ChatPreferences = StoredChatPreferences(settingsStore, config.scope, config.dispatchers.io)

    /** Идущие звонки групп (C-0071 Ф7): десктоп в звонок не входит, только показывает плашку «ответьте с телефона». */
    internal val groupCallWatch: GroupCallWatch by lazy { GroupCallWatch(HttpGroupCallsBackend(httpBackend.gateway)) }

    /** Группы (C-0051): каталог групп и участников, снимок — в папке данных; тот же, что у телефона (MessagesGraph). */
    private val groups: GroupDirectory by lazy {
        GroupDirectory(
            backend = HttpGroupsBackend(httpBackend.gateway),
            engine = e2e.engine,
            snapshot = FileGroupSnapshot(File(dataDir, "groups.json")),
        ).apply { onMembershipChanged = groupCallWatch::forget }
    }

    /** Ключи эпох каналов (C-0073 Ф7): приходят `channel_key` от автора и в пакете истории телефона. */
    private val channelKeys: ChannelKeyChannel by lazy { ChannelKeyChannel(secureStore) }

    /** Каналы (C-0073 Ф7, ADR-080 п.8): десктоп читает как устройство подписчика и пишет, если учётная запись — автор. */
    private val channels: ChannelService by lazy {
        ChannelService(
            backend = HttpChannelsBackend(httpBackend.gateway),
            groups = groups,
            keys = channelKeys,
            store = ChannelPostStore(DirChannelFiles(File(dataDir, "channels")), config.dispatchers.io),
            attachmentKeys = e2e.keys,
            myName = { communicationPrefs.prefs.value.trimmedName },
            scope = config.scope,
            attachments = e2e.sealed(HttpAttachmentsBackend(httpBackend.gateway)),
            mediaDir = File(dataDir, "channel_media"),
        )
    }

    public val chat: ChatServices by lazy {
        val preparer = FileAttachmentPreparer(files, { MessagesTuning.FALLBACK_ATTACHMENT_MAX_BYTES }, config.dispatchers.io)
        ChatServices(
            messages = messages(),
            preferences = chatPrefs,
            preparer = preparer,
            recorder = NoVoiceRecorder,
            player = NoVoicePlayer,
            calls = callJournal,
            groups = groups,
            channels = channels,
            linkPreviews = LinkPreviewDrafts(HttpLinkPreviewLoader(), preparer, chatPrefs, files::remove),
        )
    }

    /** Плитки карты геопозиции (C-0118, ADR-106); папку кэша можно удалить. */
    public val mapTiles: MapTiles by lazy {
        MapTiles.of({ serverDirectory.current?.mapTiles }, dataDir, config.dispatchers.io)
    }

    /** Наборы стикеров (C-0072, ADR-079): базовый — ресурс `stickers/inly/` (из design/stickers/inly), загруженные — папка данных. */
    public val stickers: StickerStore by lazy {
        StickerService(
            base = { name -> DesktopGraph::class.java.getResourceAsStream("/stickers/inly/$name") },
            dir = File(dataDir, "stickers"),
            backend = HttpStickerBackend(httpBackend.gateway),
            scope = config.scope,
            io = config.dispatchers.io,
        )
    }

    /** Папка снимка фото из книги телефона: файл `<id контакта>` — байты миниатюры (до [avatars]: тот читает её при создании). */
    private val phonePhotosDir = File(dataDir, "phone-photos")

    public val avatars: AvatarService = BackendAvatarService(
        backend = HttpAvatarBackend(httpBackend.gateway),
        files = FileAvatarFiles(File(dataDir, "avatars"), config.dispatchers.io),
        encoder = ImageIoAvatarEncoder(),
        scope = config.scope,
        io = config.dispatchers.io,
    ).also { service ->
        // Фото из книги телефона (C-0043): последний снимок — с диска сразу, без сети.
        config.scope.launch(config.dispatchers.io) { service.setPhonePhotos(photosOf(readPhonePhotos())) }
    }

    private fun readPhonePhotos(): Map<String, ByteArray> =
        phonePhotosDir.listFiles()?.filter { it.isFile }?.associate { it.name to it.readBytes() }.orEmpty()

    private fun photosOf(bytes: Map<String, ByteArray>): Map<String, AvatarPhoto> =
        bytes.mapValues { (id, jpeg) -> AvatarPhoto(key = "phone:$id:${jpeg.contentHashCode()}", jpeg = jpeg) }

    /** Снимок фото из книги [ready] (C-0043): скачать, заменить папку целиком, показать; удачно — флаг, больше не просить. */
    private suspend fun importPhotos(ready: HistoryReady) {
        val photos = historyTransfer.receivePhotos(ready, deviceKey.agreementKey()) ?: return
        phonePhotosDir.deleteRecursively()
        phonePhotosDir.mkdirs()
        for ((id, bytes) in photos) {
            if (id.matches(CONTACT_ID)) File(phonePhotosDir, id).writeBytes(bytes)
        }
        avatars.setPhonePhotos(photosOf(photos.filterKeys { it.matches(CONTACT_ID) }))
        secureStore.set(PHOTOS_RECEIVED, "1")
    }

    public val appearance: AppearanceSettings =
        StoredAppearanceSettings(settingsStore, config.scope, config.dispatchers.io)

    /** «Удалить мои данные»: сервер, аватары, история, настройки; ключ устройства остаётся (как на Android). */
    public val dataEraser: DeviceDataEraser by lazy { StoredDeviceDataEraser(backend, settingsStore, avatars, chat.messages) }

    private val callEngine: LiveCallEngine by lazy {
        val client = OkHttpCallSignalTransport.newClient()
        LiveCallEngine(
            backend = HttpCallBackend(httpBackend.gateway, httpBackend.relayToken),
            audio = DesktopAudioPipeline(),
            signalTransport = { OkHttpCallSignalTransport(client) },
            env = CallEnvironment(
                microphoneGranted = { true },
                peerName = { contactId, _ -> contactId?.let { communicationPrefs.prefs.value.label(it) } ?: "Inly" },
            ),
            system = NoCallSystem,
            scope = config.scope + config.dispatchers.main,
            clock = config.clock,
            videoProvider = JavaWebRtcVideoMediaProvider(audioModule = audioModule, post = { runnable -> config.scope.launch(config.dispatchers.main) { runnable.run() } }),
        ).also { CallJournalWatcher(callJournal, config.wallClock).watch(it.state, config.scope) }
    }

    /** Звонки (F12/F13) на webrtc-java (C-0027 Ф4). */
    public val calls: CallService get() = callEngine

    public val callLauncher: CallLauncher by lazy {
        LiveCallLauncher(callEngine, communicationPrefs, HttpCallBackend(httpBackend.gateway, httpBackend.relayToken))
    }

    public fun interfaceLanguage(): String = InterfaceLanguage.code(Locale.getDefault())

    private fun messages(): MessagesService {
        val store = MessagesStore(
            history = JsonHistoryStorage(File(dataDir, "messages/history.json")),
            files = files,
            scope = config.scope,
            io = config.dispatchers.io,
        )
        // Смена таймера исчезающих группы — строка в ленте группы (C-0068).
        groups.onTimerChanged = { change -> store.noteGroupTimer(change, config.wallClock.nowEpochSeconds()) }
        return BackendMessagesService.of(
            parts = MessagesParts(
                store = store,
                backend = e2e.sealed(
                    HttpMessagesBackend(httpBackend.gateway, config.wallClock),
                    groups = groups,
                    myName = { communicationPrefs.prefs.value.trimmedName },
                    channelKeys = channelKeys,
                ),
                attachments = e2e.sealed(HttpAttachmentsBackend(httpBackend.gateway)),
                prefs = chatPrefs,
                env = MessagesEnvironment(
                    myLanguage = ::interfaceLanguage,
                    // Чат группы — не контакт: список контактов из-за него не перечитывается (C-0051).
                    knowsContact = { id -> GroupChat.isGroup(id) || communication.state.value.contacts.any { it.id == id } },
                    onUnknownSender = { config.scope.launch { communication.refresh() } },
                    onProfile = { _, _ -> config.scope.launch { communication.refresh() } },
                    isUnmetered = { true },
                    isAvailable = { true },
                    onKeysChanged = e2e::keysChanged,
                    onGroupChanged = { id -> config.scope.launch { groups.refresh(id) } },
                    groupTimer = groups::timer,
                    // Пушей у десктопа нет: входящий звонок приходит кадром канала (C-0027, ServerCall).
                    onCall = { event ->
                        config.scope.launch {
                            calls.receiveIncoming(CallIncoming(callId = event.callId, contactId = event.contactId, video = event.video))
                        }
                    },
                    onAccount = ::onAccountEvent,
                    onConnected = {
                        requestLabels()
                        channels.onConnected()
                        groupCallWatch.onConnected()
                    },
                    onChannelPost = { id -> channels.onPostChanged(id) },
                    onChannelKeyNeeded = { id -> channels.onKeyNeeded(id) },
                ),
                wallClock = config.wallClock,
            ),
            scope = config.scope,
            files = files,
            channel = DeviceChannel(
                transport = OkHttpDeviceChannelTransport(OkHttpDeviceChannelTransport.newClient()),
                ticket = ::ticket,
                scope = config.scope + config.dispatchers.default.limitedParallelism(1),
            ),
            decoder = null,
        )
    }

    // ---- привязка к телефону (C-0040, ADR-055) ----

    private val mutableLink = MutableStateFlow(DesktopLink.UNKNOWN)

    /** Привязан ли компьютер к телефону; до первой проверки — UNKNOWN. */
    public val link: StateFlow<DesktopLink> = mutableLink.asStateFlow()

    /** Связанные устройства учётной записи (QR-код, список, отвязка себя). */
    public val linkedDevices: LinkedDevicesService by lazy {
        LinkedDevicesService(httpBackend.gateway, { frame -> chat.messages.sendChannelFrame(frame) }, secureStore)
    }

    /** Перенос истории с телефона (C-0042, ADR-056). */
    public val historyTransfer: HistoryTransferService by lazy {
        HistoryTransferService(
            httpBackend.gateway,
            { chat.messages },
            File(dataDir, "tmp"),
            // Ключи каналов из пакета телефона (C-0073): лента открывается сразу, без ожидания автора.
            ContactNames(applyChannelKeys = { keys -> channelKeys.store.import(keys) }),
        )
    }

    /** Метка контакта, данная на компьютере: здесь сразу, телефону — шифром ключа меток (C-0042). */
    public fun setLabel(contactId: String, label: String) {
        communicationPrefs.setLabel(contactId, label)
        linkedDevices.sendLabel(contactId, label.trim().takeIf(String::isNotEmpty))
    }

    /** Попросить историю у телефона ещё раз (Настройки): флаг «импортировано» снимается. */
    public fun requestHistory() {
        secureStore.set(HISTORY_IMPORTED, null)
        if (mutableLink.value == DesktopLink.LINKED) chat.messages.sendChannelFrame("""{"type":"history_request"}""")
    }

    /** Импорт пакета истории: ключ — закрытый ключ компьютера; удачно — флаг, больше не просить. */
    private suspend fun importHistory(ready: HistoryReady) {
        if (historyTransfer.receive(ready, deviceKey.agreementKey())) secureStore.set(HISTORY_IMPORTED, "1")
    }

    /** Проверить привязку: этот компьютер в списке устройств как привязанный. */
    public suspend fun checkLink(): DesktopLink {
        val state = when (val r = linkedDevices.refresh()) {
            is BackendResult.Success ->
                if (r.value.firstOrNull { it.current }?.primary == false) DesktopLink.LINKED else DesktopLink.NEEDS_LINK
            is BackendResult.Failure -> if (r.error is BackendError.Network) mutableLink.value else DesktopLink.NEEDS_LINK
        }
        mutableLink.value = state
        return state
    }

    /** Отвязан (с телефона или здесь): локальные данные стираются, ключ регистрируется заново — снова QR. */
    public suspend fun forgetLink() {
        avatars.clearLocal()
        chat.messages.eraseAll()
        runCatching { settingsStore.edit { preferences -> preferences.clear() } }
        identity.forget()
        secureStore.set(LABELS_KEY, null)
        secureStore.set(HISTORY_IMPORTED, null)
        secureStore.set(PHOTOS_RECEIVED, null)
        phonePhotosDir.deleteRecursively()
        avatars.setPhonePhotos(emptyMap())
        mutableLink.value = DesktopLink.NEEDS_LINK
    }

    /** Привязанный компьютер просит метки у телефона (на каждом подключении и сразу после привязки). */
    public fun requestLabels() {
        if (mutableLink.value != DesktopLink.LINKED) return
        chat.messages.sendChannelFrame("""{"type":"labels_request"}""")
        // Фото из книги телефона (C-0043): пока не пришёл ни один снимок — готовый пакет или просьба телефону.
        if (secureStore.get(PHOTOS_RECEIVED) == null) {
            config.scope.launch {
                val ready = historyTransfer.pendingPhotos().firstOrNull()
                if (ready != null) importPhotos(ready) else chat.messages.sendChannelFrame("""{"type":"photos_request"}""")
            }
        }
        // История до привязки (C-0042): пока не импортирована — готовый пакет или просьба телефону.
        if (secureStore.get(HISTORY_IMPORTED) != null) return
        config.scope.launch {
            val ready = historyTransfer.pending().firstOrNull()
            if (ready != null) importHistory(ready) else chat.messages.sendChannelFrame("""{"type":"history_request"}""")
        }
    }

    /** Кадры учётной записи из канала. */
    private fun onAccountEvent(event: DeviceChannelEvent) {
        config.scope.launch {
            when (event) {
                is DeviceChannelEvent.DeviceLinked -> checkLink()
                is DeviceChannelEvent.DeviceUnlinked ->
                    if (identity.deviceId()?.value == event.deviceId) forgetLink() else linkedDevices.refresh()
                is DeviceChannelEvent.LabelsSync -> {
                    // Ключ меток учётной записи (C-0042): им шифруются метки, данные здесь.
                    event.keyBox?.let { box -> LabelsCipher.open(deviceKey.agreementKey(), box) }?.let(linkedDevices::rememberLabelsKey)
                    val plain = LabelsCipher.open(deviceKey.agreementKey(), event.box) ?: return@launch
                    val labels = linkedDevices.parseLabels(plain)
                    for ((id, name) in labels) communicationPrefs.setLabel(id, name)
                    // Контакт добавили на телефоне после привязки — список не знает его, перечитать (C-0040).
                    val known = communication.state.value.contacts.mapTo(HashSet()) { it.id }
                    if (labels.keys.any { it !in known }) communication.refresh()
                }
                is DeviceChannelEvent.CallAnsweredElsewhere -> calls.answeredElsewhere(event.callId)
                is DeviceChannelEvent.GroupCall -> groupCallWatch.onCall(event.call)
                is DeviceChannelEvent.GroupCallEnded -> groupCallWatch.onEnded(event.groupId, event.callId)
                is DeviceChannelEvent.HistoryReady -> importHistory(HistoryReady(event.id, event.parts, event.box))
                is DeviceChannelEvent.PhotosReady -> importPhotos(HistoryReady(event.id, event.parts, event.box))
                DeviceChannelEvent.ContactsChanged -> communication.refresh()
                else -> Unit
            }
        }
    }

    private suspend fun ticket(): DeviceChannelTicket? =
        when (val token = httpBackend.relayToken()) {
            is BackendResult.Failure -> null
            is BackendResult.Success ->
                DeviceChannelTicket.of(settings.backendUrl.first(), token.value, BackendEndpoint.DEVICE_CHANNEL)
        }

    private suspend fun fetchConfig(url: String): String? =
        try {
            transport.execute(BackendRequest(method = "GET", url = "${url.trimEnd('/')}/${BackendEndpoint.CONFIG}"))
                .takeIf { it.status == HttpURLConnection.HTTP_OK }?.body
        } catch (_: IOException) {
            null
        }
}

/** Привязка десктопа к телефону (C-0040). */
public enum class DesktopLink {
    /** Ещё не проверено. */
    UNKNOWN,

    /** Не привязан: показать QR. */
    NEEDS_LINK,

    /** Привязан к телефону. */
    LINKED,
}

/** Флаг «история с телефона импортирована» в защищённом хранилище (C-0042). */
private const val HISTORY_IMPORTED = "inly.history_imported"

/** Снимок фото из книги телефона получен хотя бы раз (C-0043). */
private const val PHOTOS_RECEIVED = "inly.photos_received"

/** Имя файла снимка — только UUID контакта. */
private val CONTACT_ID = Regex("^[0-9a-f-]{36}$")

/** Платформа десктопа при регистрации: сервер требует привязки (403 link_required). */
private const val DESKTOP_PLATFORM = "desktop"
