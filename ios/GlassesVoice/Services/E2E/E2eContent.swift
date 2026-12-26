//
//  E2eContent.swift
//  Inly · Сквозное шифрование
//
//  Что делает: хранит содержимое конверта сообщения — версию формата, текст и ключ вложения.
//  Зачем: шифруется целиком, поэтому текст и ключ файла не видны серверу (C-0049, protocol/e2e.md);
//  поля — как на Android (E2eContent в SealedMessagesBackend.kt).
//  Связи: кодирует и разбирает SealedMessagesBackend; поле вложения — E2eAttachmentKey.
//

import Foundation

/// Содержимое конверта.
struct E2eContent: Codable, Equatable {
    /// Версия формата содержимого.
    var v = 1
    /// Текст сообщения; nil — сообщение без текста (только файл).
    var text: String?
    /// Ключ вложения; nil — вложения нет.
    var attachment: E2eAttachmentKey?
    /// Группа (C-0051): id группы — сверка, что конверт из этой группы.
    var group: String?
    /// Группа: имя отправителя (для тех, у кого он не в контактах).
    var name: String?
    /// Группа (C-0052): упоминания участников (`m`).
    var mentions: [ChatMention]?
    /// Превью ссылки (`lp`, C-0053, ADR-073).
    var linkPreview: LinkPreview?
    /// Видеокружок (`vn`, C-0054, ADR-074): вложение — квадратное видео, показывается кругом.
    var videoNote: Bool?
    /// Свой стикер (`sk`, C-0126, ADR-115): эмодзи; вложение-картинка показывается стикером.
    var stickerEmoji: String?
    /// Срок исчезающего (`dt`, C-0068, ADR-075), секунды; у сервисного — новый таймер чата; nil — не исчезает.
    var dt: Int?
    /// Сервисное сообщение (`svc`): `dt` — таймер личного чата, `vote`/`poll_close` — опрос группы; иное — мимо ленты.
    var svc: String?
    /// Опрос группы (`poll`, C-0070, ADR-077).
    var poll: PollContent?
    /// Голос/закрытие: id опроса (`p`).
    var pollID: String?
    /// Голос: номера вариантов (`c`, пусто — отозвать).
    var choices: [Int]?
    /// Ключ кадров группового звонка (`svc: "call_key"`, C-0071): id звонка (`call`).
    var call: String?
    /// Ключ кадров: identity участника комнаты `<member_id>:<device_no>` (`id`).
    var callIdentity: String?
    /// Ключ кадров: 32 байта в base64 (`k`).
    var callKey: String?
    /// Ключ кадров: индекс в кольце 0…15 (`i`).
    var callKeyIndex: Int?
    /// Стикер (`st`, C-0072, ADR-079): `text` — его эмодзи.
    var sticker: ChatSticker?
    /// Тихое изменение списка покупок группы (C-0112).
    var shop: ShoppingChange?
    /// Тихое изменение календаря группы (C-0115).
    var cal: CalendarChange?
    /// Тихое изменение альбома группы (C-0116).
    var alb: AlbumChange?
    /// Ключи эпох канала (`channel_key`, C-0073): все эпохи.
    var channelKeys: [ChannelEpochKey]?
    /// Отметка «Я дома» / «Я доехал(а)» (`ar`, C-0121).
    var arrival: ArrivalContent?
    /// Геопозиция (`loc`, C-0118).
    var location: LocationContent?
    /// SOS или отбой (`sos`, C-0117).
    var sos: SosContent?

    /// Имена полей протокола (`g`, `n` — groups.md).
    enum CodingKeys: String, CodingKey {
        /// Версия, текст и ключ вложения — под своими именами.
        case v, text, attachment
        /// id группы — `g`.
        case group = "g"
        /// Имя отправителя — `n`.
        case name = "n"
        /// Упоминания — `m`.
        case mentions = "m"
        /// Превью ссылки — `lp`.
        case linkPreview = "lp"
        /// Видеокружок — `vn`.
        case videoNote = "vn"
        /// Свой стикер — `sk`.
        case stickerEmoji = "sk"
        /// Срок исчезающего и сервисное — под своими именами.
        case dt, svc, poll, shop, cal, alb, sos
        /// id опроса голоса — `p`.
        case pollID = "p"
        /// Номера вариантов — `c`.
        case choices = "c"
        /// Звонок ключа кадров — `call`.
        case call
        /// Identity участника — `id`.
        case callIdentity = "id"
        /// Ключ кадров — `k`.
        case callKey = "k"
        /// Индекс ключа — `i`.
        case callKeyIndex = "i"
        /// Стикер — `st`.
        case sticker = "st"
        /// Ключи эпох канала.
        case channelKeys = "ks"
        /// Отметка.
        case arrival = "ar"
        /// Геопозиция.
        case location = "loc"
    }

    /// Собирает содержимое из текста, ключа вложения и (в группе) id группы с именем отправителя.
    init(text: String? = nil, attachment: E2eAttachmentKey? = nil, group: String? = nil, name: String? = nil,
         mentions: [ChatMention]? = nil, linkPreview: LinkPreview? = nil, videoNote: Bool? = nil,
         dt: Int? = nil, svc: String? = nil, poll: PollContent? = nil, pollID: String? = nil, choices: [Int]? = nil,
         call: String? = nil, callIdentity: String? = nil, callKey: String? = nil, callKeyIndex: Int? = nil,
         sticker: ChatSticker? = nil, channelKeys: [ChannelEpochKey]? = nil, shop: ShoppingChange? = nil,
         cal: CalendarChange? = nil, alb: AlbumChange? = nil,
         arrival: ArrivalContent? = nil, location: LocationContent? = nil, sos: SosContent? = nil,
         stickerEmoji: String? = nil) {
        self.text = text
        self.attachment = attachment
        self.group = group
        self.name = name
        self.mentions = mentions?.isEmpty == true ? nil : mentions
        self.linkPreview = linkPreview
        self.videoNote = videoNote
        self.stickerEmoji = stickerEmoji
        self.dt = dt
        self.svc = svc
        self.poll = poll
        self.pollID = pollID
        self.choices = choices
        self.call = call
        self.callIdentity = callIdentity
        self.callKey = callKey
        self.callKeyIndex = callKeyIndex
        self.sticker = sticker
        self.shop = shop
        self.cal = cal
        self.alb = alb
        self.channelKeys = channelKeys
        self.arrival = arrival
        self.location = location
        self.sos = sos
    }

    /// Разбирает JSON; нет `v` — версия 1 (e2e.md: старые сборки Android не писали поле по умолчанию).
    init(from decoder: Decoder) throws {
        let box = try decoder.container(keyedBy: CodingKeys.self)
        v = try box.decodeIfPresent(Int.self, forKey: .v) ?? 1
        text = try box.decodeIfPresent(String.self, forKey: .text)
        attachment = try box.decodeIfPresent(E2eAttachmentKey.self, forKey: .attachment)
        group = try box.decodeIfPresent(String.self, forKey: .group)
        name = try box.decodeIfPresent(String.self, forKey: .name)
        // Кривые упоминания не роняют сообщение — просто без них.
        mentions = try? box.decodeIfPresent([ChatMention].self, forKey: .mentions)
        // Кривое превью тоже не роняет сообщение.
        linkPreview = try? box.decodeIfPresent(LinkPreview.self, forKey: .linkPreview)
        videoNote = try? box.decodeIfPresent(Bool.self, forKey: .videoNote)
        stickerEmoji = try? box.decodeIfPresent(String.self, forKey: .stickerEmoji)
        // Кривой срок — сообщение без срока, а не потеря сообщения.
        dt = try? box.decodeIfPresent(Int.self, forKey: .dt)
        svc = try? box.decodeIfPresent(String.self, forKey: .svc)
        // Кривой опрос — сообщение остаётся текстом «📊 вопрос».
        poll = try? box.decodeIfPresent(PollContent.self, forKey: .poll)
        pollID = try? box.decodeIfPresent(String.self, forKey: .pollID)
        choices = try? box.decodeIfPresent([Int].self, forKey: .choices)
        call = try? box.decodeIfPresent(String.self, forKey: .call)
        callIdentity = try? box.decodeIfPresent(String.self, forKey: .callIdentity)
        callKey = try? box.decodeIfPresent(String.self, forKey: .callKey)
        callKeyIndex = try? box.decodeIfPresent(Int.self, forKey: .callKeyIndex)
        // Кривой стикер — сообщение остаётся эмодзи-текстом.
        sticker = (try? box.decodeIfPresent(ChatSticker.self, forKey: .sticker))?.flatMap(\.normalized)
        shop = (try? box.decodeIfPresent(ShoppingChange.self, forKey: .shop))?.normalized
        cal = (try? box.decodeIfPresent(CalendarChange.self, forKey: .cal))?.normalized
        alb = (try? box.decodeIfPresent(AlbumChange.self, forKey: .alb))?.normalized
        channelKeys = try? box.decodeIfPresent([ChannelEpochKey].self, forKey: .channelKeys)
        // Кривые отметка и геопозиция — сообщение остаётся запасным текстом.
        arrival = try? box.decodeIfPresent(ArrivalContent.self, forKey: .arrival)
        location = try? box.decodeIfPresent(LocationContent.self, forKey: .location)
        sos = try? box.decodeIfPresent(SosContent.self, forKey: .sos)
    }
}
