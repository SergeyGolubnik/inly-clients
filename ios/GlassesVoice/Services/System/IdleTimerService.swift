//
//  IdleTimerService.swift
//  Inly · Система: экран не гаснет
//
//  Что делает: единственный владелец `UIApplication.isIdleTimerDisabled`: экран не гаснет, пока хотя бы одна сессия
//  (ассистент или переводчик) просит об этом.
//  Зачем: раньше флаг писали обе вкладки напрямую — переводчик в покое сбрасывал его во время разговора на соседней
//  вкладке, и экран гас посреди разговора (ERR-0016). Счётчик владельцев решает это в одном месте.
//  Связи: AppContainer (создаёт), ConversationScreen, TranslatorScreen; UIKit.
//

import UIKit

/// Запросы «экран не гаснет» от сессий приложения.
@MainActor
final class IdleTimerService {
    /// Кто просит держать экран включённым.
    enum Holder: Hashable {
        /// Ассистент или переводчик.
        case assistant, translator
    }

    /// Сессии, которые сейчас держат экран.
    private(set) var holders: Set<Holder> = []
    /// Применяет итоговое значение (в тестах и превью — без UIApplication).
    private let apply: @MainActor (Bool) -> Void

    /// Сервис, применяющий флаг через `apply` (по умолчанию — к UIApplication).
    init(apply: @escaping @MainActor (Bool) -> Void = { UIApplication.shared.isIdleTimerDisabled = $0 }) {
        self.apply = apply
    }

    /// Экран сейчас не гаснет.
    var isIdleTimerDisabled: Bool { !holders.isEmpty }

    /// Сессия `holder` началась (`true`) или закончилась (`false`).
    func setActive(_ active: Bool, for holder: Holder) {
        if active { holders.insert(holder) } else { holders.remove(holder) }
        apply(isIdleTimerDisabled)
    }
}
