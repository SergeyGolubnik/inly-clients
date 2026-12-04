//
//  RecoveryRestoreViewModel.swift
//  Inly · Резервная фраза · Восстановление
//
//  Что делает: ведёт восстановление учётной записи по 12 словам — поля с номерами, вставка всей фразы в первое поле,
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
    /// Двенадцать слов фразы, пустое поле — не введено.
    var words: [String] = Array(repeating: "", count: RecoveryPhrase.wordCount)
    /// Поле с ошибкой (слова нет в словаре); nil — нет.
    private(set) var errorField: Int?
    /// Сообщение под полями; nil — нет.
    private(set) var message: String?
    /// Идёт восстановление на сервере.
    private(set) var isBusy = false
    /// Учётная запись восстановлена: предложение записать новую фразу.
    private(set) var isDone = false
    /// Открыт поток создания новой фразы.
    private(set) var isCreating = false
    /// Поток создания новой фразы после восстановления.
    private(set) var create: RecoveryCreateViewModel

    /// Куда отправлять фразу и откуда брать новую.
    @ObservationIgnored private let provider: RecoveryProviding

    /// Модель над сервисом резервной фразы.
    init(provider: RecoveryProviding) {
        self.provider = provider
        create = RecoveryCreateViewModel(provider: provider)
    }

    /// Модель над контейнером приложения.
    convenience init(container: AppContainer) {
        self.init(provider: container.recovery)
    }

    /// Подсказка слов под полем `index`: что ещё есть в словаре с таким началом.
    func suggestion(at index: Int) -> String? {
        guard words.indices.contains(index) else { return nil }
        let hints = RecoveryPhrase.suggestions(words[index])
        return hints.isEmpty ? nil : hints.joined(separator: ", ")
    }

    /// Слово изменилось: снять ошибку и разнести по полям фразу целиком, если её вставили в одно поле.
    func wordChanged(at index: Int) {
        errorField = nil
        message = nil
        guard words.indices.contains(index) else { return }
        // Слова, разделённые пробелами или запятыми: вставка целой фразы в первое поле.
        let parts = words[index].lowercased().split(whereSeparator: { $0.isWhitespace || $0 == "," }).map(String.init)
        guard parts.count >= RecoveryPhrase.wordCount else { return }
        words = Array(parts.prefix(RecoveryPhrase.wordCount))
    }

    /// «Восстановить»: проверить фразу на телефоне и отправить её на сервер.
    func restore() async {
        guard !isBusy, !isDone else { return }
        errorField = nil
        switch RecoveryPhrase.check(words) {
        case .valid:
            break
        case .wrongCount:
            message = L10n.Recovery.restoreErrorCount
            return
        case let .unknownWord(index):
            errorField = index
            message = L10n.Recovery.restoreErrorWord(index + 1)
            return
        case .badChecksum:
            message = L10n.Recovery.restoreErrorChecksum
            return
        }
        isBusy = true
        do {
            try await provider.recover(words: words)
            words = Array(repeating: "", count: RecoveryPhrase.wordCount)
            message = nil
            isDone = true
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
