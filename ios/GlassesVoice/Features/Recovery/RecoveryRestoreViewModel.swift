//
//  RecoveryRestoreViewModel.swift
//  Inly · Резервная фраза · Восстановление
//
//  Что делает: ведёт восстановление учётной записи по 12 словам — одно поле на всю фразу,
//  проверка слов на телефоне (`RecoveryPhrase.check`), отправка на сервер, тексты отказов и шаг «запишите новую».
//  Зачем: на сервер уходит только верная фраза (C-0050, ADR-069, protocol/recovery.md); после успеха прежняя фраза
//  погашена — человеку предложено записать новую.
//  Связи: RecoveryProviding, RecoveryCreateViewModel, RecoveryRestoreScreen; RecoveryViewModelTests. Аналог на
//  Android — RecoveryRestoreViewModel.kt.
//

import Foundation
import Observation

/// Состояние и команды восстановления по фразе.
@MainActor
@Observable
final class RecoveryRestoreViewModel {
    /// Фраза как введена: 12 слов через пробел, запятую или с новой строки.
    var phrase = ""
    /// Сообщение под полем; nil — нет.
    private(set) var message: String?
    /// Идёт восстановление на сервере.
    private(set) var isBusy = false
    /// Учётная запись восстановлена: предложение записать новую фразу.
    private(set) var isDone = false
    /// Аккаунт вернулся без фразы: записанные слова продолжают работать (C-0125).
    private(set) var isAutomatic = false
    /// Открыт поток создания новой фразы.
    private(set) var isCreating = false
    /// Поток создания новой фразы после восстановления.
    private(set) var create: RecoveryCreateViewModel

    /// Куда отправлять фразу и откуда брать новую.
    @ObservationIgnored private let provider: RecoveryProviding

    /// Возврат без фразы; nil — его нет.
    @ObservationIgnored private let auto: AutoRestoring?

    /// Модель над сервисом резервной фразы.
    init(provider: RecoveryProviding, auto: AutoRestoring? = nil) {
        self.provider = provider
        self.auto = auto
        create = RecoveryCreateViewModel(provider: provider)
    }

    /// Модель над контейнером приложения.
    convenience init(container: AppContainer) {
        self.init(provider: container.recovery)
    }

    /// Слова введённой фразы.
    private var words: [String] {
        phrase.lowercased().split(whereSeparator: { $0.isWhitespace || $0 == "," }).map(String.init)
    }

    /// Фраза изменилась: прежнее сообщение снимается.
    func phraseChanged() {
        message = nil
    }

    /// «Восстановить»: проверить фразу на телефоне и отправить её на сервер.
    func restore() async {
        guard !isBusy, !isDone else { return }
        let words = words
        switch RecoveryPhrase.check(words) {
        case .valid:
            break
        case .wrongCount:
            message = L10n.Recovery.restoreErrorCount
            return
        case let .unknownWord(index):
            message = L10n.Recovery.restoreErrorWord(index + 1)
            return
        case .badChecksum:
            message = L10n.Recovery.restoreErrorChecksum
            return
        }
        isBusy = true
        do {
            try await provider.recover(words: words)
            phrase = ""
            message = nil
            isDone = true
        } catch let failure as RecoveryFailure {
            message = text(for: failure)
        } catch {
            message = L10n.Recovery.restoreErrorNetwork
        }
        isBusy = false
    }

    /// «Вернуть аккаунт»: вводить ничего не нужно.
    func returnAccount(_ key: AutoKey) async {
        guard let auto, !isBusy, !isDone else { return }
        isBusy = true
        message = nil
        do {
            try await auto.recover(key)
            isAutomatic = true
            isDone = true
        } catch RecoveryFailure.invalid {
            message = L10n.Recovery.autoStale
        } catch let failure as RecoveryFailure {
            message = text(for: failure)
        } catch {
            message = L10n.Recovery.restoreErrorNetwork
        }
        isBusy = false
    }

    /// «Записать новую»: открыть поток создания фразы (тот же, что в Настройках).
    func startCreate() {
        create.begin()
        isCreating = true
    }

    /// Поток создания закрыт; `true` — фраза создана и учётную запись можно оставить.
    func finishCreate() -> Bool {
        let created = create.step == .done
        isCreating = false
        create.reset()
        return created
    }

    /// Текст отказа сервера.
    private func text(for failure: RecoveryFailure) -> String {
        switch failure {
        case .invalid: L10n.Recovery.restoreErrorInvalid
        case .rateLimited: L10n.Recovery.restoreErrorRateLimited
        case .badPhrase, .failed: L10n.Recovery.restoreErrorNetwork
        }
    }
}
