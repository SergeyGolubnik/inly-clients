//
//  IncomingLinkViewModel.swift
//  Inly · Ссылка снаружи · Модель экрана
//
//  Что делает: ссылка `/c/<код>`, открытая на iPhone с Совой (Universal Link, `inly://c/<код>`, QR камерой iPhone):
//  узнаёт у сервера, звонок это или приглашение. Звонок — «<Имя> звонит вам через Сову», «Ответить» (роль
//  `callee-by-link`: вторая нога без VoIP-пуша) / «Отклонить»; приглашение — «<Имя> приглашает вас…», «Добавить в
//  контакты» → «Как записать?».
//  Зачем: ссылка-звонок на iPhone с Совой — ответ без браузера (план «Общение» §5 сценарий 5а), ссылка-контакт —
//  погашение в одно касание (сценарий 4).
//  Связи: CommunicationService (ссылка, погашение), CallEngine (`answer`), ContactsStore (метка), LinkInfo,
//  CallFailure+Display, IncomingLinkSheet.
//

import Foundation
import Observation

/// Модель листа ссылки, открытой снаружи.
@MainActor
@Observable
final class IncomingLinkViewModel {
    /// Состояние листа.
    enum Stage: Equatable {
        /// Узнаём, что за ссылка.
        case loading
        /// Звонок по ссылке.
        case call(LinkInfo)
        /// Приглашение в контакты.
        case contact(LinkInfo)
        /// Ссылка не действует или ошибка.
        case failed(String)
        /// Готово — лист закрывается (ответили, отклонили, контакт добавлен и назван).
        case done
    }

    /// Код ссылки.
    let code: String
    /// Состояние.
    private(set) var stage: Stage = .loading
    /// Идёт действие (ответ, погашение).
    private(set) var isBusy = false
    /// «Как записать?» после погашения.
    var namePrompt: InviteViewModel.NamePrompt?

    /// «Общение».
    private let service: CommunicationService
    /// Звонки.
    private let calls: CallEngine

    /// Модель по коду; без побочных эффектов (загрузка — `load`).
    init(code: String, service: CommunicationService, calls: CallEngine) {
        self.code = code
        self.service = service
        self.calls = calls
    }

    /// Модель над контейнером приложения.
    convenience init(container: AppContainer, code: String) {
        self.init(code: code, service: container.communication, calls: container.calls)
    }

    /// Заголовок по ссылке.
    var title: String {
        switch stage {
        case .call(let info): return info.fromLabel.map { L10n.Incoming.callTitle($0) } ?? L10n.Incoming.callTitleNoName
        case .contact(let info): return info.fromLabel.map { L10n.Incoming.contactTitle($0) } ?? L10n.Incoming.contactTitleNoName
        case .failed: return L10n.Incoming.failedTitle
        default: return L10n.Incoming.loading
        }
    }


    /// Узнаёт, что за ссылка.
    func load() async {
        do {
            // Ссылка глазами этого устройства.
            let info = try await service.link(code: code)
            switch info.kind {
            case .call:
                guard info.callID != nil, info.state != "ended" else { return stage = .failed(L10n.Call.failureCallEnded) }
                stage = .call(info)
            case .contact:
                stage = info.isRedeemed ? .failed(L10n.Invite.errorExpired) : .contact(info)
            }
        } catch {
            stage = .failed(CommunicationService.failure(error).inviteText)
        }
    }

    /// «Ответить»: звонок открывается на экране звонка, лист закрывается.
    func answer() async {
        guard case .call(let info) = stage, let callID = info.callID, !isBusy else { return }
        isBusy = true
        stage = .done
        await calls.answer(callID: callID, role: .calleeByLink, peerName: info.fromLabel)
        isBusy = false
    }

    /// «Отклонить»: звонящий узнаёт, что звонок отклонён.
    func decline() async {
        if case .call(let info) = stage, let callID = info.callID { await calls.decline(callID: callID) }
        stage = .done
    }

    /// «Добавить в контакты»: погашение и «Как записать?».
    func addContact() async {
        guard case .contact = stage, !isBusy else { return }
        isBusy = true
        defer { isBusy = false }
        do {
            let result = try await service.redeem(code: code, via: .link)
            namePrompt = InviteViewModel.NamePrompt(id: result.contact.id, suggestion: result.fromLabel ?? "")
        } catch {
            stage = .failed(CommunicationService.failure(error).inviteText)
        }
    }

    /// «Сохранить» имя нового контакта.
    func saveName(_ name: String, for contactID: String) {
        service.store.setLabel(name, for: contactID)
        namePrompt = nil
        stage = .done
    }
}
