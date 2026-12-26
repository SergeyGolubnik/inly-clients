//
//  ChatMessageRow.swift
//  Inly · Экран контакта · Отображение
//
//  Что делает: сообщение ленты, готовое для `InlyMessageBubble` и меню долгого нажатия: текст, время и «изменено»,
//  галочки с подписью VoiceOver, «Переслано», имя отправителя группы, цитата ответа, реакции (в группе — сводка
//  участников), упоминания «@Имя» в тексте (C-0052), подпись ошибки; что можно сделать (ответить, копировать, изменить,
//  удалить у всех, пожаловаться, повторить); исчезающее (C-0068) — значок таймера у времени и «Сообщение исчезло»
//  в цитате ответа на исчезнувшее; опрос группы (C-0070) — карточка с вариантами, долями и правами закрыть или
//  отменить голос вместо текста (пересылки и правки у опроса нет); стикер (C-0072) — картинка вместо текста и эмодзи
//  (копирования и правки у него тоже нет, пересылка — есть).
//  Зачем: 2.0-B, Ф9 — форматирование и правила «что можно» — не во вью (ADR-0009), проверяются тестом.
//  Связи: ChatMessage, MessageFailure+Display, ChatTimelineBuilder, ContactChatScreen, ChatMessageView.
//

import Foundation

/// Сообщение ленты для показа.
struct ChatMessageRow: Identifiable, Equatable {
    /// Id сообщения (до ответа сервера — `client_id`).
    let id: String
    /// Своё.
    let isMine: Bool
    /// Текст в пузыре.
    let text: String
    /// Время · «изменено».
    let meta: String
    /// Символ галочек своего; nil — чужое.
    var statusSymbol: String?
    /// Галочки акцентом («прочитано»).
    let statusHighlighted: Bool
    /// Подпись VoiceOver галочек.
    var statusLabel: String?
    /// «Переслано».
    let header: String?
    /// Группа: `member_id` отправителя; nil — личный чат.
    let senderMemberID: String?
    /// Группа: имя отправителя над текстом; nil — личный чат, своё сообщение или второй подряд от того же участника.
    var senderName: String?
    /// Цитата: кому отвечали.
    let quoteTitle: String?
    /// Цитата: начало текста.
    let quoteText: String?
    /// Id сообщения, на которое ответили (касание цитаты — к нему); nil — не ответ.
    let replyToID: String?
    /// Подсвечено (переход из цитаты или закрепа) — в данных строки, чтобы ленивая лента её перерисовала (15.10).
    var highlighted = false
    /// Закреплено (пункт меню «Открепить»).
    var isPinned = false
    /// Хвостик пузыря: первое сообщение подряд с этой стороны (ChatTimelineBuilder, 16.10).
    var showsTail = true
    /// Реакции (моя и собеседника).
    let reaction: String?
    /// Подпись под пузырём (ошибка, «Переведено — коснитесь…»).
    var footnote: String?
    /// Подпись — ошибка.
    var footnoteIsError: Bool
    /// Удалено у всех (приглушённый вид).
    let isDeleted: Bool
    /// Исчезающее сообщение (C-0068): у времени пузыря — значок таймера.
    let disappearing: Bool
    /// Справа налево (ar/he).
    let rightToLeft: Bool
    /// Текст для «Копировать» (то, что видно).
    let copyText: String?
    /// Можно ответить с цитатой.
    var canReply: Bool
    /// Можно изменить (своё отправленное).
    var canEdit: Bool
    /// Можно удалить у всех (своё отправленное; в группе — чужое при правах админа).
    var canDeleteForEveryone: Bool
    /// Можно закрепить (в группе — только владелец и админы).
    let canPin: Bool
    /// Можно пожаловаться (чужое сообщение группы; ADR-024).
    let canReport: Bool
    /// Можно повторить отправку.
    var canRetry: Bool
    /// Можно поставить реакцию и переслать.
    var canReact: Bool
    /// Можно переслать; у опроса пересылки нет — она потеряла бы голоса (C-0070, ADR-077 п.7).
    var canForward: Bool
    /// Карточка опроса (C-0070); nil — не опрос.
    var poll: ChatPollUi?
    /// Стикер сообщения (C-0072); nil — не стикер или удалён. Эмодзи текстом не рисуется — картинка из StickerStore.
    let sticker: ChatSticker?
    /// Эмодзи своего стикера (C-0126): вложение-картинка рисуется без пузыря; nil — не он.
    let ownStickerEmoji: String?
    /// Карточка отметки «Я дома» / «Я доехал(а)» (C-0121); nil — не отметка.
    let arrival: ChatArrivalUi?
    /// Карточка SOS (C-0117); nil — не SOS.
    let sos: ChatSosUi?
    /// Карточка геопозиции (C-0118); nil — не геопозиция.
    let location: ChatLocationUi?
    /// Группа: имя отправителя, даже если над строкой оно не повторяется (подпись точки на карте).
    let authorName: String?
    /// Вложение для пузыря (Ф9b); миниатюру и проигрывание добавляет модель экрана.
    var attachment: InlyAttachmentModel?
    /// Превью ссылки для карточки под текстом (C-0053); nil — превью нет.
    let linkPreview: LinkPreview?
    /// Картинка превью ссылки — та же модель, что у фото: рисуется карточкой, а не фото-пузырём.
    var linkImage: InlyAttachmentModel?
    /// Файл вложения на телефоне (миниатюра, просмотр); nil — нет.
    let attachmentFile: String?
    /// Вид вложения.
    let attachmentKind: ChatAttachment.Kind?
    /// Видеокружок (C-0054): квадратное видео с признаком `vn` — круг без пузыря, проигрывание на месте.
    let isVideoNote: Bool
    /// Упоминания участников в тексте (C-0052): отрезки «@Имя» подсвечиваются в пузыре.
    let mentions: [ChatMention]
    /// В тексте упомянут я — отрезки ярче (фон акцента).
    let mentionsMe: Bool

    /// Значок исчезающего сообщения у времени пузыря (C-0068): таймер того же размера и цвета, что текст времени.
    /// Имени в ките (`InlySymbol`) пока нет — держим здесь, чтобы вью не писала строку символа.
    static let timerSymbol = "timer"

    /// Строка по сообщению: `peerName` — имя собеседника для цитаты, `replied` — сообщение, на которое ответили;
    /// в группе — `isGroup`, права моей роли `canManage`, `senderTitle` — имя отправителя по сообщению (nil вне группы),
    /// `myMemberID` — мой `member_id` группы (упоминание меня; nil вне группы); `authorLeft` — отправителя в группе
    /// больше нет (его трансляция не показывается, C-0118).
    init(message: ChatMessage, peerName: String, replied: ChatMessage?, isGroup: Bool = false, canManage: Bool = false,
         senderTitle: ((ChatMessage) -> String?)? = nil, myMemberID: String? = nil,
         authorLeft: Bool = false, endedSos: Set<SosMark.Side> = []) {
        id = message.id
        isMine = message.outgoing
        isDeleted = message.deleted
        disappearing = (message.disappearS ?? 0) > 0
        // Опрос (C-0070): в пузыре вместо текста — карточка; текст «📊 вопрос» остаётся для поиска и списка чатов.
        poll = ChatPollUi.card(of: message, myMemberID: myMemberID)
        // Стикер (C-0072): место текста занимает картинка; эмодзи остаётся в `text` сообщения для списка чатов и поиска.
        sticker = message.displaySticker
        ownStickerEmoji = message.deleted ? nil : message.attachment?.stickerEmoji
        // Отметка (C-0121) и геопозиция (C-0118): карточка вместо текста, запасной текст — для списка чатов и поиска.
        arrival = ChatArrivalUi(message)
        sos = ChatSosUi(message, ended: endedSos)
        location = ChatLocationUi(message, authorLeft: authorLeft)
        let hasCard = poll != nil || sticker != nil || ownStickerEmoji != nil || arrival != nil || location != nil || sos != nil
        // Текст: удалено или сам текст; у карточки, опроса и стикера текста в пузыре нет — его место занимает карточка или картинка.
        let shown = message.displayText
        text = message.deleted ? L10n.Chat.messageDeleted : (hasCard ? "" : (shown ?? ""))
        // Время и «изменено».
        let time = message.createdAt.formatted(date: .omitted, time: .shortened)
        // Точки трансляции — правки того же сообщения: «изменено» у них лишнее.
        meta = message.editedAt != nil && !message.deleted && location == nil ? L10n.Chat.messageMetaEdited(time) : time
        header = message.forwarded && !message.deleted ? L10n.Chat.messageForwarded : nil
        // Отправитель группы: имя только у чужого (своё — у правого края, без подписи).
        senderMemberID = message.senderMemberID
        authorName = message.outgoing ? nil : senderTitle?(message)
        senderName = authorName
        // Цитата ответа: в группе — имя отправителя оригинала; исходного уже нет (исчез) — «Сообщение исчезло».
        if let replied, !message.deleted {
            quoteTitle = replied.outgoing ? L10n.Chat.you : (senderTitle?(replied) ?? peerName)
            quoteText = replied.deleted ? L10n.Chat.messageDeleted : (replied.displayText.map(Self.snippet) ?? replied.attachment?.kindTitle)
            replyToID = replied.id
        } else if message.replyTo != nil, !message.deleted {
            // Ответ на исчезнувшее сообщение (C-0068): заголовка нет, касание цитаты ничего не делает.
            quoteTitle = nil
            quoteText = L10n.Chat.messageVanished
            replyToID = nil
        } else {
            quoteTitle = nil
            quoteText = nil
            replyToID = nil
        }
        // Реакции: в группе — сводка участников, в личном чате — моя и собеседника.
        reaction = isGroup ? Self.memberSummary(message.memberReactions)
            : [message.reactionPeer, message.reactionMine].compactMap { $0 }.joined().nilIfEmpty
        // Направление письма — по самому тексту (правило Unicode P2): языка сообщения сервер не отдаёт (ADR-025).
        rightToLeft = ScriptDirection.isRightToLeft(shown ?? "")
        // Копировать опрос и стикер нечего: текст «📊 вопрос» и эмодзи стикера — служебные (C-0070, C-0072).
        copyText = message.deleted || poll != nil || sticker != nil || location != nil ? nil : shown
        // Состояние своего.
        // Быстрая фраза, отметка и геопозиция: состояние словами, а не только галочками.
        let inWords = message.outgoing && message.sealedOnly && !message.deleted
        let waiting = inWords && message.delivery == .failed && message.failureCode == "network"
        let status = message.outgoing ? Self.status(of: message, waiting: waiting, groupArrival: inWords && isGroup) : nil
        statusSymbol = status?.symbol
        statusHighlighted = status?.highlighted ?? false
        if message.outgoing, message.delivery == .failed, !waiting {
            footnote = MessageFailure.from(status: 0, code: message.failureCode).sendText
            footnoteIsError = true
        } else {
            footnote = inWords ? status?.label : nil
            footnoteIsError = false
        }
        // VoiceOver объединяет подпись под пузырём и галочки. Не читаем один статус дважды.
        statusLabel = inWords ? nil : status?.label
        // Превью ссылки: карточка под текстом; картинка превью — её часть, а не фото-пузырь (C-0053).
        let isLinkImage = !message.deleted && message.attachmentIsLinkImage
        linkPreview = message.deleted ? nil : message.displayLinkPreview
        linkImage = isLinkImage ? message.attachment?.model : nil
        attachment = message.deleted || isLinkImage ? nil : message.attachment?.model
        attachmentFile = message.deleted ? nil : message.attachment?.localFile
        attachmentKind = message.deleted ? nil : message.attachment?.kind
        isVideoNote = !message.deleted && message.attachment?.isVideoNote == true
        // Упоминания: годные для текста (удалённое — без них) и упоминание меня.
        mentions = message.displayMentions
        mentionsMe = !message.deleted && message.mentions(myMemberID)
        let sent = message.delivery == .sent && !message.deleted
        canReply = sent
        canReact = sent
        // Правка опроса и стикера не предусмотрена: вопрос и варианты зафиксированы при отправке (ADR-077 п.7,
        // ADR-079 п.4).
        canEdit = message.outgoing && sent && !hasCard && (message.text != nil || message.attachment == nil)
        // Пересылка опроса потеряла бы голоса — её нет (ADR-077 п.7).
        // Отметка и геопозиция — о своём отправителе и моменте: пересылки нет (e2e.md).
        canForward = sent && poll == nil && arrival == nil && location == nil && sos == nil
        canRetry = message.outgoing && message.delivery == .failed && MessageFailure.from(status: 0, code: message.failureCode).isRetryable
        canDeleteForEveryone = sent && (message.outgoing || (isGroup && canManage))
        canPin = !isGroup || canManage
        canReport = !message.outgoing && sent && isGroup
    }

    /// Сводка реакций группы: «👍 2 ❤️ 1» — эмодзи по убыванию числа, при равенстве — по эмодзи.
    static func memberSummary(_ reactions: [String: String]?) -> String? {
        guard let reactions, !reactions.isEmpty else { return nil }
        // Сколько участников поставили каждый эмодзи.
        let counts = Dictionary(grouping: reactions.values, by: { $0 }).mapValues { $0.count }
        let parts = counts.sorted { $0.value == $1.value ? $0.key < $1.key : $0.value > $1.value }
            .map { "\($0.key) \($0.value)" }
        return parts.joined(separator: " ")
    }

    /// Начало текста для цитаты и превью: одна строка, не длиннее `MessagesTuning.quoteLength`.
    static func snippet(_ text: String) -> String {
        let line = text.replacingOccurrences(of: "\n", with: " ")
        guard line.count > MessagesTuning.quoteLength else { return line }
        return String(line.prefix(MessagesTuning.quoteLength)) + "…"
    }

    /// Галочки своего: символ, акцент, подпись VoiceOver.
    private static func status(of message: ChatMessage, waiting: Bool, groupArrival: Bool)
        -> (symbol: String, highlighted: Bool, label: String) {
        switch message.delivery {
        case .sending: return (InlySymbol.messageSending, false, L10n.Chat.statusSending)
        case .failed:
            if waiting { return (InlySymbol.messageSending, false, L10n.Chat.arrivalWaiting) }
            return (InlySymbol.errorCircle, false, L10n.Chat.statusFailed)
        case .sent:
            if message.readAt != nil {
                return (InlySymbol.messageRead, true, groupArrival ? L10n.Chat.arrivalReadGroup : L10n.Chat.statusRead)
            }
            if message.deliveredAt != nil { return (InlySymbol.messageDelivered, false, L10n.Chat.statusDelivered) }
            return (InlySymbol.messageSent, false, L10n.Chat.statusSent)
        }
    }
}

/// Пустая строка как nil.
private extension String {
    /// nil вместо пустой строки.
    var nilIfEmpty: String? { isEmpty ? nil : self }
}
