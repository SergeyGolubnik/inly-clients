//
//  AppContainer.swift
//  Inly · Оболочка: контейнер зависимостей
//
//  Что делает: создаёт один раз все сервисы приложения (звонки, «Общение», сообщения, фото профиля, пуши, флаги
//  сервера) и связывает их через init и замыкания; раздаёт экранам через окружение SwiftUI; запускает побочные
//  эффекты старта (пуши, CallKit, звонки).
//  Зачем: синглтоны `.shared` заменены внедрением (ADR-0009, фаза 4). Режимы: `live` — приложение; `testHost` — хост
//  юнит-тестов (XCTest): не регистрирует устройство на сервере и не слушает пуши — хост
//  инертен (ERR-0025); `stubbedBackend` — DEBUG `-stubBackend` для UI-тестов: сервер без сети; `preview` — холсты
//  Xcode (`AppContainer.preview`, только DEBUG).
//  Inly без ИИ, биллинга и часов (ADR-024, ADR-025) и без сторонней аналитики (ADR-026): ассистента, перевода,
//  кошелька, очков, синхронизации с часами и Firebase в контейнере нет.
//  Связи: GlassesVoiceApp (`@State`), AppRootView и экраны (`@Environment`), все сервисы Services/, AppSettings,
//  SessionClientFactory, LogReporter, LaunchArgument; AppContainer+Preview (DEBUG).
//

import Foundation
import Observation
import StoreKit
import UIKit

/// Контейнер зависимостей приложения iPhone.
@MainActor
@Observable
final class AppContainer {
    /// Режим запуска контейнера.
    enum Mode: Equatable {
        /// Обычное приложение.
        case live
        /// Хост юнит-тестов: без сети, StoreKit и пушей.
        case testHost
        /// DEBUG `-stubBackend`: сервер без сети для UI-тестов.
        case stubbedBackend
        /// Холсты Xcode (DEBUG).
        case preview
    }

    /// Режим запуска.
    let mode: Mode
    /// Настройки приложения: адрес сервера, токен владельца, тема.
    let settings: AppSettings
    /// Блокировка кодом-паролем (C-0047, ADR-066).
    let appLock: AppLock
    /// Онбординг.
    let onboarding: OnboardingService
    /// «Сейчас играет» (машина, гарнитура).
    let nowPlaying: NowPlayingBridge
    /// «Экран не гаснет» во время звонка (один владелец флага, ERR-0016).
    let idleTimer: IdleTimerService
    /// Движок звонков «Общения»: свой звуковой конвейер, сервер — только по действию пользователя.
    let calls: CallEngine
    /// «Общение»: контакты, недавние, блоки; метки и имя — в его `store`.
    let communication: CommunicationService
    /// Фото профиля: своё и контактов.
    let avatars: AvatarStore
    /// Наборы стикеров (C-0072, ADR-079): вшитый базовый, загруженные с сервера, недавние.
    let stickers: StickerStore
    /// Сообщения «Общения»: история на телефоне, лента, канал устройства.
    let messages: MessagesService
    /// Напоминания календаря групп (C-0115).
    let calendarNotifications: CalendarNotifications
    /// Трансляции геопозиции этого iPhone (C-0118, ADR-105).
    let live: LiveLocationController
    /// SOS близким (C-0117, ADR-108).
    let sos: SosService
    /// Каналы (C-0073, ADR-080): посты ключом эпохи, раздача ключей автором; nil — не живое приложение.
    private(set) var channels: ChannelService?
    /// Связанные устройства (C-0040, ADR-055): компьютер по QR, список, отвязка; метки — привязанным.
    let linkedDevices: LinkedDevicesService
    /// Снимок фото из книги привязанным (C-0043).
    let phonePhotos: PhonePhotosPublisher
    /// Миниатюры фото и видео в пузырях.
    let thumbnails: AttachmentThumbnails
    /// Проигрыватель голосовых.
    let voicePlayer = VoicePlayer()
    /// Сеть: Wi‑Fi или сотовая — автозагрузка вложений.
    let networkPath = NetworkPath()
    /// Правило CallKit: флаг сборки, сервер, магазин.
    let callPolicy: CallKitPolicy
    /// Мост к CallKit (nil — сборка без CallKit, превью и тесты).
    let callKit: CallKitBridge?
    /// VoIP-пуши входящих звонков (PushKit).
    let voip: VoIPPushService
    /// Групповые звонки (C-0071): менеджер LiveKit — `groupCalls.manager`, звон и системный звонок — сам `groupCalls`.
    let groupCalls: GroupCallRinger
    /// Пуш-уведомления: согласие, токен APNs, профиль на сервере, касания (26.09, ADR-0018).
    let push: PushService
    /// Делегат центра уведомлений: баннер сообщения, касание, ответ из уведомления.
    let notices: PushNotificationDelegate
    /// Возможности сервера из подписанного `GET /v1/config` (звонки, чат, вложения, видео).
    let features: ServerFeatures
    /// Переходы по приложению не из экранов: вкладка, «Настройки» (касание пуша).
    let navigation: AppNavigation
    /// Записи Inly в «Контактах» телефона (C-0018, ADR-042).
    let phoneContacts = PhoneContactsStore()
    /// Маршрутизатор команд старта/остановки.
    let router: AppCommandRouter
    /// Фабрика клиентов сервера.
    private let clients: any SessionClientMaking
    /// Резервная фраза (C-0050): включить, выключить, восстановить учётную запись на этом телефоне.
    let recovery: RecoveryService
    /// Автоматический возврат аккаунта на новом телефоне (C-0125, ADR-114).
    let autoRestore: AutoRestore
    /// Копия переписки в iCloud (C-0065, ADR-070).
    let chatBackup: ChatBackup
    /// Перенос на новый телефон по QR (C-0065).
    let transfer: TransferService

    /// Собирает граф зависимостей (побочных эффектов нет — они в `launch()`).
    init(mode: Mode, settings: AppSettings, defaults: UserDefaults, clients: any SessionClientMaking,
         microphone: any MicrophonePermissionProviding) {
        self.mode = mode
        self.settings = settings
        self.clients = clients
        #if DEBUG
        // Превью и хост тестов не трогают Keychain.
        appLock = mode == .live || mode == .stubbedBackend
            ? AppLock(defaults: defaults) : AppLock(defaults: defaults, secureStore: InMemorySecureStore())
        #else
        appLock = AppLock(defaults: defaults)
        #endif
        let onboarding = OnboardingService(defaults: defaults)
        self.onboarding = onboarding
        nowPlaying = NowPlayingBridge()
        idleTimer = mode == .preview ? IdleTimerService(apply: { _ in }) : IdleTimerService()
        // Есть ли устройство (сеть, пуши, звонки): не в тестах и не в превью.
        let hasDevice = mode == .live || mode == .stubbedBackend
        // Пуш-уведомления (26.09, ADR-0018): профиль уходит только настоящему серверу.
        let push = PushService(defaults: defaults, backend: mode == .live ? { [clients] in clients.makeBackendClient() } : { nil },
                               system: .live)
        // Вкладка при запуске: новая установка — «Общение», прежняя — последняя своя (превью — без запоминания).
        let navigation = AppNavigation(defaults: mode == .preview ? nil : defaults, isExistingInstall: onboarding.isExistingInstall)
        push.onLink = { [weak navigation] link in navigation?.open(link) }
        self.push = push
        self.navigation = navigation
        // Делегат уведомлений: касание — чат контакта, ответ из уведомления — отправка.
        notices = PushNotificationDelegate()
        // Контакты «Общения»: метки, имя, громкость звонка — общие для звонка и вкладки.
        let contactsStore = ContactsStore(defaults: defaults)
        // Звук звонка — только WebRTC (ADR-015, C-0029); без видео в сборке звука звонка нет (H-0031).
        #if VIDEO_CALLS
        let callAudio: any CallAudio = WebRTCCallAudio()
        #else
        let callAudio: any CallAudio = NoCallAudio()
        #endif
        calls = CallEngine(backend: BackendCallService(client: { [clients] in clients.makeBackendClient() }), audio: callAudio,
                           microphone: microphone)
        // Видео звонка (план 2026-10-17-video-calls): флаг сервера и WebRTC в сборке (`VIDEO_CALLS_ENABLED`).
        #if VIDEO_CALLS
        calls.makeVideo = { context in
            // Видеосессия звонка: голос и видео только WebRTC (C-0029).
            VideoCallSession(context: context)
        }
        #endif
        // Сервер «Общения»; DEBUG `-stubBackend` — без сети, пустые списки (Ф6: звонки в заглушке включены, как на проде).
        var communicationBackend: any CommunicationBackendProviding = BackendCommunicationService(client: { [clients] in clients.makeBackendClient() })
        #if DEBUG
        if mode == .stubbedBackend { communicationBackend = StubCommunicationBackend() }
        #endif
        let communication = CommunicationService(backend: communicationBackend, store: contactsStore)
        self.communication = communication
        // Журнал звонков на iPhone (ADR-051): сервер историю не хранит.
        calls.onCallEnded = { [weak communication] call in communication?.record(call) }
        // Фото профиля: сервер (DEBUG `-stubBackend` — без сети), кэш контактов и своё фото — только на боевом.
        var avatarBackend: any AvatarBackendProviding = BackendAvatarService(client: { [clients] in clients.makeBackendClient() })
        #if DEBUG
        if mode == .stubbedBackend { avatarBackend = StubAvatarBackend() }
        #endif
        avatars = AvatarStore(backend: avatarBackend, cacheDirectory: mode == .live ? AvatarStore.defaultCacheDirectory() : nil,
                              myFileURL: mode == .live ? AvatarStore.defaultMyFileURL() : nil)
        // Стикеры (C-0072): загруженные наборы и недавние — Application Support/Stickers; без сервера в DEBUG-заглушке.
        let stickerDir = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask).first?
            .appendingPathComponent("Stickers", isDirectory: true) ?? FileManager.default.temporaryDirectory
        stickers = StickerStore(dir: stickerDir, backend: { [clients, mode] in
            mode == .live ? clients.makeBackendClient() : nil
        })
        // Возможности сервера: флаги из подписанного `GET /v1/config` (C-0010) — без кошелька (ADR-025).
        let features = ServerFeatures(client: { [clients] in clients.makeBackendClient() })
        self.features = features
        #if DEBUG
        // `-stubBackend`: сервера нет — звонки и сообщения включены, как на проде (UI-тесты, ERR-0011).
        if mode == .stubbedBackend {
            var stubbed = BackendFeatures()
            stubbed.callsAvailable = true
            stubbed.messagesAvailable = true
            features.apply(stubbed)
            features.isPinned = true
        }
        #endif
        // Ключи кадров групповых звонков ходят через шифрованные сообщения группы (C-0071).
        let groupCallKeys = GroupCallKeyChannel()
        // Ключи эпох каналов (C-0073) — тоже через шифрованные сообщения группы; хранятся в Keychain.
        let channelKeys = ChannelKeyChannel(store: ChannelKeyStore(secure: KeychainStore()))
        messages = AppContainer.makeMessages(mode: mode, clients: clients, communication: communication, callKeys: groupCallKeys,
                                             channelKeys: channelKeys)
        let reminders = ReminderStore(defaults: defaults)
        calendarNotifications = CalendarNotifications(store: reminders, messages: messages.store, groups: messages.groups)
        messages.groups?.onGroupRemoved = { [contactsStore] id in
            contactsStore.removedGroup(id)
            reminders.forget(chat: GroupChat.key(id))
        }
        live = LiveLocationController(messages: messages, source: SystemLocationSource(),
                                      journal: LiveJournal(url: mode == .live ? LiveJournal.defaultURL() : nil),
                                      audience: AppContainer.audience(communication, messages.groups))
        sos = SosService(messages: messages, live: live, source: SystemLocationSource(), defaults: defaults, allows: { [weak communication] id in
            guard let communication else { return false }
            // Список ещё не загружен: это не повод терять выбранных.
            return !communication.hasLoaded || communication.contact(id: id).map { !$0.blocked && !$0.deleted } ?? false
        })
        let backupKeys = BackupKeyStore()
        // Имена контактов для переноса и копии (ERR-0091): свои метки нового телефона не затираются.
        let contactNames = ContactNames(
            read: { [weak communication] in
                guard let store = communication?.store else { return [:] }
                return store.labels.merging(store.phoneNames) { _, phone in phone }
            },
            apply: { [weak communication] names in
                guard let store = communication?.store else { return }
                for (id, name) in ContactNames.missing(own: store.labels, incoming: names) { store.setLabel(name, for: id) }
            },
            readProfile: { [weak communication] in communication?.store.trimmedDisplayName ?? "" },
            applyProfile: { [weak communication] name in
                guard let store = communication?.store, store.trimmedDisplayName == nil else { return }
                store.displayName = name
            },
            readChannelKeys: { channelKeys.store.export() },
            applyChannelKeys: { keys in channelKeys.store.importKeys(keys) })
        let backupService = BackupService(keys: backupKeys, deviceID: { DeviceIdentity.shared.deviceId },
                                          store: { [weak messages] in messages?.store }, names: contactNames)
        let chatBackup = ChatBackup(service: backupService, keys: backupKeys, defaults: defaults)
        self.chatBackup = chatBackup
        recovery = RecoveryService(client: { [clients] in clients.makeBackendClient() },
                                   backupKeys: backupKeys,
                                   afterEnable: { [weak chatBackup] in await chatBackup?.onPhraseChanged() },
                                   afterRecovery: { [weak messages, weak push, weak communication, weak chatBackup] in
                                       messages?.recheckKeys?()
                                       // Лента сразу: перед ней ключи E2E уходят на сервер (E2E_ONLY).
                                       await messages?.sync()
                                       await push?.sync(force: true)
                                       await communication?.refresh()
                                       // Группы новой учётной записи: вкладка могла появиться ещё под прежней (C-0066).
                                       try? await messages?.groups?.refresh()
                                       // Переписка из копии в iCloud (C-0065) — экран показывает итог.
                                       Task { await chatBackup?.restore() }
                                   })
        let autoRestore = AutoRestore(backupKeys: backupKeys, deviceID: { DeviceIdentity.shared.deviceId },
                                      name: { [weak communication] in communication?.store.trimmedDisplayName ?? "" },
                                      send: { [clients] method, path, body in
                                          guard let backend = clients.makeBackendClient() else { throw RecoveryFailure.failed }
                                          return try await backend.callsRequest(method, path, body: body).status
                                      },
                                      enter: { [recovery] entropy in try await recovery.recover(entropy: entropy) })
        self.autoRestore = autoRestore
        transfer = TransferService(client: { [clients] in clients.makeBackendClient() },
                                   store: { [weak messages] in messages?.store },
                                   afterReceive: { [weak messages, weak push, weak communication] in
                                       messages?.recheckKeys?()
                                       await messages?.sync()
                                       await push?.sync(force: true)
                                       await communication?.refresh()
                                       // Группы новой учётной записи: вкладка могла появиться ещё под прежней (C-0066).
                                       try? await messages?.groups?.refresh()
                                       await autoRestore.ensure()
                                   },
                                   afterSend: { [weak chatBackup] in
                                       chatBackup?.stopAfterTransfer()
                                       autoRestore.forget()
                                   },
                                   names: contactNames)
        thumbnails = AttachmentThumbnails(files: messages.store.files)
        if mode == .live, let groups = messages.groups {
            let service = ChannelService(backend: HTTPChannelsBackend(client: { [clients] in clients.makeBackendClient() }),
                                         groups: groups, keys: channelKeys,
                                         store: ChannelPostStore(directory: ChannelPostStore.defaultDirectory()),
                                         secure: KeychainStore(),
                                         myName: { [weak communication] in communication?.store.trimmedDisplayName })
            service.attachments = MessagesChannelAttachments(messages.backend)
            service.mediaDirectory = ChannelService.defaultMediaDirectory()
            channels = service
            messages.onGroupChanged = { [weak groups, weak service] id in
                Task {
                    try? await groups?.refresh(id)
                    await service?.groupChanged(id)
                }
            }
            messages.onChannelPost = { [weak service] id in Task { await service?.postChanged(id) } }
            messages.onChannelKeyNeeded = { [weak service] id in Task { await service?.keyNeeded(id) } }
            ChannelPushRouter.handler = { [weak service] push in
                switch push.kind {
                case .post, .comment: await service?.postChanged(push.groupID)
                case .keyNeeded: await service?.keyNeeded(push.groupID)
                }
            }
        }
        let linkedDevices = LinkedDevicesService(client: { [clients] in clients.makeBackendClient() },
                                                 sendFrame: { [weak messages] frame in messages?.sendChannelFrame(frame) })
        self.linkedDevices = linkedDevices
        let phonePhotos = PhonePhotosPublisher(devices: linkedDevices, client: { [clients] in clients.makeBackendClient() }, defaults: defaults)
        self.phonePhotos = phonePhotos
        // Метки привязанным: при правке и когда устройство привязали; список — при отвязке.
        let names: () -> [String: String] = { [weak communication] in
            guard let store = communication?.store else { return [:] }
            return store.labels.merging(store.phoneNames) { _, phone in phone }
        }
        let previousLabelsChange = communication.store.onLabelsChange
        communication.store.onLabelsChange = { [weak linkedDevices] in
            previousLabelsChange?()
            linkedDevices?.publishLabels(names())
        }
        // Групповые звонки (C-0071): сервер, менеджер LiveKit, журнал; звон и CallKit — ниже, с мостом.
        let groupCallsBackend = BackendGroupCalls(client: { [clients] in clients.makeBackendClient() })
        let groupCallManager = GroupCallManager(backend: groupCallsBackend, keys: groupCallKeys)
        groupCallManager.onJournal = { [weak communication] call in communication?.record(call) }
        Self.wireGroupCalls(groupCallManager, messages: messages)
        weak var groupCalls: GroupCallRinger?
        messages.onAccount = { [weak linkedDevices, weak communication, weak messages, weak phonePhotos, clients, calls] event in
            switch event {
            case .deviceLinked, .deviceUnlinked, .labelsRequest:
                Task { @MainActor in
                    await linkedDevices?.refresh()
                    linkedDevices?.publishLabels(names())
                }
            case .callAnsweredElsewhere(let callID):
                calls.endAnsweredElsewhere(callID: callID)
                groupCalls?.manager.onAnsweredElsewhere(callID: callID)
            case .groupCall(let call):
                groupCalls?.manager.onCall(call)
            case .groupCallEnded(let groupID, let callID):
                groupCalls?.manager.onEnded(groupID: groupID, callID: callID)
            case .labelsSet(_, let iv, let ct):
                // Метка, данная на десктопе (C-0042): применить здесь и разослать привязанным.
                guard let (contactID, label) = linkedDevices?.openLabel(iv: iv, ct: ct) else { return }
                communication?.store.setLabel(label ?? "", for: contactID)
                linkedDevices?.publishLabels(names())
                Task { @MainActor in await communication?.refresh() }
            case .contactsChanged:
                Task { @MainActor in await communication?.refresh() }
            case .photosRequest(let deviceID):
                // Десктоп ждёт снимок фото из книги (C-0043).
                phonePhotos?.request(from: deviceID)
            case .historyRequest(let deviceID):
                // Десктоп просит историю (C-0042): пакет его открытым ключом.
                Task { @MainActor in
                    await linkedDevices?.refresh()
                    guard let device = linkedDevices?.linked.first(where: { $0.id == deviceID }), let key = device.publicKey,
                          let store = messages?.store, let client = clients.makeBackendClient() else { return }
                    let ok = await HistoryUploader.send(chats: store.archive.chats, files: store.files, deviceID: deviceID,
                                                        publicKey: key, client: client)
                    AppLog.shared.note(.talk, "история: пакет десктопу \(ok ? "загружен" : "не загрузился")")
                }
            default: break
            }
        }
        // Автозагрузка вложений: правило «Данных и хранилища» и сеть сейчас.
        messages.shouldAutoDownload = { [weak communication, networkPath] kind in
            communication?.store.autoDownloadRule(for: kind).allows(onWiFi: networkPath.onWiFi) ?? false
        }
        // Доступность чата и вложений — только из флагов сервера.
        messages.isAvailable = { [weak features] in features?.messagesAvailable ?? false }
        features.onRefresh = { [weak messages] in messages?.availabilityChanged() }
        router = AppCommandRouter(call: calls)
        // CallKit и VoIP-пуши (фаза 5): мост — только на устройстве и в сборке с CALLKIT_ENABLED.
        let callPolicy = CallKitPolicy(defaults: defaults)
        let callKit = CallKitPolicy.isBuilt && hasDevice ? CallKitBridge() : nil
        let voip = VoIPPushService()
        self.callPolicy = callPolicy
        self.callKit = callKit
        self.voip = voip
        AppContainer.wireCalls(calls, store: contactsStore, live: hasDevice)
        if let callKit { calls.attachSystemUI(callKit, enabled: { callPolicy.isEnabled }) }
        // Звон групповых звонков: VoIP-пуш группы → CallKit; исходящий и вход по баннеру — тоже системный звонок.
        // На симуляторе CallKit сам завершает исходящий через ~1 с (нет микрофона и аудиосессии звонка) — групповой
        // звонок там идёт без системного звонка, LiveKit ведёт звук сам.
        #if targetEnvironment(simulator)
        let groupCallKit: () -> CallKitBridge? = { nil }
        #else
        let groupCallKit: () -> CallKitBridge? = { [weak callKit] in callPolicy.isEnabled ? callKit : nil }
        #endif
        let ringer = GroupCallRinger(manager: groupCallManager, backend: groupCallsBackend, callKit: groupCallKit)
        ringer.onJournal = { [weak communication] call in communication?.record(call) }
        ringer.groupTitle = { [weak messages] id in messages?.groups?.groups.first { $0.id == id }?.group.title }
        callKit?.groupDelegate = ringer
        voip.onGroupIncoming = { [weak ringer] fields, completion in
            guard let ringer, let push = GroupCallIncomingPush.parse(fields) else { return false }
            ringer.incoming(push, completion: completion)
            return true
        }
        groupCalls = ringer
        self.groupCalls = ringer
        voip.onIncoming = { [calls] call, completion in calls.receiveVoIP(call, completion: completion) }
        voip.onToken = { [weak push] _ in Task { await push?.sync(force: true) } }
        // Токен VoIP — без согласия, как токен APNs (владелец 12.10, ERR-0204).
        push.voipToken = { [weak voip] in callPolicy.isEnabled ? voip?.token : nil }
        push.onCall = { [calls] callID in Task { await calls.receiveAlert(callID: callID) } }
        // Флаг CallKit с сервера: сменился — запомнить и обновить профиль пушей.
        features.onCallKit = { [weak push] allows in
            guard allows != callPolicy.serverAllows else { return }
            callPolicy.remember(serverAllows: allows)
            AppLog.shared.note(.talk, "звонки: сервер \(allows ? "включил" : "выключил") CallKit")
            Task { await push?.sync(force: true) }
        }
        // Уведомления: касание — чат контакта; ответ — отправка без открытия приложения.
        AppContainer.wireNotices(notices, messages: messages, navigation: navigation)
        nowPlaying.handler = router
    }

    /// Кому можно передавать геопозицию: контакт есть и не заблокирован, в группе я состою (C-0118).
    private static func audience(_ communication: CommunicationService, _ groups: GroupsService?) -> LiveAudience {
        LiveAudience(allows: { [weak communication, weak groups] key in
            if let id = GroupChat.groupID(key) { return groups?.find(id).map { !$0.group.isChannel } ?? false }
            guard let communication else { return false }
            // Список ещё не загружен: это не повод обрывать передачу.
            return !communication.hasLoaded || communication.contact(id: key).map { !$0.blocked && !$0.deleted } ?? false
        }, members: { [weak groups] key in
            GroupChat.groupID(key).flatMap { groups?.find($0) }.map { Set($0.members.filter { !$0.me }.map { $0.memberID.lowercased() }) }
        })
    }

    /// Сообщения (2.0-B, Ф9): история — файл только у живого приложения (тесты и превью — в памяти), канал
    /// устройства — только у живого приложения; `-stubBackend` — без сети. Удалённый контакт уносит свой чат.
    private static func makeMessages(mode: Mode, clients: any SessionClientMaking,
                                     communication: CommunicationService, callKeys: GroupCallKeyChannel,
                                     channelKeys: ChannelKeyChannel) -> MessagesService {
        // Сервер сообщений.
        var backend: any MessagesBackendProviding = BackendMessagesService(client: { [clients] in clients.makeBackendClient() })
        #if DEBUG
        if mode == .stubbedBackend { backend = StubMessagesBackend() }
        #endif
        let live = mode == .live
        // Сквозное шифрование (C-0049, ADR-059): ключи — в Keychain, шифрует отправку, ленту и файлы вложений.
        var e2e: E2eEngine?
        var groups: GroupsService?
        if live {
            let secure = KeychainStore()
            let engine = E2eEngine(store: E2eStore(secure: secure),
                                   backend: HTTPE2eKeysBackend(client: { [clients] in clients.makeBackendClient() }))
            // Группы (C-0051, ADR-071): каталог и снимок на диске; шифрование берёт из него получателей.
            let directory = GroupsService(backend: HTTPGroupsBackend(client: { [clients] in clients.makeBackendClient() }),
                                          engine: engine, fileURL: GroupsService.defaultFileURL())
            let sealed = SealedMessagesBackend(inner: backend, engine: engine, secure: secure)
            sealed.groups = directory
            sealed.callKeys = callKeys
            sealed.channelKeys = channelKeys
            sealed.myName = { [weak communication] in
                communication.map { $0.store.displayName.trimmingCharacters(in: .whitespaces) }.flatMap { $0.isEmpty ? nil : $0 }
            }
            backend = sealed
            e2e = engine
            groups = directory
        }
        // Канал устройства «печатает…», «в сети», «забери ленту».
        let channel = live ? DeviceChannel(transport: CallWebSocket(subprotocol: MessagesTuning.deviceProtocol),
                                           ticket: { [backend] in try await backend.channelTicket() }) : nil
        // Папка вложений: у демо — временная, чтобы фото и свои стикеры работали и без сервера (C-0126).
        let folder = live ? AttachmentFiles.defaultDirectory()
            : FileManager.default.temporaryDirectory.appendingPathComponent("demo-attachments")
        let store = MessagesStore(fileURL: live ? MessagesStore.defaultFileURL() : nil,
                                  files: folder.map(AttachmentFiles.init(directory:)))
        let messages = MessagesService(backend: backend, store: store, channel: channel)
        messages.onKeysChanged = { [weak e2e] contactID in e2e?.forgetDevices(contactID ?? E2eEngine.selfName) }
        messages.groups = groups
        // Исчезающие (C-0068): таймер группы — открытое поле группы, его смена — строка в ленте группы.
        messages.groupTimer = { [weak groups] id in groups?.timer(id) ?? 0 }
        groups?.onTimerChanged = { [weak store] change in store?.noteGroupTimer(change, now: Date()) }
        messages.onGroupChanged = { [weak groups] id in Task { try? await groups?.refresh(id) } }
        messages.recheckKeys = { [weak e2e] in e2e?.recheck() }
        messages.onProfile = { [weak communication] id, version in communication?.setAvatarVersion(version, for: id) }
        // Чат группы — не контакт: список контактов из-за него не перечитывается (C-0051).
        messages.knowsContact = { [weak communication] id in GroupChat.isGroup(id) || communication?.contact(id: id) != nil }
        messages.onPinned = { [weak communication] contactID, messageID, pinned in
            communication?.store.applyServerPin(messageID: messageID, contactID: contactID, pinned: pinned)
        }
        messages.onUnknownSender = { [weak communication] in Task { await communication?.refresh() } }
        communication.onContactDeleted = { [weak store] id in store?.clear(contactID: id) }
        return messages
    }

    /// При переподключении и одобрении заявки сверяем комнату, даже если чат не открывали заново.
    static func wireGroupCalls(_ manager: GroupCallManager, messages: MessagesService) {
        messages.currentCallGroupID = { [weak manager] in
            guard let manager, manager.busy else { return nil }
            return manager.call?.groupID
        }
        messages.onGroupCallRefresh = { [weak manager, weak messages] id in
            Task {
                guard let messages, messages.currentCallGroupID?() == id ||
                      (GroupChat.groupID(messages.openChatID) == id && messages.groups?.find(id)?.group.kind == .group) else { return }
                await manager?.refreshActive(groupID: id)
            }
        }
        messages.groups?.onMembershipChanged = { [weak messages, weak manager] id, joined in
            manager?.invalidateBanner(groupID: id)
            if joined, GroupChat.groupID(messages?.openChatID) == id { messages?.onGroupCallRefresh?(id) }
        }
    }

    /// Уведомления: пуш о сообщении — лента сразу, касание — чат контакта, ответ — отправка без открытия приложения.
    private static func wireNotices(_ notices: PushNotificationDelegate, messages: MessagesService, navigation: AppNavigation) {
        notices.onMessage = { [weak messages] in Task { await messages?.sync() } }
        notices.onOpenChat = { [weak navigation] contactID in navigation?.openChat(contactID: contactID) }
        notices.onReply = { [weak messages] contactID, text, done in
            Task { @MainActor in
                _ = await messages?.replyFromNotification(text: text, contactID: contactID)
                done()
            }
        }
        notices.shouldPresent = { [weak messages] userInfo in
            guard let contactID = MessageNotifications.contactID(from: userInfo), let messages else { return true }
            Task { await messages.sync() }
            // SOS показываем и звучим, даже если этот чат уже открыт (C-0117).
            return MessageNotifications.isSos(userInfo) || messages.openChatID != contactID
        }
    }

    /// Звонки на устройстве: метки контактов, звук при старте («у уха» / «Динамик»), датчик приближения, уведомление
    /// об отказе микрофона (превью и тесты — без датчика и уведомлений).
    private static func wireCalls(_ calls: CallEngine, store: ContactsStore, live: Bool) {
        calls.contactLabel = { store.label(for: $0) }
        calls.startsOnSpeaker = { store.callStartsOnSpeaker }
        calls.hasReceiver = UIDevice.current.userInterfaceIdiom == .phone
        guard live else { return }
        calls.setProximity = { UIDevice.current.isProximityMonitoringEnabled = $0 }
        calls.notifyMicrophoneDenied = { CallNotices.microphoneDenied() }
        calls.canAskMicrophone = { UIApplication.shared.applicationState == .active }
    }

    /// Контейнер приложения: режим определяется окружением (XCTest) и аргументами запуска (DEBUG `-stubBackend`).
    static func live() -> AppContainer {
        // Процесс — хост юнит-тестов.
        let isTestHost = ProcessInfo.processInfo.environment["XCTestConfigurationFilePath"] != nil
        #if DEBUG
        // Режим этого запуска: хост тестов, сервер без сети (UI-тест, `-stubBackend`) или настоящий.
        let mode: Mode = isTestHost ? .testHost : (LaunchArgument.stubBackend.isPresent ? .stubbedBackend : .live)
        #else
        // Режим этого запуска: в Release заглушки сервера нет.
        let mode: Mode = isTestHost ? .testHost : .live
        #endif
        // Настройки приложения (UserDefaults и Keychain).
        let settings = AppSettings()
        // Фабрика клиентов по настройкам.
        let factory = SessionClientFactory(settings: settings)
        // Фабрика клиентов этого режима.
        var clients: any SessionClientMaking = factory
        switch mode {
        case .live, .preview:
            break
        case .testHost:
            // Хост юнит-тестов не регистрирует устройство (ERR-0025).
            clients = NoClientFactory()
        case .stubbedBackend:
            #if DEBUG
            clients = StubSessionClientFactory()
            #endif
        }
        return AppContainer(mode: mode, settings: settings, defaults: .standard, clients: clients,
                            microphone: MicrophonePermission())
    }

    /// Побочные эффекты старта: уведомления, пуши, CallKit, звонки.
    func launch() {
        guard mode != .preview else { return }
        guard mode != .testHost else { return }
        router.listen()
        nowPlaying.configure()
        notices.configure()
        calendarNotifications.start()
        // Пуши: токен APNs, разрешение, профиль на сервер (26.09).
        push.start()
        // VoIP-пуши звонков (фаза 5): реестр — при каждом запуске (пуш мог разбудить приложение); страна магазина —
        // для правила «в Китае без CallKit» к следующему звонку.
        #if DEBUG
        // Проверки звонков на iPhone без касаний (аргументы запуска) и автоответ — до VoIP-реестра.
        CallDeviceChecks.install(self)
        #endif
        if callKit != nil, callPolicy.acceptsVoIP { voip.start() }
        Task { [callPolicy] in callPolicy.remember(storefront: await Storefront.current?.countryCode) }
        // Подписанный конфиг (C-0010): адреса серверов и флаги — при старте и раз в 6 ч.
        Task { [features] in await features.refresh() }
        features.keepFresh()
        #if DEBUG
        // Скриншоты магазина: `-demoChat` / `-demoChats` — контакты и переписка без сервера.
        if LaunchArgument.demoChat.isPresent || LaunchArgument.demoChats.isPresent {
            CommunicationPreviewData.fill(communication)
            ChatPreviewData.fill(messages)
            if LaunchArgument.demoChat.isPresent { navigation.openChat(contactID: CommunicationPreviewData.anna.id) }
        }
        #endif
    }

    /// Вызывается корневым экраном при появлении и при каждом изменении настроек сервера: флаги возможностей и журнал
    /// заново оценивают режим.
    /// Имена и фото связанных карточек телефонной книги → «Общение» (C-0018, ADR-043): при каждом открытии и после
    /// сохранения или снятия связки. Книга читается не на главном потоке.
    func refreshPhoneBook() async {
        let phone = phoneContacts
        let cards = await Task.detached(priority: .utility) { phone.readLinked() }.value
        communication.store.setPhoneNames(cards.mapValues(\.name))
        avatars.setPhoneImages(cards.compactMapValues { $0.image.flatMap(UIImage.init(data:)) })
        phonePhotos.update(cards.compactMapValues(\.image))
    }

    /// Настройки изменились: перечитать возможности сервера.
    func settingsChanged() {
        Task { [features] in await features.refresh() }
        // Отправка журнала — только настоящему серверу.
        let logClient: () -> BackendSessionClient? = mode == .live ? { [clients] in clients.makeBackendClient() } : { nil }
        LogReporter.shared.configure(client: logClient)
    }
}

/// Фабрика без клиента: хост юнит-тестов не ходит в сеть (ERR-0025).
@MainActor
struct NoClientFactory: SessionClientMaking {
    /// Клиента нет.
    func makeBackendClient() -> BackendSessionClient? { nil }
}
