//
//  GroupCallMediaLease.swift
//  Inly · Сервисы / Групповые звонки
//
//  Что делает: проверяет право передачи у Inly до публикации и в ходе звонка (C-0080, ADR-085).
//  Зачем: ограничить время доступа при отказе обоих путей управления LiveKit и потере событий.
//  Связи: GroupCallManager, GroupCallsBackend, GroupCallInfo.
//

import Foundation

/// Одно подключение к комнате. Только последовательные свежие GET продлевают право передачи.
@MainActor
final class GroupCallMediaLease {
    /// Сервер Inly, без обращения к LiveKit.
    private let backend: GroupCallsBackend
    /// Идентификаторы входа не меняются до выхода из комнаты.
    private let groupID: String
    /// Проверяемый звонок.
    private let callID: String
    /// Мой номер входа в комнату.
    private let identity: String
    /// Интервал запросов.
    private let interval: Duration
    /// Срок от начала GET, включая время сети и сна устройства.
    private let lifetime: Duration
    /// Событие после старта GET отменяет его результат.
    private var revision = 0
    /// Первая публикация ждёт разрешения или отказа независимо от завершения HTTP.
    private var first: CheckedContinuation<Bool, Never>?
    /// Задача запросов.
    private var checks: Task<Void, Never>?
    /// Таймер, независимый от HTTP и рассылки ключей.
    private var timer: Task<Void, Never>?
    /// Предельное время следующего успешного подтверждения.
    private var deadline: ContinuousClock.Instant?
    /// Актуальный снимок для рассылки ключей.
    private let onRoster: (GroupCallInfo) -> Void
    /// Локальное отключение. true — явный отзыв, false — потеря подтверждения.
    private let onLoss: (Bool) -> Void

    /// Один экземпляр на попытку входа.
    init(backend: GroupCallsBackend, groupID: String, callID: String, identity: String,
         interval: Duration = .seconds(1), lifetime: Duration = .seconds(3),
         onRoster: @escaping (GroupCallInfo) -> Void, onLoss: @escaping (Bool) -> Void) {
        self.backend = backend
        self.groupID = groupID
        self.callID = callID
        self.identity = identity
        self.interval = interval
        self.lifetime = lifetime
        self.onRoster = onRoster
        self.onLoss = onLoss
    }

    /// Проверка и перед активацией новой дорожки, даже если таймер ещё ждёт очереди.
    var valid: Bool { first == nil && deadline.map { .now < $0 } == true }

    /// Пропустить ответ запроса, начатого до события смены состава.
    func invalidateRequest() { revision += 1 }

    /// Возвращается при первой проверке, остальные продолжаются до выхода.
    func start() async -> Bool {
        await withCheckedContinuation { continuation in
            first = continuation
            arm(from: .now)
            checks = Task {
                while !Task.isCancelled {
                    let started = ContinuousClock.now
                    await check(started: started)
                    do { try await Task.sleep(until: started + interval, clock: .continuous) }
                    catch { return }
                }
            }
        }
    }

    /// Закрытая попытка больше не принимает ответы и не касается следующего входа.
    func stop() {
        deadline = nil
        timer?.cancel()
        timer = nil
        checks?.cancel()
        checks = nil
        first?.resume(returning: false)
        first = nil
    }

    /// При потере подтверждения отключаемся локально. Не ждём возврата из запроса.
    private func lose(revoked: Bool) {
        guard deadline != nil else { return }
        stop()
        onLoss(revoked)
    }

    /// Срок не сдвигается на время ответа сети.
    private func arm(from start: ContinuousClock.Instant) {
        let end = start + lifetime
        deadline = end
        timer?.cancel()
        timer = Task {
            do { try await Task.sleep(until: end, tolerance: .zero, clock: .continuous) }
            catch { return }
            if deadline == end { lose(revoked: false) }
        }
    }

    /// Состав с другой комнатой или без текущей identity сразу отзывает право передачи.
    private func check(started: ContinuousClock.Instant) async {
        let before = revision
        let snapshot: GroupCallInfo?
        do { snapshot = try await backend.active(groupID: groupID) }
        catch let error as GroupCallError where error.deniesAccess {
            snapshot = nil
        } catch {
            // Временный сетевой сбой не продлевает срок.
            return
        }
        guard let deadline, !Task.isCancelled else { return }
        guard ContinuousClock.now < deadline else { return lose(revoked: false) }
        guard let snapshot, snapshot.groupID == groupID, snapshot.id == callID,
              !snapshot.ended, snapshot.identities.contains(identity) else { return lose(revoked: true) }
        guard revision == before else { return }
        arm(from: started)
        onRoster(snapshot)
        first?.resume(returning: true)
        first = nil
    }
}
