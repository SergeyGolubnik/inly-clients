//
//  GroupCallViewModel.swift
//  Inly · Групповой звонок · Модель экрана
//
//  Что делает: экран группового звонка (C-0071, ADR-078): название группы и «N участников» (при входе — «Подключение…»),
//  плитки сетки (я первым, за мной участники комнаты), имена по меткам моих контактов, «говорит», микрофон и камера
//  каждого, «Подключается…» до ключа кадров; кнопки микрофона, камеры, смены камеры, динамика и «Выйти»; отказы
//  «В звонке уже 6 человек» и «Не удалось подключиться к звонку»; окно закрывается, когда звонка нет.
//  Зачем: экран не знает LiveKit и не решает, кто в звонке — состояние движка (GroupCallManager) и каталог групп уже всё
//  знают (ADR-0009): модель не копирует состояние, а вычисляет его поверх них.
//  Связи: GroupCallManager (состояние, микрофон, камера, выход), GroupsService (название и состав), метки контактов
//  (ContactChatViewModel.senderTitle — тот же порядок имён); GroupCallScreen, MainTabView (окно звонка); аналог на
//  Android — GroupCallViewModel.kt.
//

import Foundation
import Observation

/// Модель экрана группового звонка.
@MainActor
@Observable
final class GroupCallViewModel {
    /// Плитка сетки: я (`identity == nil`) или участник комнаты.
    struct Tile: Equatable, Identifiable {
        /// Ключ списка: identity участника, у меня — «me».
        let id: String
        /// Участник комнаты `<member_id>:<device_no>`; nil — я.
        let identity: String?
        /// Имя: «Вы», метка моего контакта или «Участник».
        let name: String
        /// Инициалы для круга без камеры.
        let initials: String
        /// Камера включена (рисуем видео).
        let video: Bool
        /// Говорит сейчас.
        let speaking: Bool
        /// Микрофон включён.
        let micOn: Bool
        /// Его ключ кадров у меня есть; false — «Подключается…».
        let secured: Bool
    }

    /// Отказ «в комнате уже предел участников» (`409 group_call_full`).
    private static let fullError = "group_call_full"

    /// Ключ моего места в сетке (`identity` у меня нет).
    private static let myID = "me"

    /// Менеджер звонка: состояние кнопок и видеодорожки плиток.
    @ObservationIgnored let manager: GroupCallManager
    /// Каталог групп: название и состав; nil — сборка без групп.
    @ObservationIgnored private let groups: GroupsService?
    /// Метки моих контактов по `contact_id`.
    @ObservationIgnored private let labels: (String) -> String?

    /// Модель над менеджером звонка.
    init(manager: GroupCallManager, groups: GroupsService? = nil, labels: @escaping (String) -> String? = { _ in nil }) {
        self.manager = manager
        self.groups = groups
        self.labels = labels
    }

    /// Модель над контейнером приложения: звонки, группы и метки контактов.
    convenience init(container: AppContainer) {
        self.init(manager: container.groupCalls.manager, groups: container.messages.groups,
                  labels: { container.communication.store.label(for: $0) })
    }

    // MARK: - Шапка

    /// Заголовок: название группы; каталог её не знает — «Без названия».
    var title: String {
        let known = groupEntry?.group.title.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        return known.isEmpty ? L10n.Groups.chatUntitled : known
    }

    /// Подпись: «Подключение…» при входе, иначе «N участников» (N — участники комнаты и я).
    var subtitle: String {
        manager.phase == .connecting ? L10n.Call.stateConnecting : L10n.Groups.memberCount(membersCount)
    }

    /// Сколько нас в звонке: участники комнаты и я.
    var membersCount: Int { manager.participants.count + 1 }

    // MARK: - Сетка

    /// Плитки сетки: я первым, за мной участники комнаты в порядке менеджера.
    var tiles: [Tile] {
        Self.tiles(participants: manager.participants, call: manager.call, entry: groupEntry, labels: labels,
                   micOn: manager.micOn, cameraOn: manager.cameraOn)
    }

    /// Колонок в сетке: одна-две плитки — столбец, дальше две (2×2 и 2×3, ADR-078 п.8).
    var columns: Int { Self.columns(count: tiles.count) }

    /// Плитки по участникам комнаты `participants`: я первым, дальше участники (до предела комнаты).
    static func tiles(participants: [GroupCallManager.Participant], call: GroupCallInfo?, entry: GroupEntry?,
                      labels: (String) -> String?, micOn: Bool, cameraOn: Bool) -> [Tile] {
        // Моя плитка: «Вы», моё видео и мой микрофон.
        var tiles = [Tile(id: myID, identity: nil, name: L10n.Groups.memberMe, initials: InlyAvatar.initials(of: L10n.Groups.memberMe),
                          video: cameraOn, speaking: false, micOn: micOn, secured: true)]
        // Участники: в комнате не больше предела звонка, минус я.
        let limit = (call?.maxParticipants ?? GroupCallInfo.max) - 1
        for participant in participants.prefix(limit) {
            // Метка моего контакта: участник группы может быть моим контактом (protocol/groups.md).
            let label = entry?.member(participant.memberID)?.contactID.flatMap(labels)
            let written = label?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
            let name = written.isEmpty ? L10n.Groups.memberUnknown : written
            tiles.append(Tile(id: participant.identity, identity: participant.identity, name: name,
                              initials: InlyAvatar.initials(of: name), video: participant.cameraOn, speaking: participant.speaking,
                              micOn: participant.micOn, secured: participant.secured))
        }
        return tiles
    }

    /// Колонок для `count` плиток: 1–2 — столбец, 3–6 — две колонки.
    static func columns(count: Int) -> Int { count <= 2 ? 1 : 2 }

    // MARK: - Показ и ошибки

    /// Показывать ли окно звонка: подключаюсь или в звонке; или вход не удался и отказ ещё не закрыли.
    /// Конец звонка (`group_call_ended`) ошибкой не считается — окно закрывается само, как на Android.
    var isPresented: Bool { manager.busy || (manager.phase == .ended && errorText != nil) }

    /// Текст отказа: «В звонке уже 6 человек», «Не удалось подключиться к звонку»; конец звонка — без текста.
    var errorText: String? { Self.errorText(for: manager.error) }

    /// Текст отказа по коду ошибки менеджера; nil — ошибки нет или звонок кончился сам.
    static func errorText(for code: String?) -> String? {
        guard let code, code != GroupCallManager.endedError else { return nil }
        return code == fullError ? L10n.GroupCall.full : L10n.GroupCall.failed
    }

    // MARK: - Кнопки

    /// Микрофон включить или выключить.
    func toggleMic() { manager.setMicrophone(!manager.micOn) }

    /// Камера включить или выключить.
    func toggleCamera() { manager.setCamera(!manager.cameraOn) }

    /// Передняя ↔ задняя камера.
    func switchCamera() { manager.switchCamera() }

    /// Динамик ↔ трубка.
    func toggleSpeaker() { manager.setSpeaker(!manager.speakerOn) }

    /// «Выйти»: выход из звонка — фаза «закончился», окно закрывается.
    func leave() { Task { await manager.leave() } }

    /// Окно отказа закрыто: менеджер снова «не в звонке».
    func close() { manager.dismissEnded() }

    // MARK: - Значения менеджера

    /// Микрофон включён.
    var micOn: Bool { manager.micOn }

    /// Камера включена.
    var cameraOn: Bool { manager.cameraOn }

    /// Звук в динамик.
    var speakerOn: Bool { manager.speakerOn }

    /// Группа звонка в каталоге: название и состав.
    private var groupEntry: GroupEntry? {
        guard let groupID = manager.call?.groupID else { return nil }
        return groups?.find(groupID)
    }
}
