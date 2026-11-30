//
//  SettingsDeleteState+Display.swift
//  Inly · Настройки
//
//  Что делает: подпись кнопки «Удалить мои данные» по состоянию удаления.
//  Зачем: модель отдаёт состояние (`SettingsViewModel.DeleteState`), текст строит слой Presentation (ADR-0009);
//  раньше вью хранила готовую строку и сравнивала её с пустой.
//  Связи: SettingsViewModel.DeleteState, SettingsMyDataSection, L10n.Settings.
//

import Foundation

/// Отображение состояния удаления в подпись кнопки.
extension SettingsViewModel.DeleteState {
    /// Подпись кнопки удаления: действие, «Удаляю…», «Данные удалены» или «Не удалось: …».
    var buttonTitle: String {
        switch self {
        case .idle: return L10n.Settings.dataDelete
        case .deleting: return L10n.Settings.dataDeleting
        case .done: return L10n.Settings.dataDeleted
        case .failed(let message): return L10n.Settings.dataDeleteFailed(message)
        }
    }
}
