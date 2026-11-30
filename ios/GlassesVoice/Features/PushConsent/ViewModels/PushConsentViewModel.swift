//
//  PushConsentViewModel.swift
//  Inly · Уведомления: лист согласия · Модель экрана
//
//  Что делает: тексты листа согласия на уведомления и его две команды — «Разрешить» (согласие на советы и новости,
//  системный запрос) и «Не сейчас».
//  Зачем: пуш-уведомления (владелец 26.09, ADR-0018); лист — лёгкая модель поверх `PushService` (MVVM, ADR-0009).
//  Связи: PushService, PushConsentPoint(+Display), PushConsentScreen, L10n.Push.
//

import Foundation
import Observation

/// Состояние и команды листа согласия на уведомления.
@MainActor
@Observable
final class PushConsentViewModel {
    /// Сервис пушей.
    @ObservationIgnored private let push: PushService

    /// Модель над сервисом пушей (без побочных эффектов).
    init(push: PushService) {
        self.push = push
    }

    /// Навигационный заголовок листа.
    var navigationTitle: String { L10n.Push.consentNavigation }
    /// Заголовок листа.
    var title: String { L10n.Push.consentTitle }
    /// Пункты: что будет приходить.
    var points: [PushConsentPoint] { PushConsentPoint.allCases }
    /// Текст согласия под пунктами.
    var footer: String { L10n.Push.consentFooter }
    /// Подпись «Разрешить».
    var allowTitle: String { L10n.Push.consentActionAllow }
    /// Подпись «Не сейчас».
    var laterTitle: String { L10n.Push.consentActionLater }

    /// «Разрешить»: согласие и системный запрос.
    func allow() {
        Task { await push.accept() }
    }

    /// «Не сейчас»: советы и новости выключены до выключателя в Настройках.
    func later() {
        push.decline()
    }
}
