//
//  InviteTab.swift
//  Inly · Приглашение · Модель
//
//  Что делает: вкладки листа «Добавить контакт» — «Мой QR» и «Сканировать».
//  Зачем: обмен QR в обе стороны в одном листе (план §5 сценарий 4); сегменты перебираются `InlySegmentedPicker`.
//  Связи: InviteViewModel (`tab`), InviteSheet, InviteTab+Display.
//

import Foundation

/// Вкладка листа «Добавить контакт».
enum InviteTab: String, CaseIterable, Identifiable {
    /// Мой QR и ссылка.
    case myQR
    /// Сканер и ручной код.
    case scan

    /// Идентичность — значение.
    var id: String { rawValue }
}
