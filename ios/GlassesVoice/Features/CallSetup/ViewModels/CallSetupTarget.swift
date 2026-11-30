//
//  CallSetupTarget.swift
//  Inly · Набор звонка · Модель
//
//  Что делает: кому звоним из листа набора — по ссылке (собеседник без приложения) или контакту (с его именем).
//  Зачем: один лист набора на оба сценария (план §5 сценарии 2 и 5) с разным заголовком и главной кнопкой.
//  Связи: CallSetupViewModel, CommunicationSheet, ContactDetailViewModel.
//

import Foundation

/// Цель звонка из листа набора.
enum CallSetupTarget: Identifiable, Equatable {
    /// По ссылке.
    case link
    /// Контакту: id и имя для заголовка; `video` — видеозвонок (камера с начала).
    case contact(id: String, name: String, video: Bool = false)

    /// Идентичность для листа.
    var id: String {
        switch self {
        case .link: return "link"
        case .contact(let id, _, let video): return video ? "\(id)-video" : id
        }
    }
}
