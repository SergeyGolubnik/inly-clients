//
//  CallSetupViewModel.swift
//  Inly · Набор звонка · Модель экрана
//
//  Что делает: лист набора — «Как вас называть?», галочка «имя в превью» и главная кнопка «Отправить ссылку» или
//  «Позвонить».
//  Зачем: план «Общение» §5 сценарии 2, 5, 6. Выбора языков в листе нет: имя и превью — всё, что уходит в заявку.
//  Связи: CallEngine (`call`), ContactsStore (имя, превью), CallRequest, CallSetupSheet;
//  CallSetupViewModelTests.
//

import Foundation
import Observation

/// Модель листа набора.
@MainActor
@Observable
final class CallSetupViewModel {
    /// Кому звоним.
    let target: CallSetupTarget
    /// Показывать имя в превью ссылки.
    var showsNameInPreview: Bool {
        didSet { store.showsNameInPreview = showsNameInPreview }
    }
    /// Звонок создан — лист закрывается (экран звонка открывает MainTabView).
    private(set) var didStart = false
    /// Спросить «Как вас называть?» (звонок по ссылке, имени ещё нет; поле остаётся до закрытия листа).
    let asksName: Bool

    /// Звонки.
    private let calls: CallEngine
    /// Локальное имя.
    private let store: ContactsStore

    /// Модель над сервисами.
    init(target: CallSetupTarget, calls: CallEngine, store: ContactsStore) {
        self.target = target
        self.calls = calls
        self.store = store
        showsNameInPreview = store.showsNameInPreview
        asksName = target == .link && store.trimmedDisplayName == nil
    }

    /// Модель над контейнером приложения.
    convenience init(container: AppContainer, target: CallSetupTarget) {
        self.init(target: target, calls: container.calls, store: container.communication.store)
    }

    // MARK: - Состояние

    /// Заголовок листа.
    var title: String {
        switch target {
        case .link: return L10n.Call.setupTitleLink
        case .contact(_, let name, _): return L10n.Call.setupTitleContact(name)
        }
    }

    /// «Как вас называть?» — имя уходит в ссылку (`label`) и сохраняется для следующих приглашений.
    var displayName: String {
        get { store.displayName }
        set { store.displayName = newValue }
    }

    /// Звонок по ссылке (галочка «имя в превью» и кнопка «Отправить ссылку»).
    var isLink: Bool { target == .link }

    /// Главная кнопка.
    var primaryTitle: String { isLink ? L10n.Call.setupSendLink : isVideo ? L10n.Call.setupVideoCall : L10n.Call.setupCall }

    /// Видеозвонок контакту (камера с начала, план 2026-10-17-video-calls).
    var isVideo: Bool {
        if case .contact(_, _, let video) = target { return video }
        return false
    }

    // MARK: - Намерения

    /// Главная кнопка: создаёт звонок; лист закрывается сразу — дальше экран звонка.
    func start() async {
        // Куда звоним.
        let destination: CallRequest.Target
        switch target {
        case .link: destination = .link(code: nil)
        case .contact(let id, _, _): destination = .contact(id: id)
        }
        // Запрос звонка: имя — для страницы собеседника.
        var request = CallRequest(target: destination, label: store.trimmedDisplayName)
        request.previewName = showsNameInPreview
        request.video = isVideo
        didStart = true
        await calls.call(request)
    }
}
