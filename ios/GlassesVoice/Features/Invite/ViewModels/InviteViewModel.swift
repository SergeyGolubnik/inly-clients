//
//  InviteViewModel.swift
//  Inly · Приглашение · Модель экрана
//
//  Что делает: лист «Добавить контакт». «Мой QR»: одноразовое «Как вас называть?», приглашение, QR, код «XXXX-XXXX»,
//  «Поделиться ссылкой» с текстом приглашения; пока лист открыт — раз в несколько секунд узнаёт, погашен ли код
//  (тогда «Как записать?» и новый код).
//  «Сканировать»: камера или ручной код → погашение → «Как записать?» с именем пригласившего.
//  Зачем: обмен QR в обе стороны (план «Общение» §5 сценарий 4); метка контакта — только на этом iPhone.
//  Связи: CommunicationService (приглашение, ссылка, погашение), ContactsStore (имя, метки), QRScanner,
//  InviteLinkParser, CallShareText, CallFailure+Display, InviteSheet, ContactNameSheet.
//

import Foundation
import Observation
import UIKit

/// Модель листа «Добавить контакт».
@MainActor
@Observable
final class InviteViewModel {
    /// Контакт, которому нужно задать имя («Как записать?»).
    struct NamePrompt: Identifiable, Equatable {
        /// Id контакта.
        let id: String
        /// Предложенное имя (имя пригласившего) или пусто.
        let suggestion: String
    }

    /// Открытая вкладка.
    var tab: InviteTab = .myQR {
        didSet { tabChanged() }
    }
    /// Текущее приглашение.
    private(set) var ticket: InviteTicket?
    /// Создаётся приглашение.
    private(set) var isCreating = false
    /// Ошибка «Моего QR» или погашения.
    private(set) var errorText: String?

    /// Имя уже подтверждено «Продолжить» (поле больше не показывается).
    private(set) var nameConfirmed: Bool
    /// Ручной ввод кода.
    var manualCode = ""
    /// Идёт погашение.
    private(set) var isRedeeming = false
    /// Доступ к камере сканера.
    private(set) var cameraAccess: QRScanner.Access = .unknown
    /// «Как записать?» для нового контакта.
    var namePrompt: NamePrompt?
    /// Лист «Поделиться».
    var showsShareSheet = false
    /// «Мои приглашения» открыт: push внутри этого листа (второй лист iOS молча не показывает — ERR-0018).
    var showsInviteList = false
    /// Список действующих приглашений — один на лист.
    let inviteList: InviteListViewModel

    /// «Общение».
    private let service: CommunicationService
    /// Фото профиля (своё — над QR, Ф9c часть 2); nil — тесты без фото.
    private let avatars: AvatarStore?
    /// Сканер камеры.
    let scanner = QRScanner()
    /// Пауза между проверками «код погашен?» (секунды).
    static let redemptionPollSeconds: UInt64 = 3

    /// Модель над сервисом; без побочных эффектов (приглашение — `onAppear`).
    init(service: CommunicationService, avatars: AvatarStore? = nil) {
        self.service = service
        self.avatars = avatars
        nameConfirmed = service.store.trimmedDisplayName != nil
        inviteList = InviteListViewModel(service: service)
        // Отозвали код, который сейчас на «Моём QR», — прежняя ссылка и QR больше не работают: новый код.
        inviteList.onRevoked = { [weak self] code in self?.inviteRevoked(code: code) }
    }

    /// Модель над контейнером приложения.
    convenience init(container: AppContainer) {
        self.init(service: container.communication, avatars: container.avatars)
    }

    // MARK: - «Мой QR»

    /// Спросить «Как вас называть?» до первого приглашения.
    var asksName: Bool { !nameConfirmed }

    /// «Как вас называть?».
    var displayName: String {
        get { service.store.displayName }
        set { service.store.displayName = newValue }
    }

    /// Своё фото над QR (как увидит собеседник); nil — инициалы.
    var myPhoto: UIImage? { avatars?.myImage }

    /// Инициалы имени для кружка без фото.
    var myInitials: String { InlyAvatar.initials(of: service.store.trimmedDisplayName ?? "") }


    /// Код для ручного ввода «Код: XXXX-XXXX».
    var codeText: String? { ticket.map { L10n.Invite.myQRCode($0.displayCode) } }

    /// Что отправить: текст приглашения со ссылкой.
    var shareItems: [Any] {
        guard let ticket else { return [] }
        return [CallShareText.contact(ticket.url, language: CallLanguageCatalog.interfaceLanguage)]
    }

    /// Появление листа: приглашение, если имя уже есть.
    func onAppear() async {
        guard nameConfirmed, ticket == nil else { return }
        await createInvite()
    }

    /// «Продолжить» после имени.
    func confirmName() async {
        nameConfirmed = true
        await createInvite()
    }


    /// «Отправить из контактов»: выбор контакта iPhone и «Сообщения» с приглашением (план §5 сценарий 4).
    var showsContactSender = false

    /// Текст приглашения для «Сообщений» (со ссылкой).
    var contactMessageText: String {
        ticket.map { CallShareText.contact($0.url, language: CallLanguageCatalog.interfaceLanguage) } ?? ""
    }

    /// «Отправить из контактов» есть: приглашение готово и это устройство шлёт сообщения.
    var canSendToContact: Bool { ticket != nil && InlyContactMessageSender.canSendText }

    /// «Отправить из контактов».
    func sendToContact() {
        guard ticket != nil else { return }
        showsContactSender = true
    }

    /// «Сообщения» закрыты (результат отправки приглашения экрану больше не нужен).
    func contactMessageFinished(_ result: InlyContactMessageSender.Result) {
    }

    /// «Мои приглашения»: список действующих кодов с отзывом.
    func openInviteList() {
        showsInviteList = true
    }

    /// Отозвали код: если это код «Моего QR» — прежние ссылка и QR не работают, создаём новый.
    func inviteRevoked(code: String) {
        guard ticket?.code == code else { return }
        ticket = nil
        // Отдельной задачей: смена `ticket` отменяет `.task` вью, запрос ушёл бы отменённым (ERR-0235).
        Task { [weak self] in await self?.createInvite() }
    }

    /// «Поделиться ссылкой».
    func share() {
        guard ticket != nil else { return }
        showsShareSheet = true
    }

    /// Лист «Поделиться» закрыт (`nil` — отменили).
    func shared(channel: String?) {
    }

    /// Код для «Моего QR»: живой переиспользуется, иначе создаётся новый.
    private func createInvite() async {
        guard !isCreating else { return }
        isCreating = true
        defer { isCreating = false }
        do {
            // Язык в приглашении не передаём (ADR-025): сервер сам решает, на каком языке показать страницу.
            let fresh = try await service.inviteForMyQR()
            // Личная ссылка: кто добавился до открытия экрана — уже известен, «Как записать?» не для него.
            if fresh.reusable { seenContactID = (try? await service.link(code: fresh.code))?.contactID }
            ticket = fresh
            errorText = nil
        } catch {
            errorText = CommunicationService.failure(error).displayText
        }
    }

    /// Последний добавившийся по личной ссылке, о котором уже знаем (C-0018).
    private var seenContactID: String?

    /// Пока открыт «Мой QR»: код погашен — «Как записать?» и новый код (вью зовёт в `.task(id:)` по коду).
    func watchRedemption() async {
        while !Task.isCancelled, tab == .myQR, let code = ticket?.code {
            try? await Task.sleep(nanoseconds: Self.redemptionPollSeconds * 1_000_000_000)
            guard !Task.isCancelled, ticket?.code == code, let info = try? await service.link(code: code) else { continue }
            if info.reusable {
                // Личная ссылка не гаснет: новый добавившийся виден по смене contact_id, код остаётся.
                guard let contactID = info.contactID, contactID != seenContactID else { continue }
                seenContactID = contactID
                namePrompt = NamePrompt(id: contactID, suggestion: "")
                Task { [weak self] in await self?.service.refresh() }
                continue
            }
            guard info.isRedeemed else { continue }
            if let contactID = info.contactID { namePrompt = NamePrompt(id: contactID, suggestion: "") }
            ticket = nil
            // Новый код — отдельной задачей: `ticket = nil` меняет id `.task` вью и отменяет эту, запросы ушли бы
            // отменёнными («Нет связи», список не загрузился — ERR-0235).
            Task { [weak self] in
                await self?.service.refresh()
                await self?.createInvite()
            }
            return
        }
    }

    // MARK: - «Сканировать»

    /// Смена вкладки: камера только на «Сканировать».
    private func tabChanged() {
        if tab == .scan {
            Task { await startScanner() }
        } else {
            scanner.stop()
        }
    }

    /// Разрешение камеры и запуск.
    func startScanner() async {
        scanner.onCode = { [weak self] text in Task { await self?.scanned(text) } }
        cameraAccess = await scanner.prepare()
        if cameraAccess == .granted { scanner.start() }
    }

    /// Лист закрыт.
    func onDisappear() {
        scanner.stop()
    }

    /// Камера распознала текст.
    func scanned(_ text: String) async {
        guard let code = InviteLinkParser.code(fromText: text) else {
            errorText = L10n.Invite.scanInvalid
            return
        }
        await redeem(code, via: .qr)
    }

    /// «Добавить» по ручному коду.
    func addByCode() async {
        guard let code = InviteLinkParser.code(fromText: manualCode) else {
            errorText = L10n.Invite.scanInvalid
            return
        }
        await redeem(code, via: .manualCode)
    }

    /// Ручной код похож на код (кнопка «Добавить» доступна).
    var canAddByCode: Bool { InviteLinkParser.code(fromText: manualCode) != nil && !isRedeeming }

    /// Гасит код: контакт появляется у обоих, затем «Как записать?».
    private func redeem(_ code: String, via: CommunicationService.RedeemVia) async {
        guard !isRedeeming else { return }
        isRedeeming = true
        defer { isRedeeming = false }
        scanner.stop()
        do {
            let result = try await service.redeem(code: code, via: via)
            errorText = nil
            manualCode = ""
            namePrompt = NamePrompt(id: result.contact.id, suggestion: result.fromLabel ?? "")
        } catch {
            errorText = CommunicationService.failure(error).inviteText
            if tab == .scan, cameraAccess == .granted { scanner.start() }
        }
    }

    /// «Сохранить» имя нового контакта.
    func saveName(_ name: String, for contactID: String) {
        service.store.setLabel(name, for: contactID)
        namePrompt = nil
    }
}
