//
//  CallEngine.swift
//  Inly · Сервисы / Звонки
//
//  Что делает: один звонок на этом iPhone — исходящий (контакт, ссылка, «Сова (проверка связи)», dev-эхо), входящий
//  от контакта (VoIP-пуш → CallKit или касание обычного пуша) или ответ по ссылке в приложении: создаёт звонок на
//  сервере, держит сокет сигналинга, запускает звук после ответа (под CallKit — когда система включила аудиосессию);
//  голос и видео — в WebRTC (ADR-015), перевода в звонке нет (ADR-025).
//  Переходы состояний делает сервер (`state` в сокете), здесь — их отражение. Расширения: +Signal (сигналинг),
//  +Media (звук, маршрут, удержание), +System (CallKit), +Incoming (входящий), +Video (видео).
//  Зачем: план «Общение», фазы 2 и 5 (§4.1, §4.3, §4.8): деньги только на сервере.
//  Связи: CallBackendProviding, CallSignalClient, CallAudio (WebRTCCallAudio), CallSystemUI (CallKit),
//  MicrophonePermissionProviding, AppCommandRouter (SessionControlling), AppContainer; тесты CallEngineTests,
//  CallEngineSystemTests.
//

import Foundation
import Observation

/// Движок звонка.
@MainActor
@Observable
final class CallEngine: SessionControlling {
    /// Фаза звонка.
    var phase: CallPhase = .idle {
        didSet { if phase.isLive != oldValue.isLive { onLiveChange?(phase.isLive) } }
    }
    /// Звонок начался или кончился (часы узнают, что ассистента не стартовать; ставит AppContainer).
    @ObservationIgnored var onLiveChange: ((Bool) -> Void)?
    /// Звонок закончился: запись в журнал звонков на iPhone (ADR-051; ставит AppContainer).
    @ObservationIgnored var onCallEnded: ((RecentCall) -> Void)?
    /// Когда начался текущий звонок (для журнала).
    var startedAt: Date?
    /// Роль iPhone в текущем звонке.
    var role: CallRole?
    /// Звонок на сервере (id, ссылка, предел).
    var ticket: CallTicket?
    /// Последний отказ (до или во время звонка).
    var lastFailure: CallFailure?
    /// Субтитры звонка (мои и собеседника), последние 50 строк.
    var subtitles: [CallSubtitle] = []
    /// Собеседник на связи (подключён к реле).
    var peerConnected = false
    /// Собеседник на удержании.
    var peerOnHold = false
    /// Последнее предупреждение (вид и секунд до конца).
    var warning: (kind: String, secondsLeft: Int)?
    /// Когда ответили.
    var answeredAt: Date?
    /// Когда звонок закончился: экран конца считает длительность до этой точки, а не до «сейчас» (приёмка TF-3, 13.10).
    var endedAt: Date?
    /// Имя звонящего из ссылки (`from_label`) при ответе по ссылке (`callee-by-link`): экран звонка показывает его, а не
    /// «Гость по ссылке» (приёмка TF-3, 13.10).
    var linkCallerName: String?
    /// Мой микрофон выключен.
    var isMuted = false
    /// Входящий звонок (пуш), пока звонит и после ответа; nil — звонок не входящий от контакта.
    var incoming: CallIncomingPush?
    /// Я на удержании (входящий сотовый под CallKit, прерывание без CallKit).
    var isOnHold = false
    /// Звук звонка сейчас («Телефон», «Динамик», гарнитура); nil — звук не идёт.
    var currentRoute: CallAudioRoute?
    /// Последний запрос звонка (кому, имя) — для «Перезвонить» и экрана.
    var lastRequest: CallRequest?
    /// Номер звонка на этом iPhone (растёт с каждым новым): экран отличает «свёрнут этот звонок» от следующего.
    var serial = 0
    /// Чат с гостем по ссылке (2.0-B, вопрос 11a): реплики живут до конца звонка.
    let guestChat = CallGuestChat()
    /// Видео звонка (план 2026-10-17-video-calls); nil — видео нет (сборка без WebRTC, сервер выключил, звонок «Сове»).
    var video: (any CallVideoControlling)?
    /// Звонок «Видео»: камера включается сразу после ответа (исходящий «Видео», входящий видеозвонок).
    var startsWithVideo = false

    /// Идёт ли звонок (SessionControlling).
    var isActive: Bool { phase.isLive }
    /// Кнопки гарнитуры, часов и машины в этом звонке обрабатывает CallKit (AppCommandRouter его не трогает).
    var handledBySystem: Bool { phase.isLive && system != nil }
    /// Звонок идёт через CallKit (входящий тогда показывает система, а не экран приложения).
    var usesSystemUI: Bool { system != nil }

    // MARK: - Зависимости

    /// Сервер звонков.
    let backend: any CallBackendProviding
    /// Звук звонка: единственный — WebRTC (ADR-015, C-0029); PCM-конвейера больше нет (H-0031).
    var audio: any CallAudio
    /// Разрешение на микрофон.
    let microphone: any MicrophonePermissionProviding
    /// Фабрика клиента сигналинга (тесты — с фейковым сокетом).
    let makeSignal: @MainActor () -> CallSignalClient
    /// Часы.
    let now: () -> Date
    /// Системный звонок (CallKit); nil — сборка без CallKit или тесты без системы.
    @ObservationIgnored private(set) var systemUI: (any CallSystemUI)?
    /// CallKit включён сейчас (CallKitPolicy: флаг сборки, сервер, магазин).
    @ObservationIgnored var systemUIEnabled: () -> Bool = { false }
    /// Метка контакта по id (имя на системном экране и в звонке).
    @ObservationIgnored var contactLabel: (String) -> String? = { _ in nil }
    /// Начинать звонок без гарнитуры на «Динамике» (настройка «Общения»; по умолчанию «у уха», как в WhatsApp).
    @ObservationIgnored var startsOnSpeaker: () -> Bool = { false }
    /// Озвучивать подсказку «по очереди» в машине, гарнитуре и очках (настройка «Общения»).
    @ObservationIgnored var spokenHintEnabled: () -> Bool = { true }
    /// Входы аудиосессии сейчас (выбор звука при старте; тесты — свои).
    @ObservationIgnored var audioInputs: () -> [AudioPortSnapshot] = { CallAudioRouteCatalog.liveInputs() }
    /// Маршрут звука сейчас по аудиосессии (после смены маршрута; тесты — свой).
    @ObservationIgnored var readRoute: () -> CallAudioRoute = { CallAudioRouteCatalog.liveCurrent() }
    /// У устройства есть разговорный динамик («Телефон»; у iPad нет).
    @ObservationIgnored var hasReceiver = true
    /// Датчик приближения: экран гаснет у уха («Телефон»); ставит контейнер.
    @ObservationIgnored var setProximity: (Bool) -> Void = { _ in }
    /// Уведомление «Разрешите микрофон…», когда входящий принят без разрешения (ставит контейнер).
    @ObservationIgnored var notifyMicrophoneDenied: () -> Void = {}
    /// Можно ли показать системный запрос микрофона (приложение на экране). Под CallKit на заблокированном iPhone
    /// запрос не показывается и ответ висел в «Подключении» (C-0012, 18.11) — тогда сразу отказ и уведомление.
    @ObservationIgnored var canAskMicrophone: () -> Bool = { true }
    /// Видео разрешено сервером (`features.video_calls`; ставит контейнер).
    @ObservationIgnored var videoEnabled: () -> Bool = { false }
    /// Фабрика видеосессии (ставит контейнер; nil — сборка без WebRTC и тесты без видео).
    @ObservationIgnored var makeVideo: (@MainActor (CallVideoContext) -> (any CallVideoControlling)?)?

    // MARK: - Состояние звонка (для расширений движка)

    /// Клиент сигналинга текущего звонка.
    @ObservationIgnored var signal: CallSignalClient?
    /// Системный звонок текущего звонка (nil — звонок без CallKit).
    @ObservationIgnored var system: (any CallSystemUI)?
    /// Id звонка в системе.
    @ObservationIgnored var callUUID: UUID?
    /// Система включила аудиосессию звонка.
    @ObservationIgnored var systemAudioActive = false
    /// Опрос сервера, пока входящий звонит.
    @ObservationIgnored var incomingWatch: Task<Void, Never>?
    /// Опрос сервера, пока связь с реле восстанавливается (последний `state` мог потеряться, ERR-0203).
    @ObservationIgnored var reconnectWatch: Task<Void, Never>?
    /// Выбор звука пользователем в этом звонке (nil — автоматически).
    @ObservationIgnored var chosenRoute: CallAudioRoute?
    /// Гарнитуры, увиденные за звонок: при «Телефоне»/«Динамике» Bluetooth выключен, и iOS их не показывает (ERR-0208).
    @ObservationIgnored var seenHeadsets: [AudioPortSnapshot] = []
    /// После удержания CallKit не включил звук — сессию включаем сами (12.10, iOS 26: `didActivate` не приходит).
    @ObservationIgnored var resumedWithoutSystem = false
    /// Подписки на смену маршрута и прерывания.
    @ObservationIgnored var audioObservers: [NSObjectProtocol] = []
    /// Подсказка «по очереди» уже озвучена в этом звонке.
    @ObservationIgnored var turnHintSpoken = false
    /// Журнал.
    let log = AppLog.shared

    /// Движок над сервером и звуком.
    init(backend: any CallBackendProviding, audio: any CallAudio, microphone: any MicrophonePermissionProviding,
         makeSignal: @escaping @MainActor () -> CallSignalClient = { CallSignalClient(transport: CallWebSocket()) },
         now: @escaping () -> Date = Date.init) {
        self.backend = backend
        self.audio = audio
        self.microphone = microphone
        self.makeSignal = makeSignal
        self.now = now
    }

    /// Подключает системный звонок (CallKit): `enabled` решает для каждого исходящего, идёт ли он через систему.
    func attachSystemUI(_ ui: any CallSystemUI, enabled: @escaping () -> Bool) {
        systemUI = ui
        systemUIEnabled = enabled
        ui.delegate = self
    }

    // MARK: - SessionControlling

    /// «Старт» без параметров — перезвонить последнему (новый client_id).
    func start() async {
        guard var request = lastRequest else { return }
        request.clientID = UUID().uuidString.lowercased()
        await call(request)
    }

    /// «Перезвонить» с экрана конца звонка: тот же собеседник (ссылка — тот же код: «Перезвонить по той же ссылке»),
    /// новый client_id.
    func recall() async {
        guard var request = lastRequest, !phase.isLive else { return }
        request.clientID = UUID().uuidString.lowercased()
        if case .link = request.target, let code = ticket?.code { request.target = .link(code: code) }
        await call(request)
    }

    /// Последний запрос звонка (кому, имя) — для экрана конца звонка.
    var lastCallRequest: CallRequest? { lastRequest }

    /// Контакт собеседника (исходящий контакту или входящий от контакта); nil — ссылка, «Сова», неизвестно.
    var peerContactID: String? {
        if role == .caller, case .contact(let id) = lastRequest?.target { return id }
        return role == .callee ? incoming?.contactID : nil
    }

    /// Закрыть экран конца звонка: состояние «нет звонка».
    func dismissEnded() {
        guard case .ended = phase else { return }
        phase = .idle
        lastFailure = nil
    }

    /// «Стоп» (Siri, гарнитура, CarPlay без CallKit — ERR-0113) — положить трубку.
    func stop() {
        hangUp()
    }

    // MARK: - Намерения

    /// Исходящий звонок (под CallKit — сначала системный звонок, затем сервер).
    func call(_ request: CallRequest) async {
        guard !phase.isLive else { return }
        reset(role: .caller)
        lastRequest = request
        startsWithVideo = request.video
        guard await microphone.request() else { return fail(.microphoneDenied) }
        let contactID: String? = if case .contact(let id) = request.target { id } else { nil }
        await startSystemCall(name: peerName(for: request.target), contactID: contactID)
        guard phase == .starting else { return }
        var request = request
        do {
            let ticket: CallTicket
            do {
                ticket = try await backend.createCall(request)
            } catch CallFailure.server(code: "video_off", _) where request.video {
                // Сервер выключил видеозвонки: «Видео» начинается заново как обычный звонок (как Android, F13 С3).
                log.note(.talk, "звонок: сервер выключил видео — звонок со звуком")
                request.video = false
                lastRequest = request
                startsWithVideo = false
                guard phase == .starting else { return }
                ticket = try await backend.createCall(request)
            }
            guard phase == .starting else { await backend.hangupCall(id: ticket.callID); return }
            self.ticket = ticket
            log.note(.talk, "звонок: создан \(ticket.callID.prefix(8))\(system != nil ? " (CallKit)" : "")")
            try await connectSignal(ticket.relayURL)
            phase = .ringing
            if let system, let callUUID {
                system.reportConnecting(id: callUUID)
                if request.video { system.reportVideo(id: callUUID, hasVideo: true) }
            }
        } catch {
            fail(error as? CallFailure ?? .network(error.localizedDescription))
        }
    }

    /// Ответ на ссылку-звонок, открытую в приложении (`callee-by-link`), или на входящий без пуша; `peerName` — имя
    /// звонящего из ссылки: под CallKit звонок виден системе (экран блокировки, гарнитура, машина), как исходящий.
    func answer(callID: String, role: CallRole, peerName: String? = nil) async {
        guard !phase.isLive else { return }
        reset(role: role)
        if role == .calleeByLink {
            linkCallerName = peerName
            await startSystemCall(name: peerName ?? L10n.Call.peerGuest)
        }
        guard phase == .starting else { return }
        _ = await connectAnswer(callID: callID)
    }

    /// Ответ серверу и реле (микрофон — до ответа); false — не вышло (отказ уже записан).
    func connectAnswer(callID: String) async -> Bool {
        log.note(.talk, "звонок: ответ \(callID.prefix(8)) — микрофон")
        var microphoneReady = microphone.isGranted
        if !microphoneReady, canAskMicrophone() { microphoneReady = await microphone.request() }
        guard microphoneReady else {
            await backend.declineCall(id: callID)
            if role == .callee { notifyMicrophoneDenied() }
            fail(.microphoneDenied)
            return false
        }
        do {
            log.note(.talk, "звонок: ответ \(callID.prefix(8)) — запрос на сервер")
            let url = try await backend.answerCall(id: callID)
            // Трубку положили, пока ответ шёл: сервер уже принял ответ — закрыть звонок и там (как у исходящего).
            guard phase.isLive else { await backend.hangupCall(id: callID); return false }
            ticket = CallTicket(callID: callID, state: "ringing", relayURL: url, maxSeconds: 0)
            log.note(.talk, "звонок: отвечаю \(callID.prefix(8))")
            try await connectSignal(url)
            log.note(.talk, "звонок: ответ \(callID.prefix(8)) — сигнал подключён")
            phase = .ringing
            return true
        } catch {
            // Отбой во время ответа: сервер уже знает (отказ), экран ошибки поверх завершённого звонка не нужен.
            guard phase.isLive else { return false }
            fail(error as? CallFailure ?? .network(error.localizedDescription))
            return false
        }
    }

    /// «Отклонить» звонок, на который ещё не ответили (ссылка, открытая в приложении).
    func decline(callID: String) async {
        log.note(.talk, "звонок: отклонён \(callID.prefix(8))")
        await backend.declineCall(id: callID)
    }

    /// Положить трубку (или отменить до ответа, отклонить входящий); сервер завершит звонок и для собеседника.
    func hangUp() {
        if phase == .incoming { return declineIncoming() }
        guard phase.isLive, let callID = ticket?.callID else {
            if phase.isLive {
                // Ответ на входящий ещё в пути (билета нет): отказ серверу сразу, иначе звонящий слышит гудки, пока не
                // сбросит сам (Ф8 19.10: iPhone 14 — дважды по 11–18 с).
                if role == .callee, let incoming { Task { await backend.declineCall(id: incoming.callID) } }
                finish(.cancelled, local: true)
            }
            return
        }
        signal?.send(.hangup)
        Task { await backend.hangupCall(id: callID) }
        finish(phase == .active ? (role == .caller ? .hangupCaller : .hangupCallee) : .cancelled, local: true)
    }

    /// «Звук выкл.» в приложении (под CallKit — и на системном экране).
    func setMuted(_ muted: Bool) {
        applyMuted(muted)
        if let system, let callUUID { system.requestMute(id: callUUID, muted: muted) }
    }

    /// Выключает / включает мой микрофон (звук собеседнику не уходит; он видит «Звук выкл.»).
    func applyMuted(_ muted: Bool) {
        guard isMuted != muted else { return }
        isMuted = muted
        signal?.send(.mute(muted))
        video?.setMicrophone(!muted && !isOnHold)
    }

    // MARK: - Конец

    /// Конец звонка: сигналинг, звук и видео — закрыты, система — знает. `local` — положил я.
    /// Входящий от контакта без ответа (отклонил, звонящий передумал) — без экрана конца, как пропущенный.
    func finish(_ reason: CallEndReason, local: Bool = false) {
        guard phase.isLive else { return }
        log.note(.talk, "звонок: завершён (\(reason.rawValue))")
        endedAt = now()
        recordJournal(reason)
        phase = role == .callee && answeredAt == nil ? .idle : .ended(reason)
        // Звук — до системы (ERR-0205): иначе `engine.stop()` ждёт, пока CallKit выключит сессию, а CallKit ждёт главный
        // поток с «Завершить» — 9–15 с звонок висит в системе.
        let report = systemEndReport(reason, local: local)
        cleanup()
        report()
    }

    /// Отказ до начала разговора.
    func fail(_ failure: CallFailure) {
        lastFailure = failure
        log.note(.talk, "звонок: отказ \(failure)")
        // Звонок уже создан на сервере (например, не подключилось реле) — закрыть его там.
        if let callID = ticket?.callID { Task { await backend.hangupCall(id: callID) } }
        let report = systemEndReport(.error, local: false)
        endedAt = now()
        recordJournal(.error)
        phase = role == .callee && answeredAt == nil && failure != .microphoneDenied ? .idle : .ended(.error)
        cleanup()
        report()
    }

    /// Запись журнала по закончившемуся звонку: только созданный на сервере или входящий (отказ до создания — нет).
    func recordJournal(_ reason: CallEndReason) {
        guard let id = ticket?.callID ?? incoming?.callID else { return }
        let viaLink: Bool = if case .link = lastRequest?.target, role == .caller { true } else { role == .callee && incoming == nil }
        onCallEnded?(RecentCall(id: id, outgoing: role == .caller, viaLink: viaLink, contactID: peerContactID,
                                createdAt: startedAt ?? endedAt, answeredAt: answeredAt, endedAt: endedAt, endReason: reason))
    }

    /// Закрывает всё живое звонка.
    func cleanup() {
        incomingWatch?.cancel()
        incomingWatch = nil
        reconnectWatch?.cancel()
        reconnectWatch = nil
        stopVideo()
        signal?.close()
        signal = nil
        stopAudio()
        system = nil
        callUUID = nil
        systemAudioActive = false
        isOnHold = false
        seenHeadsets = []
        resumedWithoutSystem = false
    }

    /// Новый звонок: чистое состояние.
    func reset(role: CallRole) {
        serial += 1
        self.role = role
        guestChat.reset()
        phase = .starting
        ticket = nil
        lastFailure = nil
        subtitles = []
        peerConnected = false
        peerOnHold = false
        warning = nil
        answeredAt = nil
        endedAt = nil
        startedAt = now()
        linkCallerName = nil
        isMuted = false
        isOnHold = false
        incoming = nil
        startsWithVideo = false
        chosenRoute = nil
        currentRoute = nil
        turnHintSpoken = false
    }

    /// Имя собеседника для системного экрана.
    func peerName(for target: CallRequest.Target) -> String {
        switch target {
        case .contact(let id): return contactLabel(id) ?? L10n.Communication.contactUnnamed
        case .link: return L10n.Call.peerGuest
        }
    }

}
