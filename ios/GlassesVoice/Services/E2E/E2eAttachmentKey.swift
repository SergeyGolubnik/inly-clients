//
//  E2eAttachmentKey.swift
//  Inly · Сквозное шифрование
//
//  Что делает: хранит ключ шифрования файла вложения — номер вложения, ключ AES-256, тип, имя, размер и размер части.
//  Зачем: ключ едет внутри конверта сообщения, а файл на сервере лежит шифротекстом (C-0049, protocol/e2e.md);
//  поля — как на Android (E2eAttachmentKey в SealedMessagesBackend.kt).
//  Связи: часть E2eContent; кладёт в Keychain и читает SealedMessagesBackend.
//

import Foundation

/// Ключ шифрованного вложения (часть содержимого конверта).
struct E2eAttachmentKey: Codable, Equatable {
    /// Номер вложения на сервере.
    let id: String
    /// Ключ AES-256 в base64.
    let key: String
    /// Тип файла для показа (сервер видит только `application/octet-stream`).
    let mime: String
    /// Имя файла; nil — сервер его не знает.
    var name: String?
    /// Размер файла до шифрования, байты.
    let size: Int
    /// Размер части до шифрования, байты.
    let chunk: Int
}
