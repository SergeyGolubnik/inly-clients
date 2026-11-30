//
//  MessagesTuning.swift
//  Inly · Сервисы / Сообщения
//
//  Что делает: постоянные сообщений «Общения» — подпротокол канала устройства, размер порции ленты, паузы «печатает…»
//  и переподключения канала, предел истории на телефоне, запасной предел длины, набор быстрых реакций.
//  Зачем: 2.0-B, Ф9; числа, которые меняются с сервером (предел длины), приходят из `/v1/config` — здесь только
//  запасные значения (правило #8 CLAUDE.md).
//  Связи: MessagesService, MessagesStore, DeviceChannel, ContactChatViewModel.
//

import Foundation

/// Постоянные сообщений.
enum MessagesTuning {
    /// Подпротокол канала устройства `GET /v1/ws` (backend/API.md «Канал устройства»).
    static let deviceProtocol = "inly-device-v1"
    /// Записей ленты за запрос.
    static let feedPageLimit = 200
    /// Наибольшее число порций ленты за одну синхронизацию (защита от бесконечного цикла).
    static let feedMaxPages = 25
    /// «Печатает…» уходит не чаще раза в столько секунд.
    static let typingThrottle: TimeInterval = 3
    /// «Печатает…» собеседника гаснет без нового сигнала через столько секунд.
    static let typingTimeout: TimeInterval = 6
    /// Паузы переподключения канала устройства (последняя повторяется).
    static let reconnectDelays: [TimeInterval] = [1, 2, 4, 8, 15, 30]
    /// Сообщений в одном чате на телефоне (старые уходят).
    static let maxMessagesPerChat = 5000
    /// Запасной предел длины сообщения (истина — `limits.message_max_chars` из `/v1/config`).
    static let fallbackMaxChars = 2000
    /// Длина цитаты ответа и превью в строке чата (символов).
    static let quoteLength = 80
    /// Задержка записи истории на диск (с).
    static let saveDelay: TimeInterval = 0.5
    /// Быстрые реакции в меню сообщения (как в WhatsApp).
    static let reactions = ["👍", "❤️", "😂", "😮", "😢", "🙏"]
}
