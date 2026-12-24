/*
 * MessagesGraph.kt
 * Inly Android · Services · Сообщения
 *
 * Что делает: один раз собирает сообщения «Общения» — историю, папку вложений, маршруты, канал устройства,
 * подготовку вложений, запись и проигрывание голосовых — и отдаёт наружу только интерфейсы (ChatServices).
 * Зачем: ServicesGraph остаётся в пределах detekt; реализации в модуле `internal` (ADR-A10).
 * Связи: создаёт ServicesGraph (лениво, при первом обращении к чатам) и читает его внутренние части; аналог на iOS —
 * сборка сообщений в AppContainer.
 */

package chat.inly.messenger.services.messages

import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.room.Room
import chat.inly.messenger.models.groups.GroupChat
import chat.inly.messenger.models.messages.MessagesTuning
import chat.inly.messenger.services.ServicesConfig
import chat.inly.messenger.services.ServicesGraph
import chat.inly.messenger.services.ServicesMode
import chat.inly.messenger.services.backend.BackendEndpoint
import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.channels.ChannelPostStore
import chat.inly.messenger.services.channels.ChannelService
import chat.inly.messenger.services.channels.DirChannelFiles
import chat.inly.messenger.services.channels.HttpChannelsBackend
import chat.inly.messenger.services.e2e.E2eWiring
import chat.inly.messenger.services.groups.FileGroupSnapshot
import chat.inly.messenger.services.groups.GroupDirectory
import chat.inly.messenger.services.groups.HttpGroupsBackend
import chat.inly.messenger.services.linkpreview.HttpLinkPreviewLoader
import chat.inly.messenger.services.linkpreview.LinkPreviewDrafts
import chat.inly.messenger.services.location.AndroidLocationSource
import chat.inly.messenger.services.location.FileLiveJournal
import chat.inly.messenger.services.location.LiveAudience
import chat.inly.messenger.services.location.LiveLocationController
import chat.inly.messenger.services.messages.history.HistoryDatabase
import chat.inly.messenger.services.messages.history.RoomHistoryStorage
import chat.inly.messenger.services.messages.videonote.AndroidVideoNoteRecorder
import chat.inly.messenger.services.messages.voice.AndroidVoicePlayer
import chat.inly.messenger.services.messages.voice.AndroidVoiceRecorder
import chat.inly.messenger.services.sos.DataStoreSosStore
import chat.inly.messenger.services.sos.SosController
import chat.inly.messenger.services.sos.SosMessages
import chat.inly.messenger.services.stub.stubDeviceChannelTransport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import java.io.File

/**
 * Граф сообщений.
 *
 * @property graph граф сервисов: от него берутся контекст, шлюз, настройки, кошелёк и контакты.
 * @property config настройки графа: области, диспетчеры, часы и режим.
 */
internal class MessagesGraph(private val graph: ServicesGraph, private val config: ServicesConfig) {
    /** Сквозное шифрование (C-0049, ADR-059): ключи в защищённом хранилище, шифрует отправку и ленту. */
    private val e2e: E2eWiring by lazy {
        E2eWiring.of(graph.secureStore, graph.httpBackend.gateway, config.wallClock::nowEpochSeconds, config.scope)
    }

    /** Группы (C-0051): каталог групп и участников, снимок — в папке приложения. */
    internal val groups: GroupDirectory by lazy {
        GroupDirectory(
            backend = HttpGroupsBackend(graph.httpBackend.gateway),
            engine = e2e.engine,
            snapshot = FileGroupSnapshot(File(graph.appContext.filesDir, GROUPS_FILE)),
        ).apply { onMembershipChanged = { id -> graph.groupCalls.forgetActive(id) } }
    }

    /** Каналы (C-0073, ADR-080): лента постов, шифр ключом эпохи, раздача ключей автором. */
    internal val channels: ChannelService by lazy {
        ChannelService(
            backend = HttpChannelsBackend(graph.httpBackend.gateway),
            groups = groups,
            keys = graph.channelKeys,
            store = ChannelPostStore(
                DirChannelFiles(File(graph.appContext.filesDir, CHANNELS_DIR)),
                config.dispatchers.io,
            ),
            attachmentKeys = e2e.keys,
            myName = { graph.communicationPrefs.prefs.value.trimmedName },
            scope = config.scope,
            attachments = e2e.sealed(HttpAttachmentsBackend(graph.httpBackend.gateway)),
            mediaDir = File(graph.appContext.filesDir, CHANNEL_MEDIA_DIR),
        )
    }

    /** Последовательная область: канал устройства. */
    private val serial: CoroutineScope = config.scope + config.dispatchers.default.limitedParallelism(1)

    /** Папка файлов вложений в папке приложения: из резервных копий исключена. */
    private val files: AttachmentFiles = FileAttachmentFiles(File(graph.appContext.filesDir, ATTACHMENTS_DIR))

    /** Локальные данные чатов: черновики, закрепы, автозагрузка. */
    private val preferences: ChatPreferences =
        StoredChatPreferences(graph.settingsStore, config.scope, config.dispatchers.io)

    /** Сервисы чатов; сообщения собираются при первом обращении к ним. */
    val services: ChatServices by lazy {
        val preparer = AndroidAttachmentPreparer(
            context = graph.appContext,
            files = files,
            maxBytes = { MessagesTuning.FALLBACK_ATTACHMENT_MAX_BYTES },
            io = config.dispatchers.io,
            transcoder = Media3VideoTranscoder(graph.appContext, config.dispatchers.main, config.dispatchers.io),
        )
        val (messages, parts) = messages()
        // Точки телефона: геопозиция в чате и SOS.
        val source = AndroidLocationSource(graph.appContext)
        val live = LiveLocationController(
            parts = parts,
            sender = messages,
            source = source,
            journal = FileLiveJournal(File(graph.appContext.filesDir, LIVE_FILE)),
            audience = audience(),
            scope = config.scope,
        )
        ChatServices(
            messages = messages,
            preferences = preferences,
            preparer = preparer,
            recorder = AndroidVoiceRecorder(graph.appContext, config.scope, config.clock),
            player = AndroidVoicePlayer(graph.appContext, config.scope + config.dispatchers.main),
            calls = graph.callJournal,
            recheckKeys = { e2e.engine.recheck() },
            groups = groups,
            linkPreviews = LinkPreviewDrafts(HttpLinkPreviewLoader(), preparer, preferences, files::remove),
            videoNotes = AndroidVideoNoteRecorder(graph.appContext, config.scope, config.clock),
            channels = channels,
            location = live,
            sos = sos(messages, parts, live),
        )
    }

    /** SOS близким (C-0117): отдельные сообщения выбранным контактам, точка — тем же путём, что из чата. */
    private fun sos(messages: MessagesService, parts: MessagesParts, live: LiveLocationController): SosController =
        SosController(
            messages = SosMessages(
                chats = parts.store.chats,
                send = { id, text, mark -> messages.sendSos(text, id, mark) },
                sendPlace = { id, text, fix, onQueued ->
                    messages.sendLocation(text, id, LiveLocationController.point(fix), onQueued)
                },
                startLive = { id, text, fix, onQueued ->
                    live.start(id, text, fix, SosController.LIVE_SECONDS, onQueued)
                },
                stopLive = live::stop,
                retry = messages::retry,
                remove = messages::deleteForMe,
            ),
            store = DataStoreSosStore(graph.settingsStore),
            source = live.source,
            allowed = graph.communication.state.map { known ->
                // Список ещё не загружен: это не повод терять выбранных.
                known.contacts.filterNot { it.blocked || it.deleted }.map { it.id }.toSet().takeIf { known.isLoaded }
            },
            scope = config.scope,
            now = config.wallClock::nowEpochSeconds,
        )

    /** Кому можно передавать геопозицию: контакт есть и не заблокирован, в группе я состою (C-0118). */
    private fun audience(): Flow<LiveAudience> =
        combine(graph.communication.state, groups.groups) { contacts, entries ->
            LiveAudience(
                allows = { key ->
                    if (GroupChat.isGroup(key)) {
                        entries.any { it.group.chatKey == key && !it.group.isChannel }
                    } else {
                        // Список ещё не загружен: это не повод обрывать передачу.
                        !contacts.isLoaded || contacts.contacts.any { it.id == key && !it.blocked && !it.deleted }
                    }
                },
                members = { key ->
                    entries.firstOrNull { it.group.chatKey == key }?.members
                        ?.filterNot { it.me }?.map { it.memberId }?.toSet()
                },
            )
        }

    /** Сообщения над историей, маршрутами и каналом; части нужны и геопозиции. */
    private fun messages(): Pair<MessagesService, MessagesParts> {
        // База истории: построчное хранение вместо одного JSON (ADR-045); главный поток запросов не касается.
        val database = Room.databaseBuilder(graph.appContext, HistoryDatabase::class.java, HISTORY_DATABASE)
            .build()
        // Прежний файл истории: читается один раз — при переезде в Room.
        val legacyFile = File(graph.appContext.filesDir, HISTORY_FILE)
        // Чтение и переименование прежнего файла: время в имени копии — те же часы графа.
        val legacy = FileHistoryFile(legacyFile, config.wallClock::nowEpochSeconds)
        // История: Room, а прежний JSON переносится при первом открытии и остаётся рядом копией.
        val store = MessagesStore(
            history = RoomHistoryStorage(
                database = database,
                legacy = legacy,
                now = config.wallClock::nowEpochSeconds,
            ),
            files = files,
            scope = config.scope,
            io = config.dispatchers.io,
        )
        // Смена таймера исчезающих группы — строка в ленте группы (C-0068).
        groups.onTimerChanged = { change -> store.noteGroupTimer(change, config.wallClock.nowEpochSeconds()) }
        val parts = MessagesParts(
            store = store,
            backend = e2e.sealed(
                HttpMessagesBackend(graph.httpBackend.gateway, config.wallClock),
                groups = groups,
                myName = { graph.communicationPrefs.prefs.value.trimmedName },
                callKeys = graph.groupCallKeys,
                channelKeys = graph.channelKeys,
            ),
            attachments = e2e.sealed(HttpAttachmentsBackend(graph.httpBackend.gateway)),
            prefs = preferences,
            env = environment(),
            wallClock = config.wallClock,
        )
        val service = BackendMessagesService.of(
            parts = parts,
            scope = config.scope,
            files = files,
            channel = DeviceChannel(
                transport = (if (config.mode == ServicesMode.STUB) stubDeviceChannelTransport() else null)
                    ?: OkHttpDeviceChannelTransport(OkHttpDeviceChannelTransport.newClient()),
                ticket = ::ticket,
                scope = serial,
            ),
            decoder = AndroidVoiceDecoder(config.dispatchers.io),
        )
        return service to parts
    }

    /** Окружение сервиса: свой язык, контакты, сеть и флаги сервера. */
    private fun environment(): MessagesEnvironment = MessagesEnvironment(
        myLanguage = graph::interfaceLanguage,
        // Чат группы — не контакт: список контактов из-за него не перечитывается (C-0051).
        knowsContact = { id -> GroupChat.isGroup(id) || graph.communication.state.value.contacts.any { it.id == id } },
        onUnknownSender = { config.scope.launch { graph.communication.refresh() } },
        onProfile = { _, _ -> config.scope.launch { graph.communication.refresh() } },
        isUnmetered = ::unmetered,
        isAvailable = { true },
        onAccount = graph::onAccountEvent,
        onKeysChanged = e2e::keysChanged,
        onGroupChanged = { id -> config.scope.launch { groups.refresh(id) } },
        groupTimer = groups::timer,
        onConnected = { id ->
            channels.onConnected()
            // Групповой звонок может быть свёрнут или идти поверх другого чата.
            val live = graph.groupCalls.state.value.takeIf { it.busy }?.call?.groupId
            // Плашка нужна только открытой группе.
            val opened = id?.takeIf { groups.groups.value.any { it.group.id == id && !it.group.isChannel } }
            listOfNotNull(live, opened).distinct().forEach { group ->
                config.scope.launch { graph.groupCalls.refreshActive(group) }
            }
        },
        onChannelPost = { id -> channels.onPostChanged(id) },
        onChannelKeyNeeded = { id -> channels.onKeyNeeded(id) },
    )

    /** Билет канала: адрес сервера и токен устройства; `null` — токен получить не удалось. */
    private suspend fun ticket(): DeviceChannelTicket? =
        when (val token = graph.httpBackend.relayToken()) {
            is BackendResult.Failure -> null
            is BackendResult.Success ->
                DeviceChannelTicket.of(graph.settings.backendUrl.first(), token.value, BackendEndpoint.DEVICE_CHANNEL)
        }

    /** Сеть без счётчика трафика (Wi‑Fi): от неё зависит автозагрузка видео и документов. */
    private fun unmetered(): Boolean {
        // Состояние активной сети.
        val manager = graph.appContext.getSystemService(ConnectivityManager::class.java)
        val capabilities = manager.getNetworkCapabilities(manager.activeNetwork)
        return capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) == true
    }

    /** Значения графа. */
    private companion object {
        /** Папка файлов вложений. */
        const val ATTACHMENTS_DIR = "attachments"

        /** Файл истории чатов (папка приложения, вне резервных копий). */
        const val HISTORY_FILE = "messages/history.json"

        /** Папка лент каналов (C-0073): посты зашифрованы, как пришли. */
        const val CHANNELS_DIR = "channels"

        /** Папка расшифрованных вложений постов каналов (резервная копия системы выключена — allowBackup=false). */
        const val CHANNEL_MEDIA_DIR = "channel_media"

        /** Снимок групп (C-0051). */
        const val GROUPS_FILE = "groups.json"

        /** Журнал трансляций геопозиции без координат (C-0118). */
        const val LIVE_FILE = "live_locations.json"

        /** База истории чатов: имя файла Room в папке баз приложения. */
        const val HISTORY_DATABASE = "messages-history.db"
    }
}
