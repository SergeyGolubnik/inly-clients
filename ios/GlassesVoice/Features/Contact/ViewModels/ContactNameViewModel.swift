//
//  ContactNameViewModel.swift
//  Inly · Контакт · Модель «Как записать?»
//
//  Что делает: черновик имени контакта (предзаполнен именем пригласившего) и сохранение через замыкание владельца.
//  Зачем: лист не знает, куда сохраняется метка (ContactsStore через InviteViewModel / ContactDetailViewModel).
//  Связи: ContactNameSheet.
//

import Foundation
import Observation

/// Модель листа «Как записать?».
@MainActor
@Observable
final class ContactNameViewModel {
    /// Черновик имени.
    var name: String

    /// Сохранение имени.
    @ObservationIgnored private let saver: (String) -> Void

    /// Модель с предложенным именем и сохранением.
    init(suggestion: String, save: @escaping (String) -> Void) {
        name = suggestion
        saver = save
    }

    /// Сохраняет имя (пустое — метка стирается, контакт показывается как «Контакт Inly»).
    func save() {
        saver(name)
    }
}
