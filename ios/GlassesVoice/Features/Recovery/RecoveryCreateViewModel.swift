//
//  RecoveryCreateViewModel.swift
//  Inly · Резервная фраза · Создание
//
//  Что делает: ведёт поток создания фразы — пояснение, 12 слов, проверка трёх случайных слов, запись фразы на сервер
//  и «Готово»; слова живут только здесь и стираются при уходе.
//  Зачем: сервер узнаёт фразу лишь после того, как человек проверил, что записал её (C-0050, ADR-069); пока слова на
//  экране, содержимое скрыто при записи экрана и неактивной сцене.
//  Связи: RecoveryProviding, RecoveryCreateStep, RecoveryCreateScreen, SettingsRecoverySection;
//  RecoveryViewModelTests. Аналог на Android — RecoveryCreateViewModel.kt.
//

import Foundation
import Observation

/// Состояние и команды создания резервной фразы.
@MainActor
@Observable
final class RecoveryCreateViewModel {
    /// Текущий шаг потока.
    private(set) var step: RecoveryCreateStep = .intro
    /// Двенадцать слов фразы; пусто вне показа.
    private(set) var words: [String] = []
    /// Номера трёх слов проверки (с 0), по возрастанию.
    private(set) var checkIndexes: [Int] = []
    /// Введённые слова проверки: три поля, по порядку `checkIndexes`.
    var entries: [String] = ["", "", ""]
    /// Ошибка проверки или записи; nil — нет.
    private(set) var message: String?
    /// Идёт запись фразы на сервер.
    private(set) var isBusy = false

    /// Слов проверки: три случайных номера.
    private static let verificationCount = 3

    /// Откуда брать фразу и куда её записывать.
    @ObservationIgnored private let provider: RecoveryProviding

    /// Модель над сервисом резервной фразы.
    init(provider: RecoveryProviding) {
        self.provider = provider
    }

    /// Слова фразы на экране — содержимое нужно скрывать от записи экрана.
    var isProtected: Bool { step == .words || step == .check }

    /// Номера слов проверки для пояснения: «3, 7, 9».
    var checkIndexesText: String {
        checkIndexes.map { String($0 + 1) }.joined(separator: ", ")
    }

    /// Начать поток заново: новая фраза, три случайных слова проверки и шаг «пояснение».
    func begin() {
        words = provider.newPhrase()
        checkIndexes = Array(0 ..< RecoveryPhrase.wordCount).shuffled().prefix(Self.verificationCount).sorted()
        entries = Array(repeating: "", count: checkIndexes.count)
        message = nil
        isBusy = false
        step = .intro
    }

    /// «Далее» с пояснения: показать слова (фраза создаётся здесь, если поток открыли не через `begin()`).
    func showWords() {
        if words.isEmpty { begin() }
        step = .words
    }

    /// «Далее» со слов: перейти к проверке трёх слов.
    func showCheck() {
        guard step == .words, words.count == RecoveryPhrase.wordCount else { return }
        message = nil
        step = .check
    }

    /// Подсказка слов под полем проверки: что ещё есть в словаре с таким началом.
    func suggestion(at slot: Int) -> String? {
        guard entries.indices.contains(slot) else { return nil }
        let hints = RecoveryPhrase.suggestions(entries[slot])
        return hints.isEmpty ? nil : hints.joined(separator: ", ")
    }

    /// «Проверить»: верные три слова записывают фразу на сервер, неверное — сообщение и повтор.
    func submit() async {
        guard !isBusy, step == .check else { return }
        // Первое неверное слово: подсветить его номер и не трогать сервер.
        for (slot, index) in checkIndexes.enumerated() where !matches(slot: slot, index: index) {
            message = L10n.Recovery.createCheckError(index + 1)
            return
        }
        isBusy = true
        do {
            try await provider.enable(words: words)
            message = nil
            isBusy = false
            step = .done
        } catch {
            message = L10n.Recovery.createCheckFailed
            isBusy = false
        }
    }

    /// Стереть фразу и вернуть поток в начало: вызывается при закрытии экрана.
    func reset() {
        words = []
        checkIndexes = []
        entries = Array(repeating: "", count: 3)
        message = nil
        isBusy = false
        step = .intro
    }

    /// Слово в поле проверки совпадает со словом фразы.
    private func matches(slot: Int, index: Int) -> Bool {
        guard entries.indices.contains(slot), words.indices.contains(index) else { return false }
        return entries[slot].trimmingCharacters(in: .whitespacesAndNewlines).lowercased() == words[index]
    }
}
