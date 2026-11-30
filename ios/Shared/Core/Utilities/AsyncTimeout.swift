//
//  AsyncTimeout.swift
//  Inly · Ядро: утилиты (iPhone и часы)
//
//  Что делает: `withTimeout(seconds:operation:)` — выполняет асинхронную операцию и, если она не уложилась в срок,
//  отменяет её и бросает `AsyncTimeoutError`.
//  Зачем: один общий шаблон «операция против таймера» вместо копий TaskGroup + sleep; первым пользователем стало
//  ожидание фото камеры iPhone, у которого таймаута не было вовсе (ERR-0032).
//  Связи: AsyncTimeoutError; тесты AsyncTimeoutTests.
//

import Foundation

/// Выполняет `operation`; если она не завершилась за `seconds`, отменяет её и бросает `AsyncTimeoutError`.
/// Важно: группа задач дожидается отменённой операции, поэтому операция обязана реагировать на отмену
/// (ожидание на продолжении — через `withTaskCancellationHandler`, иначе таймаут не сработает).
func withTimeout<T: Sendable>(seconds: TimeInterval,
                              operation: @escaping @Sendable () async throws -> T) async throws -> T {
    try await withThrowingTaskGroup(of: T.self) { group in
        group.addTask { try await operation() }
        group.addTask {
            try await Task.sleep(nanoseconds: UInt64(max(0, seconds) * 1_000_000_000))
            throw AsyncTimeoutError(seconds: seconds)
        }
        // Проигравшая задача (таймер или операция) отменяется при выходе.
        defer { group.cancelAll() }
        guard let result = try await group.next() else { throw CancellationError() }
        return result
    }
}
