/*
 * ServicesGraph.kt
 * Inly Android · Services · Сборка графа
 *
 * Что делает: один раз строит внутренние реализации сервисов и открывает наружу только их интерфейсы.
 * Зачем: реализации в модуле — internal, поэтому приложение и тесты работают с контрактом и подменяют его фейками без
 * исключений из правил (ADR-A10).
 * Связи: создаёт AppContainer в :app; настройки — ServicesConfig.
 */

package chat.inly.messenger.services

import android.Manifest
import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioManager
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import chat.inly.messenger.core.contracts.LaunchOption
import chat.inly.messenger.services.audio.AndroidAudioDeviceMonitor
import chat.inly.messenger.services.audio.AndroidAudioFocusController
import chat.inly.messenger.services.audio.AudioPipeline
import chat.inly.messenger.services.audio.LiveAudioPipeline
import chat.inly.messenger.services.audio.LiveAudioRouter
import chat.inly.messenger.services.audio.route.AndroidAudioRouting
import chat.inly.messenger.services.audio.route.AndroidCommunicationDeviceController
import chat.inly.messenger.services.audio.route.AudioRouting
import chat.inly.messenger.services.audio.route.CommunicationDeviceController
import chat.inly.messenger.services.backend.BackendClient
import chat.inly.messenger.services.backend.BackendEndpoint
import chat.inly.messenger.services.backend.BackendRequest
import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.backend.BackendTransport
import chat.inly.messenger.services.backend.DeviceDataEraser
import chat.inly.messenger.services.backend.DeviceIdentity
import chat.inly.messenger.services.backend.HttpBackendClient
import chat.inly.messenger.services.backend.KeystoreDeviceKey
import chat.inly.messenger.services.backend.OkHttpBackendTransport
import chat.inly.messenger.services.backend.StoredDeviceDataEraser
import chat.inly.messenger.services.backup.AndroidBackup
import chat.inly.messenger.services.backup.BackupKeyStore
import chat.inly.messenger.services.backup.androidBackupOf
import chat.inly.messenger.services.call.CallGraph
import chat.inly.messenger.services.call.CallJournal
import chat.inly.messenger.services.call.CallLauncher
import chat.inly.messenger.services.call.CallService
import chat.inly.messenger.services.call.LiveCallEngine
import chat.inly.messenger.services.call.StoredCallJournal
import chat.inly.messenger.services.channels.ChannelKeyChannel
import chat.inly.messenger.services.communication.AndroidAvatarEncoder
import chat.inly.messenger.services.communication.AvatarService
import chat.inly.messenger.services.communication.BackendAvatarService
import chat.inly.messenger.services.communication.BackendCommunicationService
import chat.inly.messenger.services.communication.CommunicationBackend
import chat.inly.messenger.services.communication.CommunicationPreferences
import chat.inly.messenger.services.communication.CommunicationService
import chat.inly.messenger.services.communication.CommunicationSettings
import chat.inly.messenger.services.communication.FileAvatarFiles
import chat.inly.messenger.services.communication.HttpAvatarBackend
import chat.inly.messenger.services.communication.HttpCommunicationBackend
import chat.inly.messenger.services.communication.IncomingLinks
import chat.inly.messenger.services.communication.InstallReferrerInvite
import chat.inly.messenger.services.communication.InterfaceLanguage
import chat.inly.messenger.services.communication.MemoryIncomingLinks
import chat.inly.messenger.services.communication.StoredCommunicationPreferences
import chat.inly.messenger.services.communication.StoredCommunicationSettings
import chat.inly.messenger.services.config.DataStoreConfigCache
import chat.inly.messenger.services.config.ServerDirectory
import chat.inly.messenger.services.devices.ContactNames
import chat.inly.messenger.services.devices.HistoryTransferService
import chat.inly.messenger.services.devices.LinkedDevicesService
import chat.inly.messenger.services.devices.PhotosPackage
import chat.inly.messenger.services.groupcall.GroupCallKeyChannel
import chat.inly.messenger.services.groupcall.GroupCallManager
import chat.inly.messenger.services.groupcall.HttpGroupCallsBackend
import chat.inly.messenger.services.lock.AppLock
import chat.inly.messenger.services.lock.LocalAppLock
import chat.inly.messenger.services.lock.PreferencesAppLockStore
import chat.inly.messenger.services.maps.MapTiles
import chat.inly.messenger.services.messages.ChatServices
import chat.inly.messenger.services.messages.DeviceChannelEvent
import chat.inly.messenger.services.messages.HttpMessagePrivacy
import chat.inly.messenger.services.messages.MessagePrivacyService
import chat.inly.messenger.services.messages.MessagesGraph
import chat.inly.messenger.services.onboarding.OnboardingService
import chat.inly.messenger.services.onboarding.StoredOnboardingService
import chat.inly.messenger.services.push.AndroidPushSystem
import chat.inly.messenger.services.push.BackendPushTaps
import chat.inly.messenger.services.push.PushService
import chat.inly.messenger.services.push.PushTaps
import chat.inly.messenger.services.push.StoredPushService
import chat.inly.messenger.services.recovery.AutoRestore
import chat.inly.messenger.services.recovery.BlockStoreVault
import chat.inly.messenger.services.recovery.HttpRecoveryService
import chat.inly.messenger.services.recovery.RecoveryService
import chat.inly.messenger.services.recovery.autoRestoreOf
import chat.inly.messenger.services.settings.AppSettings
import chat.inly.messenger.services.settings.AppearanceSettings
import chat.inly.messenger.services.settings.DataStoreAppSettings
import chat.inly.messenger.services.settings.StoredAppearanceSettings
import chat.inly.messenger.services.stickers.HttpStickerBackend
import chat.inly.messenger.services.stickers.StickerService
import chat.inly.messenger.services.stickers.StickerStore
import chat.inly.messenger.services.storage.DataStoreFactory
import chat.inly.messenger.services.storage.KeystoreSecureStore
import chat.inly.messenger.services.storage.SecureStore
import chat.inly.messenger.services.stub.stubBackendTransport
import chat.inly.messenger.services.text.AndroidStringProvider
import chat.inly.messenger.services.text.StringProvider
import chat.inly.messenger.services.transfer.HttpTransferService
import chat.inly.messenger.services.transfer.TransferService
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection

/**
 * Граф сервисов — единственный публичный сборщик модуля.
 *
 * @param context любой контекст; граф берёт из него контекст приложения.
 * @param config настройки графа.
 */
public class ServicesGraph(context: Context, private val config: ServicesConfig) {
    /** Контекст приложения: живёт столько же, сколько граф. */
    internal val appContext: Context = context.applicationContext

    /** Системная служба звука. */
    private val audioManager: AudioManager = appContext.getSystemService(AudioManager::class.java)

    /** Звуковые устройства телефона. */
    public val audioRouting: AudioRouting = AndroidAudioRouting(audioManager)

    /** Выбор устройства связи. */
    public val communicationDevices: CommunicationDeviceController =
        AndroidCommunicationDeviceController(appContext, audioManager)

    /** Хранилище настроек: один экземпляр на файл; читает и пишет на диспетчере ввода-вывода. */
    internal val settingsStore: DataStore<Preferences> =
        DataStoreFactory.settings(appContext, config.scope + config.dispatchers.io)

    /** Секретное хранилище: идентичность устройства и токен сервера. */
    internal val secureStore: SecureStore = KeystoreSecureStore(appContext)

    /**
     * Адреса сервера из подписанного `/v1/config` (C-0010): кэш, перебор по `priority`, переключение при сетевом сбое;
     * обновление при старте и раз в 6 ч. Обновление запускается в init после объявления транспорта.
     */
    private val serverDirectory: ServerDirectory = ServerDirectory(
        cache = DataStoreConfigCache(settingsStore),
        fetch = { url -> fetchConfig(url) },
        clock = config.wallClock,
        defaultUrl = config.backendUrl,
    )

    /** Настройки приложения: адрес разработчика или текущий из конфига. */
    public val settings: AppSettings = DataStoreAppSettings(settingsStore, serverDirectory.activeUrl)

    /** Онбординг: показ при первом запуске. */
    public val onboarding: OnboardingService =
        StoredOnboardingService(settingsStore, config.scope, config.dispatchers, config.launchOptions)

    /** Транспорт сервера: заглушка в режиме `STUB` отладочной сборки, иначе сеть. */
    private val backendTransport: BackendTransport =
        (
            if (config.mode == ServicesMode.STUB) {
                stubBackendTransport(config.launchOptions.isPresent(LaunchOption.STUB_CONTACT))
            } else {
                null
            }
            ) ?: OkHttpBackendTransport()

    // Обновление конфига стартует только после backendTransport: иначе fetchConfig ловит null (ERR-0014).
    init {
        config.scope.launch(config.dispatchers.io) { serverDirectory.keepFresh() }
    }

    /** Идентичность устройства: UUID, отпечаток, токен. */
    private val identity: DeviceIdentity = DeviceIdentity(secureStore, KeystoreDeviceKey(), config.dispatchers)

    /** Клиент сервера Inly; он же сервер пушей (PushBackend). */
    internal val httpBackend = HttpBackendClient(
        transport = backendTransport,
        identity = identity,
        baseUrl = { settings.backendUrl.first() },
        onNetworkFailure = serverDirectory::reportNetworkFailure,
    )

    /** Клиент сервера Inly. */
    public val backend: BackendClient = httpBackend

    /** Пуши: лист согласия, разрешение, токен FCM и профиль на сервере (Фаза 6). */
    public val push: PushService = StoredPushService(
        store = settingsStore,
        system = AndroidPushSystem(appContext),
        backend = httpBackend,
        wallClock = config.wallClock,
        scope = config.scope,
        dispatchers = config.dispatchers,
        launchOptions = config.launchOptions,
    )

    /** Переходы по ссылке приложения: место, куда вести корень. */
    public val pushTaps: PushTaps = BackendPushTaps()

    /** Маршруты «Общения» (блок D): приглашения, контакты, блоки — поверх того же клиента сервера. */
    private val communicationBackend: CommunicationBackend = HttpCommunicationBackend(httpBackend.gateway)

    /** Локальные данные «Общения»: имя, «Показывать моё имя», метки контактов. */
    public val communicationPrefs: CommunicationPreferences =
        StoredCommunicationPreferences(settingsStore, config.scope, config.dispatchers.io)

    /** Настройки звонков и сообщений (Настройки → «Звонки», «Сообщения»). */
    public val communicationSettings: CommunicationSettings =
        StoredCommunicationSettings(settingsStore, config.scope, config.dispatchers.io)

    /** Приватность сообщений («Прочитано», «Был в сети») на сервере. */
    public val messagePrivacy: MessagePrivacyService by lazy { HttpMessagePrivacy(httpBackend.gateway) }

    /** Фото профиля: своё и контактов; файлы лежат в папке приложения, вне резервных копий. */
    public val avatars: AvatarService = BackendAvatarService(
        backend = HttpAvatarBackend(httpBackend.gateway),
        files = FileAvatarFiles(File(appContext.filesDir, AVATARS_DIR), config.dispatchers.io),
        encoder = AndroidAvatarEncoder(),
        scope = config.scope,
        io = config.dispatchers.io,
    )

    /** Наборы стикеров (C-0072, ADR-079): базовый — assets `stickers/inly/`, загруженные — в папке приложения. */
    public val stickers: StickerStore by lazy {
        StickerService(
            base = { name -> runCatching { appContext.assets.open("$STICKERS_ASSETS/$name") }.getOrNull() },
            dir = File(appContext.filesDir, STICKERS_DIR),
            backend = HttpStickerBackend(httpBackend.gateway),
            scope = config.scope,
            io = config.dispatchers.io,
        )
    }

    /** Плитки карты (C-0118, ADR-106); папка создаётся при первом открытии карты. */
    public val mapTiles: MapTiles by lazy {
        MapTiles.of({ serverDirectory.current?.mapTiles }, appContext.cacheDir, config.dispatchers.io)
    }

    /** Код ссылки приглашения из интента, пока экран его не покажет. */
    public val incomingLinks: IncomingLinks = MemoryIncomingLinks()

    // Код приглашения из Play после установки (C-0044): тот же путь, что ссылка из интента.
    init {
        config.scope.launch(config.dispatchers.io) {
            InstallReferrerInvite(appContext, settingsStore, incomingLinks).deliverOnce()
        }
    }

    /** Контакты и приглашения. */
    public val communication: CommunicationService = BackendCommunicationService(
        backend = communicationBackend,
        preferences = communicationPrefs,
        interfaceLanguage = ::interfaceLanguage,
    )

    /** Журнал звонков с контактами (лента чата); объявлен до `chat`: тот собирается в `init` (ERR-0052). */
    internal val callJournal: CallJournal by lazy {
        StoredCallJournal(settingsStore, config.scope, config.dispatchers.io)
    }

    /** Ключи кадров групповых звонков (C-0071): между шифрованием сообщений и звонком; объявлен до `chat`. */
    internal val groupCallKeys: GroupCallKeyChannel = GroupCallKeyChannel()

    /** Ключи эпох каналов (C-0073): хранилище и раздача через шифрование сообщений; объявлен до `chat`. */
    internal val channelKeys: ChannelKeyChannel by lazy { ChannelKeyChannel(secureStore) }

    /** Чаты «Общения» (блок H): сообщения, вложения, голосовые; собираются при первом обращении. */
    public val chat: ChatServices by lazy { MessagesGraph(this, config).services }

    /** Групповые звонки (C-0071, ADR-078): LiveKit, ключи кадров — через шифрование сообщений группы. */
    public val groupCalls: GroupCallManager by lazy {
        chat // отправка ключей собирается вместе с сообщениями
        GroupCallManager(
            appContext,
            HttpGroupCallsBackend(httpBackend.gateway),
            groupCallKeys,
            config.scope,
            journal = callJournal,
        )
    }

    /** Связанные устройства (C-0040, ADR-055): привязка десктопа по QR, список, отвязка; метки — привязанным. */
    public val linkedDevices: LinkedDevicesService by lazy {
        LinkedDevicesService(
            httpBackend.gateway,
            { frame -> chat.messages.sendChannelFrame(frame) },
            secureStore
        ).also { service ->
            config.scope.launch {
                // Список при старте, затем метки — при каждой правке имён
                // (первое значение тоже: десктоп мог их пропустить).
                service.refresh()
                communicationPrefs.prefs.map { it.names }.distinctUntilChanged().collect { names ->
                    service.publishLabels(
                        names
                    )
                }
            }
            // Фото из книги (C-0043): новый снимок — привязанным (одинаковый снимок второй раз не шлётся).
            config.scope.launch {
                avatars.phoneBookPhotos.filterNotNull().distinctUntilChanged()
                    .collect { publishPhonePhotos() }
            }
        }
    }

    /** Одна отправка снимка фото за раз. */
    private val photosLock = Mutex()

    /**
     * Снимок фото из книги привязанным устройствам (C-0043, ADR-057): [to] — одному по его просьбе (всегда),
     * иначе всем, если снимок изменился с последней удачной рассылки (отпечаток — в [secureStore]).
     */
    private suspend fun publishPhonePhotos(to: String? = null): Unit = photosLock.withLock {
        val photos = avatars.phoneBookPhotos.value?.mapValues { it.value.jpeg } ?: return
        val digest = PhotosPackage.digest(photos)
        if (to == null && secureStore.get(PHOTOS_SENT) == digest) return
        if (linkedDevices.refresh() !is BackendResult.Success) return
        val devices = linkedDevices.devices.value
        if (devices.firstOrNull { it.current }?.primary != true) return
        var ok = true
        for (device in devices.filter { !it.primary && it.publicKey != null && (to == null || it.id == to) }) {
            ok = historyTransfer.sendPhotos(device, photos) && ok
        }
        if (to == null && ok) secureStore.set(PHOTOS_SENT, digest)
    }

    /** Перенос истории привязанному устройству (C-0042, ADR-056): пакет собирается во временной папке. */
    public val historyTransfer: HistoryTransferService by lazy {
        HistoryTransferService(
            gateway = httpBackend.gateway,
            messages = { chat.messages },
            tempDir = File(appContext.cacheDir, "history"),
            names = contactNames,
        )
    }

    /** Имена контактов и своё имя для переноса и копии (ERR-0091, ERR-0101): уже записанные не затираются. */
    private val contactNames: ContactNames by lazy {
        ContactNames(
            read = { communicationPrefs.prefs.value.names },
            apply = { names ->
                ContactNames.missing(communicationPrefs.prefs.value.labels, names).forEach { (id, name) ->
                    communicationPrefs.setLabel(id, name)
                }
            },
            readProfile = { communicationPrefs.prefs.value.displayName },
            applyProfile = { name ->
                if (communicationPrefs.prefs.value.displayName.isBlank()) communicationPrefs.setDisplayName(name)
            },
            readChannelKeys = { channelKeys.store.export() },
            applyChannelKeys = { keys -> channelKeys.store.import(keys) },
        )
    }

    /** Кадры звонков (1:1 отвечен на другом устройстве, групповые C-0071); `true` — кадр про звонок. */
    private fun onCallEvent(event: DeviceChannelEvent): Boolean {
        when (event) {
            is DeviceChannelEvent.CallAnsweredElsewhere -> {
                calls.answeredElsewhere(event.callId)
                groupCalls.onAnsweredElsewhere(event.callId)
            }
            is DeviceChannelEvent.GroupCall -> groupCalls.onCall(event.call)
            is DeviceChannelEvent.GroupCallEnded -> groupCalls.onEnded(event.groupId, event.callId)
            else -> return false
        }
        return true
    }

    /** Кадры учётной записи из канала телефона: устройство привязали или отвязали — новый список и метки. */
    internal fun onAccountEvent(event: DeviceChannelEvent) {
        if (onCallEvent(event)) return
        if (event == DeviceChannelEvent.ContactsChanged) {
            config.scope.launch { communication.refresh() }
            return
        }
        if (event is DeviceChannelEvent.LabelsSet) {
            // Метка, данная на десктопе (C-0042): применить; новые метки разошлются
            // привязанным сами (подписка на names).
            val (contactId, label) = linkedDevices.openLabel(event.iv, event.ct) ?: return
            communicationPrefs.setLabel(contactId, label.orEmpty())
            config.scope.launch { communication.refresh() }
            return
        }
        if (event is DeviceChannelEvent.HistoryRequest) {
            config.scope.launch {
                linkedDevices.refresh()
                val device = linkedDevices.devices.value
                    .firstOrNull { it.id == event.fromDeviceId && !it.primary } ?: return@launch
                historyTransfer.send(device)
            }
            return
        }
        if (event is DeviceChannelEvent.PhotosRequest) {
            // Десктоп ждёт снимок фото из книги (C-0043): книга могла ещё не прочитаться — подождать её.
            config.scope.launch {
                withTimeoutOrNull(PHOTOS_WAIT_MS) { avatars.phoneBookPhotos.filterNotNull().first() } ?: return@launch
                publishPhonePhotos(event.fromDeviceId)
            }
            return
        }
        if (event !is DeviceChannelEvent.DeviceLinked && event !is DeviceChannelEvent.DeviceUnlinked &&
            event !is DeviceChannelEvent.LabelsRequest
        ) {
            return
        }
        config.scope.launch {
            linkedDevices.refresh()
            linkedDevices.publishLabels(communicationPrefs.prefs.value.names)
        }
    }

    /** Строки и язык интерфейса для текстов модели. */
    private val strings: StringProvider = AndroidStringProvider(appContext)

    /** Тема оформления (раздел «Оформление» Настроек): перекрашивает приложение сразу. */
    public val appearance: AppearanceSettings =
        StoredAppearanceSettings(settingsStore, config.scope, config.dispatchers.io)

    /** Блокировка кодом-паролем и биометрией (C-0047, ADR-066): читается синхронно до первого кадра. */
    public val appLock: AppLock = LocalAppLock(
        store = PreferencesAppLockStore(appContext),
        io = config.dispatchers.io,
        wallClock = System::currentTimeMillis,
        monotonic = android.os.SystemClock::elapsedRealtime,
    )

    /** Резервная фраза (C-0050, ADR-069): включить, выключить, восстановить учётную запись на этом телефоне. */
    public val recovery: RecoveryService by lazy {
        HttpRecoveryService(
            gateway = httpBackend.gateway,
            anonymousPost = httpBackend.anonymousPost,
            identity = identity,
            backupKeys = backupKeys,
            afterEnable = { backup.onPhraseChanged() },
            afterRecovery = {
                chat.recheckKeys()
                // Лента сразу: перед ней ключи E2E уходят на сервер — иначе собеседники не могут писать (E2E_ONLY).
                chat.messages.sync()
                push.resync()
                // Группы новой учётной записи (C-0066).
                chat.groups?.refresh()
                // Переписка из копии в облаке (C-0065): нужен доступ к Drive без окна — иначе ключ фразы ждёт экран.
                config.scope.launch { backup.restore() }
                config.scope.launch { autoRestore.ensure() }
            },
        )
    }

    /** Автоматический возврат аккаунта на новом телефоне (C-0125, ADR-114). */
    public val autoRestore: AutoRestore by lazy {
        autoRestoreOf(httpBackend.gateway, BlockStoreVault(appContext), secureStore, identity)
    }

    /** Ключ копии переписки и его обёртка ключом фразы (C-0065, ADR-070). */
    public val backupKeys: BackupKeyStore by lazy { BackupKeyStore(secureStore) }

    /** Копия переписки в скрытой папке Google Drive пользователя (C-0065, ADR-070 § «Пересмотр»). */
    public val backup: AndroidBackup by lazy {
        androidBackupOf(appContext, secureStore, backupKeys, identity, contactNames) { chat.messages }
    }

    /** Приложение ушло в фон: копия переписки, если прошлой больше суток (не держит экран). */
    public fun backupInBackground() {
        config.scope.launch { backup.onBackground() }
    }

    /** Перенос учётной записи и переписки на новый телефон по QR (C-0065, ADR-070). */
    public val transfer: TransferService by lazy {
        HttpTransferService(
            gateway = httpBackend.gateway,
            anonymousPost = httpBackend.anonymousPost,
            anonymousGet = httpBackend.anonymousGet,
            identity = identity,
            history = historyTransfer,
            afterReceive = {
                chat.recheckKeys()
                chat.messages.sync()
                push.resync()
                // Группы новой учётной записи (C-0066).
                chat.groups?.refresh()
                config.scope.launch { autoRestore.ensure() }
            },
            // Новый телефон пишет копию под тем же device_id — этот больше не пишет (фраза без обёртки → NoPhrase).
            afterSend = {
                backupKeys.dropPhraseWrap()
                autoRestore.forget()
            },
        )
    }

    /** «Удалить мои данные»; после переноса — стирание только телефона. */
    public val dataEraser: DeviceDataEraser =
        StoredDeviceDataEraser(backend, settingsStore, avatars, chat.messages, autoRestore::forget) {
            identity.forget()
            // Как после установки (ERR-0092): система стирает всё приложение, ключи Keystore тоже, и закрывает его.
            appContext.getSystemService(ActivityManager::class.java)?.clearApplicationUserData()
        }

    /**
     * Звук разговора на одном маршруте: через него идёт звук звонка. Создаётся при первом разговоре; само создание
     * звук не трогает.
     */
    internal val liveAudio: AudioPipeline by lazy {
        LiveAudioPipeline(
            router = LiveAudioRouter(audioRouting, communicationDevices),
            focus = AndroidAudioFocusController(audioManager),
            devices = AndroidAudioDeviceMonitor(audioManager),
            scope = config.scope,
            dispatchers = config.dispatchers,
        )
    }

    /** Сборка звонков (блок E): реле, движок, начало звонка; создаётся при первом обращении. */
    private val callGraph: CallGraph by lazy { CallGraph(this, config, strings, ::microphoneGranted) }

    /** Движок звонков (блок E). */
    internal val callEngine: LiveCallEngine get() = callGraph.engine

    /** Звонки: исходящие, входящие, ответ по ссылке. */
    public val calls: CallService by lazy { callGraph.engine }

    /** Начало звонков из экранов «Общения»: контакт, «Позвонить по ссылке», «Отклонить» ссылку. */
    public val callLauncher: CallLauncher by lazy { callGraph.launcher }

    /** Код языка интерфейса для звонков и приглашений: двухбуквенный из списка переводчика, иначе английский. */
    public fun interfaceLanguage(): String = InterfaceLanguage.code(appContext.resources.configuration.locales[0])

    /** Разрешение на микрофон выдано; запрашивает его экран разговора. */
    private fun microphoneGranted(): Boolean =
        appContext.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    /** Постоянные значения графа. */
    private companion object {
        /** Папка фото профиля в папке файлов приложения. */
        const val AVATARS_DIR = "avatars"

        /** Загруженные наборы стикеров и недавние (C-0072). */
        const val STICKERS_DIR = "stickers"

        /** Базовый набор стикеров в assets (собирает gradle из design/stickers/inly). */
        const val STICKERS_ASSETS = "stickers/inly"

        /** Отпечаток последнего разосланного снимка фото из книги (C-0043). */
        const val PHOTOS_SENT = "inly.photos_sent"

        /** Сколько ждать чтения книги на просьбу десктопа, мс. */
        const val PHOTOS_WAIT_MS = 30_000L
    }

    /** `GET <адрес>/v1/config` без токена: тело удачного ответа или `null` (сеть, отказ). */
    private suspend fun fetchConfig(url: String): String? =
        try {
            backendTransport
                .execute(BackendRequest(method = "GET", url = "${url.trimEnd('/')}/${BackendEndpoint.CONFIG}"))
                .takeIf { it.status == HttpURLConnection.HTTP_OK }?.body
        } catch (_: IOException) {
            null
        }
}
