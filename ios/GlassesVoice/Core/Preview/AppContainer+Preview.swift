//
//  AppContainer+Preview.swift
//  Inly · Ядро: превью (DEBUG)
//
//  Что делает: контейнер для холстов Xcode — настройки в отдельном наборе UserDefaults и секреты в памяти, сервер без
//  сети, микрофон без запроса, без Firebase и команд.
//  Зачем: `#Preview` каждого экрана (ADR-0009, решение 9) не ходит в сеть, не трогает микрофон и Keychain.
//  Связи: AppContainer, StubSessionClientFactory, InMemorySecureStore, PreviewMicrophonePermission.
//

#if DEBUG
import Foundation

/// Контейнер для холстов Xcode (DEBUG).
extension AppContainer {
    /// Имя набора UserDefaults превью (очищается при каждом создании).
    private static let previewSuite = "inly.preview"

    /// Контейнер превью.
    static func preview() -> AppContainer {
        // Отдельный набор UserDefaults, очищенный перед каждым превью.
        let defaults = UserDefaults(suiteName: previewSuite) ?? .standard
        defaults.removePersistentDomain(forName: previewSuite)
        // Настройки без Keychain.
        let settings = AppSettings(defaults: defaults, secureStore: InMemorySecureStore())
        // Контейнер без побочных эффектов.
        return AppContainer(mode: .preview, settings: settings, defaults: defaults,
                            clients: StubSessionClientFactory(), microphone: PreviewMicrophonePermission())
    }
}
#endif
