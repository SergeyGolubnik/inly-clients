//
//  ContactChatViewModel.swift
//  Inly · Экран контакта · Модель
//
//  Что делает: экран контакта = чат «как в WhatsApp» — шапка (аватар, имя; «печатает…», «в сети», «был(а) …»),
//  лента сообщений и звонков с разделителями дней и «Новые сообщения», композер с черновиком, ответом и изменением,
//  «Позвонить» (лист набора), «Инфо». Тот же экран — чат группы (ключ `g:<id>`, C-0051): название и «N участников»,
//  без звонков и фото, «Инфо о группе», имена отправителей; в группе «@» подсказывает участников (C-0052).
//  Действия с сообщениями — `ContactChatViewModel+Messages`.
//  Зачем: владелец 12.10 — сначала контакт, в нём всё; 2.0-B, Ф9 — переписка с контактом.
//  Связи: CommunicationService (контакт, недавние, метки), MessagesService (история, отправка), GroupsService (группа,
//  жалоба), ChatTimelineBuilder, CallSetupTarget, ContactDetailSheet, GroupInfoSheet, ContactChatScreen; ContactChatViewModelTests.
//

import Foundation
import Observation
import PhotosUI
import SwiftUI
import UIKit

/// Подсказка «@» над полем ввода: участник группы и его имя, как оно попадает в текст (C-0052).
struct MentionSuggestion: Identifiable, Equatable {
    /// `member_id` участника.
    let memberID: String
    /// Имя участника (метка контакта, его имя из сообщений или «Участник»).
    let name: String

    /// Для списков.
    var id: String { memberID }
}

/// Модель экрана контакта.
@MainActor
@Observable
final class ContactChatViewModel {
    /// Id контакта.
    let contactID: String
    /// id группы, если это чат группы (`g:<id>`); nil — личный чат (C-0051).
    let groupID: String?
    /// Группы (nil — сборка без групп, тесты и превью).
    let groups: GroupsService?
    /// Последнее известное название группы: каталог убрал группу — шапка не становится «Контакт Inly» (C-0066).
    @ObservationIgnored private var lastGroupTitle: String?
    /// Лист набора.
    var callSetup: CallSetupTarget?
    /// Лист «Инфо» (личный чат).
    var showsInfo = false
    /// Лист «Инфо о группе» (чат группы).
    var showsGroupInfo = false
    /// Сообщение, на которое жалуемся (лист причин; C-0051).
    var reportTarget: ChatMessageRow?
    /// Фото профиля (ставит `init(container:)`; nil — тесты без фото).
    @ObservationIgnored var avatars: AvatarStore?
    /// Когда проверять, не вернула ли клавиатура отправленный текст в поле (мс от отправки; ERR-0228).
    static let restoredTextChecks = [0, 150, 400]
    /// Текст композера (черновик чата и «печатает…» собеседнику).
    var composerText = "" {
        didSet {
            // Подсказки «@» — по новому тексту поля (C-0052).
            mentionSuggestions = suggestions(for: composerText)
            composerChanged(from: oldValue)
        }
    }
    /// Подсказки «@» в группе: участники, чьё имя начинается с набранного после «@» (C-0052); пусто — без списка.
    var mentionSuggestions: [MentionSuggestion] = []
    /// Выбранные упоминания: `member_id` и имя, как оно вставлено в текст (из них строятся смещения при отправке).
    var pickedMentions: [(memberID: String, name: String)] = []
    /// Ответ на сообщение (id); nil — не ответ.
    var replyingToID: String?
    /// Изменяемое сообщение (id); nil — новое.
    var editingID: String?
    /// Короткое уведомление над композером; nil — нет.
    var notice: String?
    /// Сообщение, которое спрашиваем удалить.
    var deleteCandidate: ChatMessageRow?
    /// Лист «Переслать».
    var forwardTarget: ChatMessageRow?
    /// Открыт поиск по чату (Ф9c).
    var isSearching = false
    /// Запрос поиска по чату.
    var searchText = ""
    /// Строка ленты, к которой прокрутить (найденное сообщение после «показать в чате»); вью сбрасывает.
    var scrollRequest: String?
    /// Сообщение из поиска по всем чатам: переход к нему при первом появлении (C-0045).
    var pendingMessageID: String?
    /// Подсвеченное сообщение (переход из цитаты или закрепа); nil — нет.
    var highlightedMessageID: String?
    /// Первое непрочитанное на момент открытия («Новые сообщения» над ним).
    private(set) var firstUnreadID: String?

    /// «Общение».
    let service: CommunicationService
    /// Сообщения (nil — сборка без сообщений: только звонки).
    let messages: MessagesService?
    /// Вложения и голосовые (ставит `init(container:)`; nil — тесты и превью без них; Ф9b).
    @ObservationIgnored var media: ChatMediaContext?
    /// Галерея открыта.
    var photoPickerShown = false
    /// Выбранное в галерее (экран передаёт в `loadPicked`).
    var photoSelection: [PhotosPickerItem] = []
    /// Камера открыта.
    var cameraShown = false
    /// Выбор документа открыт.
    var documentPickerShown = false
    /// Лист «Отправить» с подписью и «HD».
    var pendingAttachment: PendingAttachment?
    /// Вложение на весь экран.
    var viewer: AttachmentViewerTarget?
    /// Готовится вложение (галерея, сжатие видео).
    var isPreparing = false
    /// Запись голосового.
    @ObservationIgnored let recorder = VoiceRecorder()
    /// Запись голосового закреплена «замком».
    var voiceLocked = false
    /// Сообщения включены на сервере.
    private let messagesAvailable: () -> Bool
    /// Предел длины сообщения (знаков).
    let maxChars: () -> Int
    /// Видеозвонки доступны (сервер и сборка с WebRTC).
    let videoAvailable: () -> Bool
    /// Копирование в буфер обмена (тесты — свой).
    let copyToPasteboard: (String) -> Void
    /// Доступ к камере перед «Камерой» (тесты подменяют; ERR-0241).
    @ObservationIgnored var cameraAccess: () async -> Bool = CameraAccess.request

    /// Модель по id контакта; без побочных эффектов (обновление — `onAppear`).
    init(contactID: String, service: CommunicationService, messages: MessagesService? = nil, groups: GroupsService? = nil,
         messagesAvailable: @escaping () -> Bool = { true }, maxChars: @escaping () -> Int = { MessagesTuning.fallbackMaxChars },
         videoAvailable: @escaping () -> Bool = { false },
         copyToPasteboard: @escaping (String) -> Void = { UIPasteboard.general.string = $0 }) {
        self.contactID = contactID
        self.groupID = GroupChat.groupID(contactID)
        self.groups = groups
        self.lastGroupTitle = groupID.flatMap { groups?.find($0)?.group.title }
        self.service = service
        self.messages = messages
        self.messagesAvailable = messagesAvailable
        self.maxChars = maxChars
        self.videoAvailable = videoAvailable
        self.copyToPasteboard = copyToPasteboard
    }

    /// Модель над контейнером приложения.
    convenience init(container: AppContainer, contactID: String, messageID: String? = nil) {
        self.init(contactID: contactID, service: container.communication, messages: container.messages,
                  groups: container.messages.groups,
                  messagesAvailable: { [features = container.features] in features.messagesAvailable },
                  maxChars: { [features = container.features] in features.messageMaxChars },
                  videoAvailable: { [features = container.features] in VideoSupport.isCompiled && features.videoCallsAvailable })
        avatars = container.avatars
        pendingMessageID = messageID
        media = ChatMediaContext(thumbnails: container.thumbnails, player: container.voicePlayer,
                                 attachmentsAvailable: { [features = container.features] in features.attachmentsAvailable },
                                 maxBytes: { [features = container.features] in features.attachmentMaxBytes },
                                 audioBusy: { [calls = container.calls] in calls.isActive })
    }

    // MARK: - Шапка

    /// Чат группы (`g:<id>`).
    var isGroup: Bool { groupID != nil }

    /// Группа из каталога; nil — личный чат или меня в группе больше нет.
    var groupEntry: GroupEntry? { groupID.flatMap { groups?.find($0) } }

    /// Я владелец или админ группы (удаление чужого, закреп).
    var canManageGroup: Bool { groupEntry?.group.myRole.canManage == true }

    /// Контакт (после удаления — `nil`: экран закрывается).
    var contact: ContactRecord? { service.contact(id: contactID) }

    /// Чат ещё есть: группа — пока открыт экран (история остаётся), контакт — пока не удалён.
    var exists: Bool { isGroup || contact != nil }

    /// Имя: в группе — её название, иначе метка контакта.
    var name: String {
        if isGroup {
            // Группы уже нет в каталоге (меня удалили, группу удалили) — последнее известное название, иначе «Группа».
            if let title = groupEntry?.group.title, !title.isEmpty { lastGroupTitle = title }
            return lastGroupTitle ?? L10n.Groups.chatUntitled
        }
        return service.store.label(for: contactID) ?? L10n.Communication.contactUnnamed
    }

    /// Инициалы: в группе — из названия, иначе из метки контакта.
    var initials: String {
        if isGroup { return InlyAvatar.initials(of: name) }
        return service.store.label(for: contactID).map(InlyAvatar.initials(of:)) ?? ""
    }

    /// Фото собеседника в шапке; nil — инициалы (в группе фото нет).
    var avatar: UIImage? {
        guard !isGroup else { return nil }
        return avatars?.image(for: contactID, version: contact?.avatarVersion)
    }

    /// Подпись под именем: в группе — «печатает…», «N участников» или «Вы больше не участник»;
    /// в личном чате — блок / удаление, «печатает…», «в сети», «был(а) …».
    var subtitle: String? {
        if isGroup { return groupSubtitle }
        guard let contact else { return nil }
        if contact.deleted { return L10n.Communication.contactDeleted }
        if contact.blocked { return L10n.Communication.contactBlocked }
        if messages?.isTyping(contactID) == true { return L10n.Chat.headerTyping }
        if let presence = messages?.presence[contactID] {
            if presence.online { return L10n.Chat.headerOnline }
            if let seen = presence.lastSeenAt { return L10n.Chat.headerLastSeen(seen.shortStamp()) }
        }
        return nil
    }

    /// Подпись шапки группы.
    private var groupSubtitle: String {
        guard let group = groupEntry?.group else { return L10n.Groups.chatLeft }
        if messages?.isTyping(contactID) == true { return L10n.Chat.headerTyping }
        return L10n.Groups.memberCount(group.memberCount)
    }

    /// Можно позвонить (в группе звонков нет).
    var canCall: Bool { !isGroup && contact.map { !$0.blocked && !$0.deleted } ?? false }

    // MARK: - Сообщения

    /// Сообщения доступны в этой сборке и на сервере.
    var messagesEnabled: Bool { messages != nil && messagesAvailable() }

    /// Можно писать: сообщения включены, контакт не заблокирован и не удалил данные; в группе — я всё ещё участник.
    var canWrite: Bool {
        if isGroup { return messagesEnabled && groupEntry != nil }
        return messagesEnabled && canCall
    }

    /// Подпись, почему писать нельзя (под лентой вместо композера); nil — можно или сообщений нет вовсе.
    var writeBlockedText: String? {
        guard messagesEnabled else { return nil }
        if isGroup { return groupEntry == nil ? L10n.Groups.chatLeft : nil }
        guard let contact else { return nil }
        if contact.deleted { return L10n.Chat.composerPeerDeleted }
        if contact.blocked { return L10n.Chat.composerBlocked }
        return nil
    }

    /// Звонки чата: в группе их нет; в личном — недавние с этим контактом.
    private var calls: [RecentCall] { isGroup ? [] : service.recent.filter { $0.contactID == contactID } }

    /// Имя отправителя сообщения группы: метка моего контакта, его имя из содержимого (`n`) или «Участник»;
    /// nil — личный чат или меня в группе больше нет.
    func senderTitle(_ message: ChatMessage) -> String? {
        guard let entry = groupEntry else { return nil }
        if let contactID = entry.member(message.senderMemberID)?.contactID, let label = service.store.label(for: contactID) {
            return label
        }
        let written = message.senderName?.trimmingCharacters(in: .whitespacesAndNewlines)
        guard let written, !written.isEmpty else { return L10n.Groups.memberUnknown }
        return written
    }

    // MARK: - Упоминания (C-0052)

    /// Сколько подсказок «@» показывать (как на Android).
    static let mentionLimit = 8

    /// Подсказки «@» по тексту поля: участники группы, кроме меня, чьё имя начинается с набранного после «@».
    /// Личный чат и изменение прежнего сообщения подсказок не дают (новые упоминания при правке не появляются).
    private func suggestions(for text: String) -> [MentionSuggestion] {
        guard let entry = groupEntry, editingID == nil, let start = mentionStart(text) else { return [] }
        // Набранное после «@»: пусто — все участники, кроме меня, в порядке состава группы.
        let query = (text as NSString).substring(from: start + 1)
        let me = entry.group.myMemberID
        return entry.members
            .filter { $0.memberID != me }
            .map { MentionSuggestion(memberID: $0.memberID, name: mentionName($0)) }
            .filter { query.isEmpty || $0.name.range(of: query, options: [.anchored, .caseInsensitive]) != nil }
            .prefix(Self.mentionLimit)
            .map { $0 }
    }

    /// Имя участника для подсказки: метка моего контакта, иначе имя из его сообщений этого чата, иначе «Участник».
    private func mentionName(_ member: GroupMember) -> String {
        if let contactID = member.contactID, let label = service.store.label(for: contactID), !label.isEmpty { return label }
        let written = (messages?.store.messages(for: self.contactID) ?? [])
            .last { $0.senderMemberID == member.memberID }?.senderName?
            .trimmingCharacters(in: .whitespacesAndNewlines)
        guard let written, !written.isEmpty else { return L10n.Groups.memberUnknown }
        return written
    }

    /// Начало «@запроса» в конце текста (смещение в UTF-16); nil — текст им не кончается.
    private func mentionStart(_ text: String) -> Int? {
        guard let at = text.lastIndex(of: "@") else { return nil }
        // Перед «@» — начало текста или пробел: «почта@адрес» подсказок не даёт.
        if at != text.startIndex, !text[text.index(before: at)].isWhitespace { return nil }
        // После «@» — только буквы и цифры (пробел закрывает подсказки).
        guard text[text.index(after: at)...].allSatisfy({ $0.isLetter || $0.isNumber }) else { return nil }
        return text[..<at].utf16.count
    }

    /// Выбран участник: хвост «@запрос» становится «@Имя » — с пробелом, чтобы подсказки закрылись (C-0052).
    func pickMention(_ suggestion: MentionSuggestion) {
        // Где начинается «@запрос»; текста нет — вставлять некуда.
        guard let start = mentionStart(composerText) else {
            mentionSuggestions = []
            return
        }
        composerText = (composerText as NSString).substring(to: start) + "@" + suggestion.name + " "
        pickedMentions.append((memberID: suggestion.memberID, name: suggestion.name))
        mentionSuggestions = []
    }

    /// Сбросить выбранные упоминания и подсказки (отправка, отмена полоски, изменение).
    func clearMentions() {
        pickedMentions = []
        mentionSuggestions = []
    }

    /// Упоминания к отправке: «@Имя» каждого выбранного ищется в `text` по порядку выбора; нет — пропускается.
    /// Смещения — в UTF-16 и в НЕобрезанном тексте поля (сдвиг на обрезанное начало — в ядре отправки).
    func mentions(in text: String) -> [ChatMention] {
        let ns = text as NSString
        // С какого места искать следующее «@Имя».
        var from = 0
        return pickedMentions.compactMap { picked in
            let token = "@" + picked.name
            let found = ns.range(of: token, range: NSRange(location: from, length: ns.length - from))
            guard found.location != NSNotFound else { return nil }
            from = found.location + found.length
            return ChatMention(memberID: picked.memberID, offset: found.location, length: found.length)
        }
    }

    /// Лента: сообщения и звонки с контактом по времени, с разделителями; при поиске — только найденные сообщения;
    /// у строк сообщений — подсветка и закреп; в группе — имя отправителя над входящими.
    var entries: [ChatTimelineEntry] {
        // Все сообщения чата.
        let all = messages?.store.messages(for: contactID) ?? []
        // Отправитель группы (nil — личный чат: имён над пузырями нет).
        let sender: ((ChatMessage) -> String?)? = isGroup ? { message in self.senderTitle(message) } : nil
        // Мой `member_id`: по нему строка понимает, что упомянули меня.
        let me = groupEntry?.group.myMemberID
        // Лента без отметок.
        let plain: [ChatTimelineEntry]
        if isSearching, !searchText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            plain = ChatTimelineBuilder.entries(messages: ChatTimelineBuilder.matching(all, query: searchText), calls: [], peerName: name,
                                                firstUnreadID: nil, isGroup: isGroup, canManage: canManageGroup,
                                                senderTitle: sender, myMemberID: me)
        } else {
            plain = ChatTimelineBuilder.entries(messages: all, calls: calls, peerName: name, firstUnreadID: firstUnreadID,
                                                isGroup: isGroup, canManage: canManageGroup, senderTitle: sender,
                                                myMemberID: me)
        }
        // Отметки строк: подсвеченное и закреплённое.
        let highlighted = highlightedMessageID
        let pinned = Set(service.store.pinnedMessages[contactID] ?? [])
        return plain.map { entry in
            guard case .message(var row) = entry else { return entry }
            // Вложение: миниатюра и проигрывание голосового (Ф9b).
            if row.attachment != nil { row = decorated(row) }
            guard row.id == highlighted || pinned.contains(row.id) else { return .message(row) }
            row.highlighted = row.id == highlighted
            row.isPinned = pinned.contains(row.id)
            return .message(row)
        }
    }

    /// Пустая лента: при поиске — «Ничего не найдено»; иначе подсказка (с сообщениями — «напишите или позвоните», без
    /// них — «позвоните»); в группе звонков нет — «напишите первым»; из группы убрали — подсказки нет (писать нельзя).
    var emptyText: String? {
        if isSearching { return L10n.Chat.searchEmpty }
        if isGroup { return groupEntry == nil ? nil : L10n.Groups.chatEmpty }
        return messagesEnabled ? L10n.Chat.empty : L10n.Communication.chatEmpty
    }

    /// Открыть поиск по чату (меню шапки).
    func openSearch() {
        searchText = ""
        isSearching = true
    }

    /// Закрыть поиск — снова вся лента.
    func closeSearch() {
        isSearching = false
        searchText = ""
    }

    /// Касание найденного сообщения: закрыть поиск и прокрутить ленту к нему.
    func showInChat(messageID: String) {
        closeSearch()
        scrollRequest = ChatTimelineEntry.messageEntryID(messageID)
    }

    /// Подсказка композера.
    var composerPrompt: String { L10n.Chat.composerPlaceholder }

    /// Можно отправить: есть текст.
    var canSend: Bool { !composerText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty }

    /// Полоска над композером: «Изменение сообщения» / «Ответ …»; nil — без неё.
    var accessoryTitle: String? {
        if editingID != nil { return L10n.Chat.composerEditing }
        guard let target = replyingToID.flatMap(message) else { return nil }
        return L10n.Chat.composerReplyTo(target.outgoing ? L10n.Chat.you : name)
    }

    /// Цитата в полоске над композером.
    var accessoryText: String? {
        guard let target = (editingID ?? replyingToID).flatMap(message) else { return nil }
        return target.displayText.map(ChatMessageRow.snippet)
    }


    /// Сообщение чата по id.
    func message(_ id: String) -> ChatMessage? {
        messages?.store.message(id: id, contactID: contactID)
    }

    // MARK: - Жизненный цикл

    /// Появление: «Новые сообщения», черновик, открытый чат (входящие — прочитаны), свежие контакты и лента.
    func onAppear() async {
        // Группа: свежие название, состав и мои права (кадр group_changed мог прийти в списке).
        if let groupID { try? await groups?.refresh(groupID) }
        if let messages {
            firstUnreadID = messages.store.messages(for: contactID).first(where: \.isUnread)?.id
            if composerText.isEmpty { composerText = messages.store.draft(for: contactID) }
            messages.openChatID = contactID
        }
        if let id = pendingMessageID {
            pendingMessageID = nil
            showMessage(id)
        }
        await service.refresh()
        await messages?.sync()
    }

    /// Уход с экрана: чат больше не открыт, черновик сохранён.
    func onDisappear() {
        // Голосовое: запись отменяется, проигрывание останавливается.
        if recorder.isRecording { cancelVoice() }
        media?.player.stop()
        guard let messages else { return }
        if messages.openChatID == contactID { messages.openChatID = nil }
        if editingID == nil { messages.store.setDraft(composerText, for: contactID) }
        messages.sendTyping(false, contactID: contactID)
    }

    /// «Позвонить»: лист набора.
    func call() {
        guard canCall else { return }
        callSetup = .contact(id: contactID, name: name)
    }

    /// «Видеозвонок» в шапке: видео включено сервером и есть в сборке (план 2026-10-17-video-calls).
    var canVideoCall: Bool { canCall && videoAvailable() }

    /// «Видеозвонок»: тот же лист набора, звонок — с камерой.
    func videoCall() {
        guard canVideoCall else { return }
        callSetup = .contact(id: contactID, name: name, video: true)
    }

    /// «Инфо»: лист контакта или (в группе) «Инфо о группе».
    func openInfo() {
        if isGroup { showsGroupInfo = true } else { showsInfo = true }
    }

    /// Текст композера изменился: черновик (не при изменении сообщения) и «печатает…».
    private func composerChanged(from old: String) {
        guard composerText != old, let messages, editingID == nil else { return }
        messages.store.setDraft(composerText, for: contactID)
        if !composerText.isEmpty { messages.userTyped(in: contactID) }
    }
}
