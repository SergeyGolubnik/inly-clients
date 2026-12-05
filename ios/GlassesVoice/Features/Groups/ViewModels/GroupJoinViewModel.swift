//
//  GroupJoinViewModel.swift
//  Inly · Группы · Модель листа
//
//  Что делает: вступление в группу по коду ссылки `/g/<код>` (C-0051): превью названия и числа участников;
//  я уже в группе — «Открыть чат», иначе «Вступить» → «вступил» (чат группы) или «заявка отправлена»;
//  отказы — «Ссылка недействительна», «Не больше 50 участников», нет связи.
//  Зачем: вступление по ссылке — без серверных знаний во вью (ADR-0009); чат откроет H-0079.
//  Связи: GroupsService (`preview`, `join`), GroupInvitePreview, GroupJoin, GroupFailure; GroupJoinSheet,
//  CommunicationViewModel.groupCreated.
//

import Foundation
import Observation

/// Модель листа вступления в группу по ссылке.
@MainActor
@Observable
final class GroupJoinViewModel {
    /// Состояние листа.
    enum Stage: Equatable {
        /// Узнаём, что за ссылка.
        case loading
        /// Превью группы: название, участники, вступление.
        case invite(GroupInvitePreview)
        /// Заявка отправлена и ждёт админа.
        case pending
        /// Ссылка не действует или отказ сервера.
        case failed(String)
    }

    /// Код ссылки.
    let code: String
    /// Состояние листа.
    private(set) var stage: Stage = .loading
    /// Идёт действие (вступление).
    private(set) var isBusy = false

    /// Группы.
    private let groups: GroupsService
    /// Куда отдать id группы, чат которой открыть.
    private let onOpened: (String) -> Void

    /// Модель по коду; без побочных эффектов (загрузка — `load`).
    init(code: String, groups: GroupsService, onOpened: @escaping (String) -> Void) {
        self.code = code
        self.groups = groups
        self.onOpened = onOpened
    }

    /// Модель над контейнером; nil — группы выключены, листа нет.
    convenience init?(container: AppContainer, code: String, onOpened: @escaping (String) -> Void) {
        guard let groups = container.messages.groups else { return nil }
        self.init(code: code, groups: groups, onOpened: onOpened)
    }

    /// Заголовок листа: название группы, «Вступить в группу», «Загрузка…» или «Ссылка недействительна».
    var title: String {
        switch stage {
        case .invite(let preview): return preview.title.isEmpty ? L10n.Groups.joinTitle : preview.title
        case .loading: return L10n.Groups.joinTitle
        case .pending, .failed: return L10n.Groups.joinTitle
        }
    }

    /// Подпись: «N участников» у превью; nil — пока не знаем или заявка ждёт.
    var membersText: String? {
        guard case .invite(let preview) = stage else { return nil }
        return L10n.Groups.memberCount(preview.memberCount)
    }

    /// Я уже в группе — кнопка «Открыть чат».
    var isMember: Bool {
        guard case .invite(let preview) = stage else { return false }
        return preview.member
    }

    /// Узнать, куда зовёт ссылка.
    func load() async {
        stage = .loading
        do {
            stage = .invite(try await groups.invitePreview(code: code))
        } catch {
            stage = .failed(GroupFailure.text(error))
        }
    }

    /// «Вступить»: вступил — открыть чат группы, заявка — «админ скоро ответит».
    func join() async {
        guard case .invite = stage, !isBusy else { return }
        isBusy = true
        defer { isBusy = false }
        do {
            switch try await groups.join(code: code) {
            case .joined(let groupID): onOpened(groupID)
            case .pending: stage = .pending
            }
        } catch {
            stage = .failed(GroupFailure.text(error))
        }
    }

    /// «Открыть чат»: я уже участник — открыть чат группы.
    func openChat() {
        guard case .invite(let preview) = stage else { return }
        onOpened(preview.groupID)
    }
}

