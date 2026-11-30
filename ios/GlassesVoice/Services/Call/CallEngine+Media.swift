//
//  CallEngine+Media.swift
//  Inly · Сервисы / Звонки
//
//  Что делает: звук звонка — запуск после ответа (под CallKit — когда система включила аудиосессию), выбор звука
//  («Телефон» / «Динамик» / гарнитура), удержание. Сам голос идёт в WebRTC (CallVideoControlling / WebRTCCallAudio),
//  здесь — аудиосессия и маршрут: PCM по сокету больше не ходит (C-0029).
//  Зачем: план «Общение», фазы 2 и 5 (§4.1, §4.3); перевода в звонке нет (ADR-025).
//  Связи: CallEngine, CallAudio (WebRTCCallAudio), CallAudioRouteCatalog, CallTuning.
//

import AVFoundation
import Foundation

/// Звук, выбор звука и удержание звонка.
extension CallEngine {
    // MARK: - Разговор

    /// Ответили: таймер, звук (когда можно).
    func activate(answeredAt seconds: Int?) {
        answeredAt = seconds.map { Date(timeIntervalSince1970: TimeInterval($0)) } ?? now()
        phase = .active
        peerConnected = true
        log.note(.talk, "звонок: идёт")
        // Системе — «разговор начался» для звонков, начатых в приложении (исходящий, ответ по ссылке); входящий начал ответ.
        if role != .callee, let system, let callUUID { system.reportConnected(id: callUUID) }
        // Звук — WebRTC: единственный звук звонка (ADR-015, C-0029); PCM-конвейера нет.
        startVideoIfAvailable()
        startAudioIfReady()
    }

    /// Запускает звук, если можно: идёт разговор, не на удержании, под CallKit — система уже включила аудиосессию.
    func startAudioIfReady() {
        guard phase == .active || phase == .reconnecting, !audio.isRunning, !isOnHold else { return }
        if system != nil, !systemAudioActive, !resumedWithoutSystem {
            log.note(.audio, "звонок: ждём, когда CallKit включит звук")
            return
        }
        audio.sessionOwnedBySystem = system != nil && !resumedWithoutSystem
        audio.onInterrupted = { [weak self] message in self?.audioInterrupted(message) }
        // Звук: выбор пользователя в этом звонке или автоматически (гарнитура, иначе «у уха» / «Динамик» по настройке).
        let route = chosenRoute ?? CallAudioRouteCatalog.automatic(inputs: audioInputs(), startsOnSpeaker: startsOnSpeaker(), hasReceiver: hasReceiver)
        do {
            try audio.start(route: route)
        } catch {
            log.note(.error, "звонок: звук не запустился — \(error.localizedDescription)")
            hangUp()
            return
        }
        observeAudioRoute()
        routeChanged(to: route)
    }

    /// Останавливает звук звонка и подписки на маршрут.
    func stopAudio() {
        audioObservers.forEach(NotificationCenter.default.removeObserver)
        audioObservers = []
        audio.onInterrupted = nil
        if audio.isRunning { audio.stop() }
        audio.sessionOwnedBySystem = false
        currentRoute = nil
        setProximity(false)
    }

    /// Меню «Звук»: подключённое сейчас и гарнитуры, увиденные за звонок (ERR-0208: без Bluetooth в категории iOS их
    /// не показывает — вернуться к ним можно только из памяти звонка).
    func routeOptions() -> [CallAudioRouteOption] {
        // Входы сейчас и гарнитуры среди них.
        let now = audioInputs()
        let fresh = now.filter { CallAudioRouteCatalog.kind(of: $0) != nil }
        seenHeadsets = fresh + seenHeadsets.filter { old in !fresh.contains { $0.uid == old.uid } }
        return CallAudioRouteCatalog.options(inputs: now + seenHeadsets, hasReceiver: hasReceiver)
    }

    /// Пользователь выбрал звук в меню звонка.
    func selectRoute(_ route: CallAudioRoute) {
        chosenRoute = route
        guard audio.isRunning else { return }
        log.note(.talk, "звонок: выбран звук \(CallAudioRoute.describe(route))")
        audio.selectCallRoute(route)
        routeChanged(to: route)
    }

    /// Маршрут звука сменился (выбор, гарнитуру надели или сняли): экран и датчик приближения.
    func routeChanged(to route: CallAudioRoute) {
        currentRoute = route
        setProximity(route == .receiver)
    }

    /// Подписки: смена маршрута (гарнитура) и конец прерывания без CallKit.
    private func observeAudioRoute() {
        guard audioObservers.isEmpty else { return }
        // Центр уведомлений.
        let center = NotificationCenter.default
        audioObservers.append(center.addObserver(forName: AVAudioSession.routeChangeNotification, object: nil, queue: .main) { [weak self] _ in
            MainActor.assumeIsolated {
                guard let self, self.audio.isRunning else { return }
                // Маршрут после смены.
                let route = self.readRoute()
                if route != self.currentRoute { self.routeChanged(to: route) }
            }
        })
        audioObservers.append(center.addObserver(forName: AVAudioSession.interruptionNotification, object: nil, queue: .main) { [weak self] note in
            // Прерывание закончилось (без CallKit: сотовый звонок положили).
            let ended = (note.userInfo?[AVAudioSessionInterruptionTypeKey] as? UInt) == AVAudioSession.InterruptionType.ended.rawValue
            MainActor.assumeIsolated {
                guard let self, ended, self.system == nil, self.isOnHold else { return }
                self.log.note(.talk, "звонок: прерывание закончилось — возвращаю звук")
                self.setHeld(false)
            }
        })
    }

    /// Пайплайн остановился сам: без CallKit (сотовый звонок, другое приложение) — звонок на удержание до конца
    /// прерывания; под CallKit удержание присылает система, а сюда доходит только сбой звука — звонок завершается.
    private func audioInterrupted(_ message: String) {
        if system != nil {
            log.note(.error, "звонок: звук остановился под CallKit (\(message)) — завершаю")
            hangUp()
            return
        }
        log.note(.talk, "звонок: звук прерван (\(message)) — удержание")
        setHeld(true)
    }

    /// Удержание и возврат: собеседнику — `hold`/`resume`, звук — стоп/старт.
    func setHeld(_ onHold: Bool) {
        guard phase == .active || phase == .reconnecting, isOnHold != onHold else { return }
        isOnHold = onHold
        signal?.send(.hold(onHold))
        video?.setMicrophone(!onHold && !isMuted)
        log.note(.talk, onHold ? "звонок: на удержании" : "звонок: снят с удержания")
        if onHold {
            if audio.isRunning { audio.stop() }
        } else {
            startAudioIfReady()
            resumeAudioIfSystemIsSilent()
        }
    }

    /// После удержания iOS 26 не присылает `didActivate` (12.10, сотовый поверх звонка): звука нет — через
    /// `holdResumeFallbackNs` сессия включается приложением само.
    func resumeAudioIfSystemIsSilent() {
        guard system != nil, !systemAudioActive else { return }
        // Звонок, который снимали с удержания.
        let serial = self.serial
        Task { @MainActor [weak self] in
            try? await Task.sleep(nanoseconds: CallTuning.holdResumeFallbackNs)
            guard let self, self.serial == serial, !self.isOnHold, !self.systemAudioActive, !self.audio.isRunning,
                  self.phase == .active || self.phase == .reconnecting else { return }
            self.log.note(.audio, "звонок: CallKit не включил звук после удержания — включаю сам")
            self.resumedWithoutSystem = true
            self.startAudioIfReady()
        }
    }

    // MARK: - Субтитры

    /// Строка субтитров в список (обновление строки — по id).
    func append(_ line: CallSubtitle) {
        if let index = subtitles.lastIndex(where: { $0.id == line.id }) { subtitles[index] = line } else { subtitles.append(line) }
        if subtitles.count > 50 { subtitles.removeFirst(subtitles.count - 50) }
    }

}
