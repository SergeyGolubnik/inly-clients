//
//  BackendEndpoint.swift
//  Inly · Сервер Inly (iPhone и часы)
//
//  Что делает: пути API сервера Inly относительно его адреса и таймаут HTTP-запроса.
//  Зачем: пути были строками в каждом методе клиента; значения — байт в байт как в backend/lib/app.mjs.
//  Связи: BackendSessionClient; backend/server.mjs, backend/lib/app.mjs.
//

import Foundation

/// Пути API сервера Inly.
enum BackendEndpoint {
    /// Выпуск короткоживущего ключа Realtime (разговор, перевод, расшифровка).
    static let session = "session"
    /// Вход по ключу: одноразовый challenge (C-0009).
    static let authChallenge = "v1/auth/challenge"
    /// Вход по ключу: регистрация нового устройства.
    static let authRegister = "v1/auth/register"
    /// Вход по ключу: новый токен известного устройства.
    static let authToken = "v1/auth/token"
    /// Отчёт о расходе сессии.
    static let usage = "v1/usage"
    /// Кошелёк устройства.
    static let balance = "v1/balance"
    /// Подписанный конфиг: адреса серверов, флаги, пределы (C-0010), без токена.
    static let config = "v1/config"
    /// Зачисление покупки App Store.
    static let transactions = "v1/transactions"
    /// Строки ошибок журнала.
    static let log = "v1/log"
    /// «Удалить мои данные».
    static let delete = "v1/delete"
    /// Восстановление учётной записи по резервной фразе (C-0050, ADR-069), без токена.
    static let authRecover = "v1/auth/recover"
    /// Резервная фраза телефона: `GET` состояние, `PUT` включить/заменить, `DELETE` выключить.
    static let accountRecovery = "v1/account/recovery"
    /// Ключ автоматического возврата: `PUT` сохранить/заменить, `DELETE` убрать (C-0125).
    static let accountRecoveryAuto = "v1/account/recovery/auto"
    /// Перенос на новый телефон (C-0065): заявка старого (`POST`), отмена `DELETE …/{id}`, `POST …/{id}/commit`.
    static let accountTransfer = "v1/account/transfer"
    /// Состояние переноса для нового телефона без токена: `GET …/{nonce}`.
    static let authTransfer = "v1/auth/transfer"
    /// Новый телефон забирает учётную запись после commit.
    static let authTransferClaim = "v1/auth/transfer/claim"
    /// Поиск ассистента в интернете и цены товаров (v1.1, ADR-0012).
    static let search = "v1/search"
    /// Профиль пуш-уведомлений устройства: токен APNs, разрешение, согласие, язык, регион, часовой пояс (26.09).
    static let pushRegister = "v1/push/register"
    /// Касание пуша (счёт открытий по рассылкам).
    static let pushOpened = "v1/push/opened"
    /// Звонки «Общения» (релиз 2.0): создать звонок; `calls/<id>/answer|decline|hangup` — намерения.
    static let calls = "v1/calls"
    /// Последние 20 звонков устройства без содержимого (список «Недавние» вкладки «Общение»).
    /// Приглашения в контакты: создать (`POST`), погасить (`invites/<код>/redeem`), отозвать (`DELETE invites/<код>`).
    static let invites = "v1/invites"
    /// Состояние ссылки `/c/<код>` (звонок или приглашение) — для ответа по ссылке в приложении и «Мой QR».
    static let links = "v1/links"
    /// Контакты устройства: список, язык собеседника, удаление, блок (`contacts/<id>/block`).
    static let contacts = "v1/contacts"
    /// «Заблокированные»: список и разблокировка (`blocks/<id>`).
    static let blocks = "v1/blocks"
    /// Жалоба (на ответ ИИ, звонок или контакт).
    /// Сообщения «Общения»: отправка и лента (2.0-B, Ф9; backend/API.md «Сообщения»).
    static let messages = "v1/messages"
    /// Квитанции «доставлено / прочитано».
    static let messagesAck = "v1/messages/ack"
    /// Вложения сообщений (Ф9b): создать загрузку, части, скачать, подтвердить.
    static let messageAttachments = "v1/messages/attachments"
    /// Отчёты о прочтении и «был(а) в сети».
    static let messagesSettings = "v1/messages/settings"
    /// Свой профиль: версия фото (план 2026-10-15-user-avatar).
    static let profile = "v1/profile"
    /// Своё фото профиля: поставить (`PUT`, base64 JPEG) и удалить.
    static let profileAvatar = "v1/profile/avatar"
    /// Канал устройства (WebSocket): «печатает…», «в сети», «забери ленту».
    static let deviceChannel = "v1/ws"
    /// Чат с Inly (Ф9d): ответ потоком SSE.
    static let assistantChat = "v1/assistant/chat"
    /// Предел ожидания чата с Inly: ответ с поиском и рассуждением идёт дольше обычного запроса.
    static let assistantChatTimeoutSeconds: TimeInterval = 120
    /// Таймаут HTTP-запроса к серверу (с).
    static let requestTimeoutSeconds: TimeInterval = 20
    /// Таймаут поиска (с): больше серверного (15 с) и очереди поисков устройства (критика 25.09).
    static let searchTimeoutSeconds: TimeInterval = 35
}
