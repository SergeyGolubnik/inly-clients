//
//  CommunicationSheet.swift
//  Inly · Общение · Модель
//
//  Что делает: какой лист открыт над вкладкой «Общение»: набор (по ссылке или контакту), «Добавить контакт», ссылка,
//  открытая снаружи (ответ на звонок или «Добавить в контакты?»); контакт открывается push-переходом (`ContactRoute`).
//  Зачем: один `.sheet(item:)` вместо нескольких флагов — два листа сразу не откроются.
//  Связи: CommunicationViewModel (`sheet`), CommunicationScreen, CallSetupTarget.
//

import Foundation

/// Лист вкладки «Общение».
enum CommunicationSheet: Identifiable, Equatable {
    /// Лист набора.
    case callSetup(CallSetupTarget)
    /// «Добавить контакт» (Мой QR / Сканировать).
    case invite
    /// Ссылка `/c/<код>`, открытая снаружи.
    case incomingLink(code: String)
    /// «Новая группа» (C-0051).
    case groupCreate
    /// Вступление в группу по коду ссылки `/g/<код>` (C-0051; открытие чата — H-0079).
    case groupJoin(code: String)

    /// SOS близким (C-0117).
    case sos

    /// Идентичность листа.
    var id: String {
        switch self {
        case .callSetup(let target): return "setup-\(target.id)"
        case .invite: return "invite"
        case .incomingLink(let code): return "link-\(code)"
        case .groupCreate: return "groupCreate"
        case .sos: return "sos"
        case .groupJoin(let code): return "groupJoin-\(code)"
        }
    }
}
