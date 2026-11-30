//
//  InviteTab+Display.swift
//  Inly · Приглашение · Отображение
//
//  Что делает: подписи сегментов листа «Добавить контакт».
//  Зачем: модель вкладки не строит строк интерфейса (ADR-0009).
//  Связи: InviteTab, InviteSheet.
//

import Foundation

/// Подписи вкладок листа «Добавить контакт».
extension InviteTab {
    /// Подпись сегмента.
    var title: String {
        switch self {
        case .myQR: return L10n.Invite.tabMyQR
        case .scan: return L10n.Invite.tabScan
        }
    }
}
