//
//  FakeCallTransport.swift
//  Inly · Тесты звонков
//
//  Что делает: сокет сигналинга без сети — запоминает подключения и отправленные кадры; тест сам «открывает» сокет,
//  присылает JSON, закрывает с кодом.
//  Зачем: CallSignalClient и CallEngine проверяются без сервера (план «Общение», §11).
//  Связи: CallSignalTransport; тесты CallSignalClientTests, CallEngineTests.
//

import Foundation
@testable import GlassesVoice

/// Сокет сигналинга для тестов.
@MainActor
final class FakeCallTransport: CallSignalTransport {
    /// Колбэк открытия.
    var onOpen: (() -> Void)?
    /// Колбэк текстового кадра.
    var onText: ((String) -> Void)?
    /// Колбэк закрытия.
    var onClose: ((Int, String) -> Void)?
    /// Подключения: адрес и токен.
    private(set) var connects: [(url: URL, token: String)] = []
    /// Отправленные текстовые кадры.
    private(set) var texts: [String] = []
    /// Закрыт нами.
    private(set) var closed = false

    /// Запоминает подключение.
    func connect(url: URL, token: String) { connects.append((url, token)); closed = false }
    /// Запоминает текстовый кадр.
    func sendText(_ text: String) { texts.append(text) }
    /// Отмечает закрытие.
    func close() { closed = true }

    /// Сервер принял подключение.
    func open() { onOpen?() }
    /// Сервер прислал JSON.
    func deliver(_ object: [String: Any]) {
        guard let data = try? JSONSerialization.data(withJSONObject: object), let text = String(data: data, encoding: .utf8) else { return }
        onText?(text)
    }
    /// Сокет закрылся с кодом.
    func drop(code: Int, reason: String = "") { onClose?(code, reason) }
    /// Типы отправленных команд по порядку.
    var commandTypes: [String] {
        texts.compactMap { text in
            (try? JSONSerialization.jsonObject(with: Data(text.utf8)) as? [String: Any])?["type"] as? String
        }
    }
}
