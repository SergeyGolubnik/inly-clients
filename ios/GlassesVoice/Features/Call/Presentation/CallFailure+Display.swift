//
//  CallFailure+Display.swift
//  Inly · Звонок · Отображение
//
//  Что делает: текст отказа звонка или «Общения» по стабильному `code` сервера: звонки выключены, баланс, занято,
//  «сейчас много звонков», ссылка не действует, нет связи; коды приглашений — «Это ваше приглашение», «Код не найден».
//  Зачем: экраны показывают человеческий текст, не код и не «HTTP 409» (ADR-0009: текст — в Presentation).
//  Связи: CallFailure, CallViewModel, InviteViewModel, IncomingLinkViewModel, ContactDetailViewModel.
//

import Foundation

/// Текст отказа.
extension CallFailure {
    /// Текст для экрана.
    var displayText: String {
        switch self {
        case .callsOff: return L10n.Call.failureCallsOff
        case .balanceEmpty, .balanceLow: return L10n.Call.failureBalance
        case .languageUnavailable: return L10n.Call.failureGeneric
        case .unreachable: return L10n.Call.endedUnreachable
        case .busy: return L10n.Call.endedBusy
        case .callerBusy: return L10n.Call.failureCallerBusy
        case .serverBusy, .freeLimit: return L10n.Call.failureServerBusy
        case .tooManyCalls: return L10n.Call.failureTooManyCalls
        case .linkExpired: return L10n.Call.failureLinkExpired
        case .callEnded: return L10n.Call.failureCallEnded
        case .freeDailyCap: return L10n.Call.failureGeneric
        case .microphoneDenied: return L10n.Call.micDenied
        case .notConfigured, .network: return L10n.Call.failureNetwork
        case .server(let code, _):
            switch code {
            case "own_invite": return L10n.Invite.errorOwn
            case "not_found": return L10n.Invite.errorNotFound
            default: return L10n.Call.failureGeneric
            }
        }
    }

    /// Текст отказа при погашении приглашения (тот же код сервера звучит иначе, чем у звонка).
    var inviteText: String {
        switch self {
        case .linkExpired: return L10n.Invite.errorExpired
        case .unreachable: return L10n.Invite.errorUnreachable
        default: return displayText
        }
    }

    /// Отказ — из-за микрофона (кнопка «Открыть Настройки»).
    var needsMicrophoneSettings: Bool { self == .microphoneDenied }

    /// Отказ — из-за баланса.
    var isBalance: Bool { self == .balanceEmpty || self == .balanceLow }
}
