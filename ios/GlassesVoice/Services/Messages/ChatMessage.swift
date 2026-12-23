//
//  ChatMessage.swift
//  Inly · Сервисы / Сообщения
//
//  Что делает: одно сообщение чата с контактом, как его хранит телефон: текст, ответ с цитатой, «переслано»,
//  изменено/удалено у всех, доставлено/прочитано, реакции, состояние отправки своего.
//  Зачем: 2.0-B, Ф9 — сервер хранит тело только до доставки (ADR-0027, исключение 11b), история живёт только на
//  телефоне (`MessagesStore`).
//  Связи: ChatMessage+Feed (разбор ленты сервера), MessagesStore, MessagesService, ChatMessageRow (отображение).
//

import Foundation

/// Сообщение чата.
struct ChatMessage: Identifiable, Equatable, Codable {
    /// Состояние своего сообщения на пути к серверу.
    enum Delivery: String, Codable {
        /// Отправляется (ответа сервера ещё нет).
        case sending
        /// Сервер принял.
        case sent
        /// Не отправлено (код отказа — `failureCode`).
        case failed
    }

    /// Id сообщения на сервере; своё до ответа сервера — `client_id`.
    var id: String
    /// Ключ идемпотентности своего сообщения (`client_id`); чужое — nil.
    var clientID: String?
    /// Контакт (своя строка контакта на сервере).
    let contactID: String
    /// Своё сообщение.
    let outgoing: Bool
    /// Оригинал (своё — как написал; чужое — тело с сервера); nil — удалено или тело ещё не пришло.
    var text: String?
    /// Ответ на сообщение (id).
    var replyTo: String?
    /// Переслано.
    var forwarded = false
    /// Когда создано.
    var createdAt: Date
    /// Когда изменено; nil — не менялось.
    var editedAt: Date?
    /// Удалено у всех.
    var deleted = false
    /// Доставлено собеседнику (своё) / квитанция ушла (чужое).
    var deliveredAt: Date?
    /// Прочитано собеседником (своё, если отчёты включены у обоих) / мной (чужое).
    var readAt: Date?
    /// Моя реакция.
    var reactionMine: String?
    /// Реакция собеседника.
    var reactionPeer: String?
    /// Состояние отправки своего.
    var delivery: Delivery = .sent
    /// Код отказа сервера (`peer_blocked`, `message_rejected`…), если не отправлено.
    var failureCode: String?
    /// Курсор ленты сервера, на котором сообщение последний раз менялось.
    var seq: Int?
    /// Вложение (Ф9b): фото, видео, документ или голосовое; текст тогда — подпись.
    var attachment: ChatAttachment?
    /// Группа (C-0051): участник-отправитель (`member_id`); личный чат — nil.
    var senderMemberID: String?
    /// Группа: имя, которое отправитель сам написал в содержимое (`n`, groups.md).
    var senderName: String?
    /// Группа: реакции участников `member_id → эмодзи`; nil — нет.
    var memberReactions: [String: String]?
    /// Группа (C-0052): упоминания участников в тексте (`m`, ADR-072); nil — нет.
    var mentions: [ChatMention]?
    /// Превью первой ссылки текста (`lp`, C-0053, ADR-073); `image` — картинка превью в `attachment`.
    var linkPreview: LinkPreview?
    /// Срок исчезающего (`dt`, C-0068, ADR-075), секунды; nil — не исчезает.
    var disappearS: Int?
    /// Когда исчезает: `created_at` сервера + `disappearS`; nil — не исчезает или своё ещё не принято сервером.
    var expiresAt: Date?
    /// Сервисная строка «таймер изменён» (`svc: "dt"`, в группе — локальная по `disappear_s`): новый срок, `0` —
    /// выключено; nil — обычное сообщение.
    var disappearSet: Int?
    /// Отложенное своё (C-0069, ADR-076): сервер отправит в это время; nil — уже отправлено или обычное.
    var deliverAt: Date?
    /// Опрос группы (C-0070, ADR-077) с голосами; nil — не опрос.
    var poll: ChatPoll?
    /// Стикер (C-0072, ADR-079); `text` у него — эмодзи; nil — не стикер.
    var sticker: ChatSticker?
    /// Тихое изменение списка покупок группы (C-0112).
    var shop: ShoppingChange?
    /// Изменение календаря группы (C-0115).
    var cal: CalendarChange?
    /// Изменение альбома группы (C-0116); у копии фото файл лежит в `attachment`.
    var alb: AlbumChange?
    /// Локальная быстрая фраза. При повторе обязательны конверты, серверу этот признак не передаётся.
    var arrival: Bool?
    /// Отметка «Я дома» / «Я доехал(а)» (C-0121, ADR-104); `text` — запасной вид; nil — не отметка.
    var arrivalMark: ArrivalMark?
    /// Геопозиция (C-0118, ADR-105); `text` — запасной вид без координат; nil — не геопозиция.
    var location: ChatLocation?
    /// SOS или отбой (C-0117, ADR-108); `text` — запасной вид; nil — обычное сообщение.
    var sos: SosMark?

    /// Уходит только в конвертах: быстрая фраза, отметка, геопозиция, SOS.
    var sealedOnly: Bool { arrival == true || arrivalMark != nil || location != nil || sos != nil }

    /// SOS для показа; nil — не SOS или удалено у всех.
    var displaySos: SosMark? { deleted ? nil : sos }

    /// Отметка для показа; nil — не отметка или удалено у всех.
    var displayArrival: ArrivalMark? { deleted ? nil : arrivalMark }

    /// Геопозиция для показа; nil — не геопозиция или удалено у всех.
    var displayLocation: ChatLocation? { deleted ? nil : location }

    /// Стикер для показа; nil — не стикер или удалено у всех.
    var displaySticker: ChatSticker? { deleted ? nil : sticker }

    /// Отложенное своё, ещё не отправленное сервером (C-0069): не в ленте чата, а в списке «Запланировано».
    var isScheduled: Bool { deliverAt != nil && !deleted }

    /// Покупки и отложенные сообщения скрыты из ленты, списка чатов и поиска.
    var isUnsent: Bool { deliverAt != nil || isGroupData }

    /// Покупка, событие или альбом группы: хранится в истории, в ленте не видно.
    var isGroupData: Bool { shop != nil || cal != nil || alb != nil }

    /// Покупка, событие или альбом, к которому относится строка. Виды не пересекаются. Копия фото не в счёт: она
    /// принадлежит фото, а оно бывает и в другом альбоме.
    var groupDataID: String? {
        if let shop { return "shop:" + shop.id }
        if let cal { return "cal:" + cal.id }
        return alb.flatMap { $0.copy == nil ? "alb:" + $0.id : nil }
    }

    /// Строка удаляет покупку, событие или альбом навсегда.
    var removesGroupData: Bool { shop?.removed == true || cal?.removed == true || alb?.removed == true }

    /// Сервисная строка «таймер исчезающих изменён» (C-0068).
    var isService: Bool { disappearSet != nil }

    /// Истекло к моменту `now`: стирается целиком (ADR-075).
    func isExpired(_ now: Date) -> Bool { expiresAt.map { $0 <= now } ?? false }

    /// Текст для показа; nil — сообщение удалено у всех.
    var displayText: String? {
        deleted ? nil : text
    }

    /// Упоминания, годные для текущего текста (удалённое — без упоминаний).
    var displayMentions: [ChatMention] { ChatMention.valid(displayText, mentions) }

    /// Превью ссылки, годное для текущего текста (удалённое и после правки без этой ссылки — без превью).
    var displayLinkPreview: LinkPreview? {
        guard let linkPreview, linkPreview.fits(displayText) else { return nil }
        return linkPreview
    }

    /// Вложение — картинка превью ссылки, а не фото: рисуется карточкой превью.
    var attachmentIsLinkImage: Bool { displayLinkPreview?.image == true && attachment != nil }

    /// В тексте упомянут участник `memberID`.
    func mentions(_ memberID: String?) -> Bool {
        guard let memberID = memberID?.lowercased() else { return false }
        return displayMentions.contains { $0.memberID.lowercased() == memberID }
    }
}
