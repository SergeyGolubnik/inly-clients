//
//  DeviceChannelEvent.swift
//  Inly · Сервисы / Сообщения
//
//  Что делает: кадр сервера в канале устройства `GET /v1/ws` (backend/API.md «Канал устройства»): `hello` (курсор и «в
//  сети» контактов), `sync` («забери ленту»), `typing` («печатает…»), `presence` («в сети» одного контакта).
//  Зачем: 2.0-B, Ф9 — разбор отдельно от сокета проверяется тестом без сети.
//  Связи: DeviceChannel, PeerPresence, MessagesService; MessagesServiceTests.
//

import Foundation

/// Кадр канала устройства.
enum DeviceChannelEvent: Equatable {
    /// Подключено: курсор ленты сервера и «в сети» контактов (по id контакта).
    case hello(seq: Int, presence: [String: PeerPresence])
    /// На сервере есть новое в ленте (курсор).
    case sync(seq: Int)
    /// Контакт печатает / перестал.
    case typing(contactID: String, on: Bool)
    /// «В сети» контакта изменилось.
    case presence(contactID: String, PeerPresence)
    /// Фото профиля контакта сменилось (версия; nil — удалено; план 2026-10-15-user-avatar).
    case profile(contactID: String, avatarVersion: Int?)
    /// Устройство привязано к учётной записи (C-0040, ADR-055).
    case deviceLinked(deviceID: String)
    /// Устройство отвязано.
    case deviceUnlinked(deviceID: String)
    /// Входящий принят на другом устройстве учётной записи.
    case callAnsweredElsewhere(callID: String)
    /// Привязанное устройство в сети и просит метки.
    case labelsRequest(fromDeviceID: String)
    /// Метка, данная на привязанном устройстве (C-0042): AES-GCM ключом меток, iv и ct в base64url.
    case labelsSet(fromDeviceID: String, iv: String, ct: String)
    /// Привязанное устройство просит историю (C-0042): собрать и загрузить пакет.
    case historyRequest(fromDeviceID: String)
    /// Привязанное устройство просит снимок фото из книги (C-0043): собрать и загрузить пакет kind=photos.
    case photosRequest(fromDeviceID: String)
    /// Контакты учётной записи изменились на другом устройстве (C-0042).
    case contactsChanged
    /// Ключи шифрования собеседника (nil — моих устройств) сменились или кончаются (C-0049).
    case keysChanged(contactID: String?)
    /// Группа изменилась (C-0051): состав, роли, название, ссылка, заявки или жалобы — перечитать её.
    case groupChanged(groupID: String)
    /// Изменились посты канала — забрать ленту с локального курсора.
    case channelPost(groupID: String)
    /// Есть запрос ключа канала — проверить заявки на устройстве автора.
    case channelKeyNeeded(groupID: String)
    /// Звонок группы начался или сменился состав (C-0071, `group_call`).
    case groupCall(GroupCallInfo)
    /// Звонок группы кончился (`group_call_ended`).
    case groupCallEnded(groupID: String, callID: String)

    /// Разбор JSON; nil — неизвестный или служебный кадр (`pong`).
    static func parse(_ object: [String: Any]) -> DeviceChannelEvent? {
        // Курсор кадра.
        let seq = (object["seq"] as? NSNumber)?.intValue ?? 0
        switch object["type"] as? String {
        case "hello":
            // «В сети» по контактам.
            var presence: [String: PeerPresence] = [:]
            for case let entry as [String: Any] in object["presence"] as? [Any] ?? [] {
                if let id = (entry["contact_id"] as? String)?.lowercased() { presence[id] = PeerPresence(json: entry) }
            }
            return .hello(seq: seq, presence: presence)
        case "sync": return .sync(seq: seq)
        case "typing":
            // Группа (C-0051): ключ чата g:<id>; кто именно — member_id (экран возьмёт его позже).
            if let group = (object["group_id"] as? String)?.lowercased() {
                return .typing(contactID: GroupChat.key(group), on: object["on"] as? Bool ?? false)
            }
            guard let id = (object["contact_id"] as? String)?.lowercased() else { return nil }
            return .typing(contactID: id, on: object["on"] as? Bool ?? false)
        case "presence":
            guard let id = (object["contact_id"] as? String)?.lowercased() else { return nil }
            return .presence(contactID: id, PeerPresence(json: object))
        case "profile":
            guard let id = (object["contact_id"] as? String)?.lowercased() else { return nil }
            return .profile(contactID: id, avatarVersion: (object["avatar_version"] as? NSNumber)?.intValue)
        case "device_linked":
            guard let id = (object["device_id"] as? String)?.lowercased() else { return nil }
            return .deviceLinked(deviceID: id)
        case "device_unlinked":
            guard let id = (object["device_id"] as? String)?.lowercased() else { return nil }
            return .deviceUnlinked(deviceID: id)
        case "labels_request":
            guard let id = (object["from_device_id"] as? String)?.lowercased() else { return nil }
            return .labelsRequest(fromDeviceID: id)
        case "labels_set":
            guard let id = (object["from_device_id"] as? String)?.lowercased(), let box = object["box"] as? [String: Any],
                  let iv = box["iv"] as? String, let ct = box["ct"] as? String else { return nil }
            return .labelsSet(fromDeviceID: id, iv: iv, ct: ct)
        case "history_request":
            guard let id = (object["from_device_id"] as? String)?.lowercased() else { return nil }
            return .historyRequest(fromDeviceID: id)
        case "photos_request":
            guard let id = (object["from_device_id"] as? String)?.lowercased() else { return nil }
            return .photosRequest(fromDeviceID: id)
        case "contacts_changed":
            return .contactsChanged
        case "group_changed":
            guard let id = (object["group_id"] as? String)?.lowercased() else { return nil }
            return .groupChanged(groupID: id)
        case "channel_post":
            guard let id = (object["group_id"] as? String)?.lowercased() else { return nil }
            return .channelPost(groupID: id)
        case "channel_key_needed":
            guard let id = (object["group_id"] as? String)?.lowercased() else { return nil }
            return .channelKeyNeeded(groupID: id)
        case "keys_changed", "prekeys_low":
            return .keysChanged(contactID: (object["contact_id"] as? String)?.lowercased())
        case "group_call":
            guard let object = object["call"] as? [String: Any], let call = GroupCallInfo(json: object) else { return nil }
            return .groupCall(call)
        case "group_call_ended":
            guard let group = (object["group_id"] as? String)?.lowercased(), let call = (object["call_id"] as? String)?.lowercased() else { return nil }
            return .groupCallEnded(groupID: group, callID: call)
        case "call_answered_elsewhere":
            guard let id = (object["call_id"] as? String)?.lowercased() else { return nil }
            return .callAnsweredElsewhere(callID: id)
        default: return nil
        }
    }
}
