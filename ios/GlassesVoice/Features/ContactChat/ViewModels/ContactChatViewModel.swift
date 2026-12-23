//
//  ContactChatViewModel.swift
//  Inly · Экран контакта · Модель
//
//  Что делает: экран контакта = чат «как в WhatsApp» — шапка (аватар, имя; «печатает…», «в сети», «был(а) …»),
//  лента сообщений и звонков с разделителями дней и «Новые сообщения», композер с черновиком, ответом и изменением,
//  «Позвонить» (лист набора), «Инфо». Тот же экран — чат группы (ключ `g:<id>`, C-0051): название и «N участников»,
//  без фото, «Инфо о группе», имена отправителей; в группе «@» подсказывает участников (C-0052), в шапке — кнопки
//  звонка группы, под шапкой — плашка «Идёт звонок · N · Войти», в ленте — строки журнала групповых звонков (C-0071).
//  Действия с сообщениями — `ContactChatViewModel+Messages`; групповые звонки — `ContactChatViewModel+GroupCall`.
//  Зачем: владелец 12.10 — сначала контакт, в нём всё; 2.0-B, Ф9 — переписка с контактом.
//  Связи: CommunicationService (контакт, недавние, метки), MessagesService (история, отправка), GroupsService (группа,
//  жалоба), GroupCallRinger (звонок группы), ChatTimelineBuilder, CallSetupTarget, ContactDetailSheet, GroupInfoSheet,
//  ContactChatScreen; ContactChatViewModelTests, GroupChatViewModelTests.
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

/// Плашка превью ссылки над полем ввода (C-0053): ссылка, поля страницы и картинка.
struct LinkPreviewBar: Equatable {
    /// Ссылка как в тексте.
    let url: String
    /// Заголовок страницы; nil — ещё грузится или страница без заголовка.
    let title: String?
    /// Сайт (хост); nil — неизвестен.
    let site: String?
    /// Файл картинки превью в папке вложений; nil — без картинки.
    let imageFile: String?
    /// Страница ещё грузится.
    let loading: Bool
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
    /// После ухода из чата не принимаем запоздалое нажатие из системного меню.
    private var isVisible = false
    /// Защита от второго касания при закрытии меню, независимо от системной даты.
    @ObservationIgnored private var lastArrivalTap: ContinuousClock.Instant?
    /// Сообщение, на которое жалуемся (лист причин; C-0051).
    var reportTarget: ChatMessageRow?
    /// Фото профиля (ставит `init(container:)`; nil — тесты без фото).
    @ObservationIgnored var avatars: AvatarStore?
    /// Напоминания календаря (ставит `init(container:)`; nil — тесты без них).
    @ObservationIgnored var reminders: CalendarNotifications?
    /// Системный запрос на уведомления.
    @ObservationIgnored var askNotifications: (() async -> Void)?
    /// Когда проверять, не вернула ли клавиатура отправленный текст в поле (мс от отправки; ERR-0228).
    static let restoredTextChecks = [0, 150, 400]
    /// Текст композера (черновик чата и «печатает…» собеседнику).
    var composerText = "" {
        didSet {
            // Подсказки «@» — по новому тексту поля (C-0052).
            mentionSuggestions = suggestions(for: composerText)
            composerChanged(from: oldValue)
            // Превью ссылки в тексте — плашкой над полем ввода (C-0053).
            refreshLinkPreview()
        }
    }
    /// Плашка превью ссылки над полем ввода; nil — плашки нет (C-0053).
    var linkPreviewBar: LinkPreviewBar?
    /// Черновики превью ссылок: строятся над папкой вложений; nil — сообщений нет (C-0053).
    @ObservationIgnored var linkDrafts: LinkPreviewDrafts?
    /// Черновик, построенный для плашки (файл картинки готов к отправке).
    @ObservationIgnored private var linkDraft: LinkPreviewDraft?
    /// Ссылка, превью которой строится сейчас.
    @ObservationIgnored private var linkLoadingURL: String?
    /// Ссылка, чьё превью убрали крестиком: пока её не сменят, плашки нет.
    @ObservationIgnored var linkDismissedURL: String?
    /// Задача построения превью (отменяется сменой ссылки и крестиком).
    @ObservationIgnored private var linkTask: Task<Void, Never>?
    /// Пауза набора перед открытием страницы, мс (как на Android).
    static let linkPreviewDelay = 600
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
    /// Групповые звонки (C-0071): кнопки звонка в шапке, плашка «Идёт звонок» и вход — `ContactChatViewModel+GroupCall`;
    /// nil — сборка без групповых звонков (тесты и превью, которые его не подставили).
    @ObservationIgnored var groupCalls: GroupCallRinger?
    /// Геопозиция (C-0118; ставит `init(container:)`); nil — тесты и превью без неё.
    @ObservationIgnored var geo: ChatGeo?
    /// Открыт лист отметки «Я дома» / «Я доехал(а)» (C-0121).
    var showsArrivalSheet = false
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
    /// Запись видеокружка (C-0054, ADR-074).
    @ObservationIgnored let videoRecorder = VideoNoteRecorder()
    /// Запись голосового закреплена «замком».
    var voiceLocked = false
    /// Запись кружка закреплена «замком» (C-0054).
    var videoNoteLocked = false
    /// Кнопка записи пишет кружок: последний выбор, помнится на телефоне (C-0054).
    var videoNoteMode = VideoNoteSettings.videoMode
    /// Кружок останавливается и уходит: повторный жест (предел и отпускание) запись не трогает (C-0054).
    @ObservationIgnored var videoNoteFinishing = false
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
        // Черновики превью ссылок — над папкой вложений чата (C-0053); папки нет — превью не строятся.
        if let files = messages?.store.files {
            let preparer = AttachmentPreparer(files: files, maxBytes: BackendFeatures.fallbackAttachmentMaxBytes)
            linkDrafts = LinkPreviewDrafts(loader: HTTPLinkPreviewLoader(), prepare: { try preparer.linkImage($0) },
                                           removeFile: { files.remove($0) })
        }
    }

    /// Модель над контейнером приложения.
    convenience init(container: AppContainer, contactID: String, messageID: String? = nil) {
        self.init(contactID: contactID, service: container.communication, messages: container.messages,
                  groups: container.messages.groups,
                  messagesAvailable: { [features = container.features] in features.messagesAvailable },
                  maxChars: { [features = container.features] in features.messageMaxChars },
                  videoAvailable: { [features = container.features] in VideoSupport.isCompiled && features.videoCallsAvailable })
        avatars = container.avatars
        reminders = container.calendarNotifications
        askNotifications = { [push = container.push] in await push.requestPermission() }
        pendingMessageID = messageID
        // Наборы стикеров — из контейнера (C-0072).
        stickers = container.stickers
        // Кнопки звонка группы и плашка «Идёт звонок» — из контейнера (C-0071).
        groupCalls = container.groupCalls
        // Геопозиция (C-0118): лист, карта и трансляция этого чата.
        geo = ChatGeo(live: container.live, contactID: contactID, canPost: { [weak self] in self?.canShareLocation ?? false },
                      notice: { [weak self] in self?.notice = $0 })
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

    // MARK: - Таймер исчезающих (C-0068)

    /// Текущий срок исчезающих сообщений чата, секунды; `0` — выключен. Личный — по последней строке таймера
    /// в истории, группа — поле `disappear_s` группы; читается вычислением, поэтому лента и шапка обновляются сами.
    var disappearTimer: Int { messages?.disappearTimer(contactID) ?? 0 }

    /// Таймер можно менять: в личном чате — любому из двоих, в группе — владельцу и админу (ADR-075).
    var canChangeTimer: Bool { isGroup ? canManageGroup : true }

    /// Открыт лист выбора срока.
    var showsDisappearSheet = false

    /// Открыть лист выбора срока (без права менять — листа нет).
    func openDisappearSheet() {
        guard canChangeTimer else { return }
        showsDisappearSheet = true
    }

    /// Выбор срока в листе: тот же — ничего; личный чат — сервисным сообщением, группа — полем группы `disappear_s`.
    /// Срок приходит параметром из листа, а не читается из модели после закрытия (ERR-0060). Отказ — в `notice`.
    func pickDisappear(_ seconds: Int) async {
        guard canChangeTimer, seconds != disappearTimer else { return }
        if let groupID {
            do {
                try await groups?.setDisappear(groupID, seconds: seconds)
            } catch {
                notice = GroupInfoViewModel.failureText(error)
            }
            return
        }
        guard let messages else { return }
        if let failure = await messages.setDisappearTimer(contactID, seconds: seconds) { notice = failure.noticeText }
    }

    // MARK: - Отложенные (C-0069)

    /// Лист «Когда отправить?» открыт (долгое нажатие на «Отправить»).
    var scheduleSheet = false

    /// Лист списка отложенных открыт (плашка над полем ввода).
    var scheduledListSheet = false

    /// Своё отложенное, которому меняем время; nil — лист времени для нового сообщения.
    var rescheduleID: String?

    /// Отложенные своего чата по возрастанию времени отправки: в ленте их нет, они в плашке над полем ввода (ADR-076 п.7).
    var scheduled: [ChatMessage] {
        (messages?.store.messages(for: contactID) ?? [])
            .filter(\.isScheduled)
            .sorted { ($0.deliverAt ?? .distantFuture, $0.id) < ($1.deliverAt ?? .distantFuture, $1.id) }
    }

    /// Дальше этого сервер отложенное не принимает (30 дней, ADR-076 п.1).
    static let scheduleAheadLimit: TimeInterval = 30 * 24 * 60 * 60

    // MARK: - Опросы (C-0070)

    /// Лист «Новый опрос» открыт (пункт «Опрос» в меню скрепки группы).
    var pollSheetShown = false

    // MARK: - Стикеры (C-0072)

    /// Наборы стикеров на устройстве (ставит `init(container:)`); nil — сборка без них (тесты и превью).
    @ObservationIgnored var stickers: StickerStore?

    /// Лист выбора стикера открыт (кнопка-смайлик в композере) — `ContactChatViewModel+Stickers`.
    var stickerSheetShown = false

    /// Голоса опроса для листа «Голоса»; nil — листа нет.
    var pollVoters: ChatPollVoters?

    /// Опрос, который спрашиваем закрыть (подтверждение необратимо); nil — вопроса нет.
    var pollCloseID: String?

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

    /// Быстрые сообщения доступны только в открытой переписке. Одинаковые переводы показываем один раз.
    var arrivalPhrases: [String] {
        guard isVisible, !isSearching, canSendSealed else { return [] }
        var phrases = [L10n.Chat.arrivalHome, L10n.Chat.arrivalArrived]
        if !phrases.contains(L10n.Chat.arrivalArrivedFemale) { phrases.append(L10n.Chat.arrivalArrivedFemale) }
        return phrases
    }

    /// Есть кому писать в конвертах: личный чат или обычная группа, где я не один.
    private var canSendSealed: Bool {
        guard canWrite else { return false }
        guard isGroup else { return true }
        guard let group = groupEntry?.group else { return false }
        return !group.isChannel && group.memberCount > 1
    }

    /// Геопозицией можно поделиться (C-0118): те же чаты, что и для отметок.
    var canShareLocation: Bool { geo != nil && canSendSealed }

    /// Вид отметки по фразе: от него зависит значок у собеседника.
    static func arrivalKind(_ phrase: String) -> ArrivalMark.Kind { phrase == L10n.Chat.arrivalHome ? .home : .arrived }

    /// Повторно проверяем адресата и право писать. Черновик, цитата и правка остаются в поле ввода.
    func sendArrival(_ phrase: String) async {
        guard let messages, arrivalPhrases.contains(phrase),
              messages.openChatID == nil || messages.openChatID == contactID else { return }
        let now = ContinuousClock.now
        if let lastArrivalTap, lastArrivalTap.duration(to: now) < .milliseconds(500) { return }
        lastArrivalTap = now
        _ = await messages.sendArrival(text: phrase, to: contactID, kind: Self.arrivalKind(phrase))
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

    /// У входящего через 45 с есть локальный endedAt, хотя комната ещё жива (ERR-0141).
    private var calls: [RecentCall] {
        let activeID = activeGroupCall?.id
        return service.recent.filter { $0.contactID == contactID && $0.id != activeID }
    }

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
            .last { !$0.isUnsent && $0.senderMemberID == member.memberID }?.senderName?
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

    // MARK: - Превью ссылки (C-0053)

    /// Превью первой ссылки текста: строит плашку, если ссылка новая и её не убирали крестиком (C-0053).
    private func refreshLinkPreview() {
        // Черновиков нет (нет сообщений или папки файлов) — плашки не бывает.
        guard let linkDrafts else {
            clearLinkPreview()
            return
        }
        // При изменении сообщения превью не строится: оно относится к новому сообщению.
        guard editingID == nil else { return }
        // Ссылка, для которой надо строить превью (настройка «Превью ссылок» — в черновиках).
        let url = linkDrafts.link(in: composerText)
        // Ссылки нет или её превью убрали крестиком — плашки нет.
        if url == nil || url == linkDismissedURL {
            clearLinkPreview()
            return
        }
        guard let url else { return }
        // Эта же ссылка уже в черновике или грузится: заново не строим.
        if linkDraft?.preview.url == url || linkLoadingURL == url { return }
        buildLinkPreview(linkDrafts, url: url)
    }

    /// Строит черновик превью `url` для текущего текста: короткая пауза набора, затем загрузка страницы.
    private func buildLinkPreview(_ drafts: LinkPreviewDrafts, url: String) {
        // Прежняя загрузка больше не нужна.
        linkTask?.cancel()
        linkLoadingURL = url
        // Плашка «загрузка» с хостом ссылки — сразу, чтобы человек видел, что превью едет.
        linkPreviewBar = LinkPreviewBar(url: url, title: nil, site: Self.host(of: url), imageFile: nil, loading: true)
        // Текст на момент запроса: черновик строится для первой ссылки этого текста.
        let text = composerText
        linkTask = Task { [weak self] in
            // Человек ещё печатает — страницу пока не открываем.
            try? await Task.sleep(for: .milliseconds(Self.linkPreviewDelay))
            guard !Task.isCancelled, let self else { return }
            // Готовый черновик; nil — страница без заголовка или настройка выключена.
            let draft = await drafts.build(text)
            // Пока грузили, ссылку сменили или превью убрали: результат выбрасывается вместе с файлом.
            guard self.linkLoadingURL == url else {
                if let draft { drafts.discard(draft) }
                return
            }
            // Прежний черновик другой ссылки: его файл картинки убирается.
            let previous = self.linkDraft
            self.linkDraft = draft
            self.linkLoadingURL = nil
            self.linkPreviewBar = draft.map { built in
                LinkPreviewBar(url: url, title: built.preview.title, site: built.preview.site ?? Self.host(of: url),
                               imageFile: built.image?.localFile, loading: false)
            }
            if let previous, previous != draft { drafts.discard(previous) }
        }
    }

    /// Крестик плашки: превью этой ссылки больше не строится, пока ссылку не сменят (C-0053).
    func dismissLinkPreview() {
        // Ссылка плашки: готовый черновик или идущая загрузка; плашки нет — нечего убирать.
        guard let url = linkDraft?.preview.url ?? linkLoadingURL ?? linkPreviewBar?.url else { return }
        linkDismissedURL = url
        clearLinkPreview()
    }

    /// Убирает плашку: загрузка отменена, брошенный черновик и его файл убраны.
    func clearLinkPreview() {
        // Брошенный черновик: файл его картинки убирается из папки вложений.
        if let draft = linkDraft {
            linkDrafts?.discard(draft)
            linkDraft = nil
        }
        linkTask?.cancel()
        linkTask = nil
        linkLoadingURL = nil
        linkPreviewBar = nil
    }

    /// Черновик превью для отправки `text`; плашка убирается (C-0053). nil — правка или другая ссылка.
    /// Файлом картинки дальше владеет отправка: ушёл с сообщением — `consumed`, иначе — `discard`.
    func takeLinkDraft(for text: String) -> LinkPreviewDraft? {
        // Готовое превью уходит с сообщением, только если построено для этой же ссылки.
        let current = linkDraft
        let draft = editingID == nil ? current.flatMap { $0.preview.url == LinkPreview.firstLink(text) ? $0 : nil } : nil
        linkTask?.cancel()
        linkTask = nil
        linkLoadingURL = nil
        linkDraft = nil
        linkPreviewBar = nil
        linkDismissedURL = nil
        // Ссылка в поле сменилась — прежний черновик брошен.
        if let current, draft == nil { linkDrafts?.discard(current) }
        return draft
    }

    /// Миниатюра картинки превью для плашки (C-0053); ещё считается — nil.
    func linkThumbnail(_ name: String?) -> UIImage? {
        guard let name else { return nil }
        return media?.thumbnails.image(for: name, kind: .image)
    }

    /// Строка ленты с миниатюрой картинки превью ссылки — как у фото (C-0053).
    func withLinkThumbnail(_ row: ChatMessageRow) -> ChatMessageRow {
        guard row.linkImage != nil, let file = row.attachmentFile else { return row }
        var copy = row
        copy.linkImage?.thumbnail = media?.thumbnails.image(for: file, kind: .image)
        return copy
    }

    /// Хост ссылки — «example.com»; nil — не разобрана.
    static func host(of link: String) -> String? {
        // Сайт без «www.» — как `og:site_name` на Android, когда его нет.
        let host = URL(string: link)?.host?.lowercased()
        guard let host, !host.isEmpty else { return nil }
        return host.hasPrefix("www.") ? String(host.dropFirst(4)) : host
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
        // Состав группы: трансляцию вышедшего не показываем (C-0118).
        let members = groupEntry.map { Set($0.members.map { $0.memberID.lowercased() }) }
        // Лента без отметок.
        let plain: [ChatTimelineEntry]
        if isSearching, !searchText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            plain = ChatTimelineBuilder.entries(messages: ChatTimelineBuilder.matching(all, query: searchText), calls: [], peerName: name,
                                                firstUnreadID: nil, isGroup: isGroup, canManage: canManageGroup,
                                                senderTitle: sender, myMemberID: me, members: members)
        } else {
            plain = ChatTimelineBuilder.entries(messages: all, calls: calls, peerName: name, firstUnreadID: firstUnreadID,
                                                isGroup: isGroup, canManage: canManageGroup, senderTitle: sender,
                                                myMemberID: me, members: members)
        }
        // Отметки строк: подсвеченное и закреплённое.
        let highlighted = highlightedMessageID
        let pinned = Set(service.store.pinnedMessages[contactID] ?? [])
        return plain.map { entry in
            guard case .message(var row) = entry else { return entry }
            // Вложение: миниатюра и проигрывание голосового (Ф9b).
            if row.attachment != nil { row = decorated(row) }
            // Картинка превью ссылки — часть карточки под текстом: миниатюра как у фото (C-0053).
            if row.linkImage != nil { row = withLinkThumbnail(row) }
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
        isVisible = true
        // Группа: свежие название, состав и мои права (кадр group_changed мог прийти в списке).
        if let groupID {
            try? await groups?.refresh(groupID)
            // За время запроса пользователь мог уже открыть другой чат.
            guard !Task.isCancelled else { return }
        }
        if let messages {
            firstUnreadID = messages.store.messages(for: contactID).first(where: \.isUnread)?.id
            if composerText.isEmpty { composerText = messages.store.draft(for: contactID) }
            messages.openChatID = contactID
        }
        // Пока GET в пути, повторное вступление уже должно видеть открытый чат (ERR-0221).
        if canGroupCall, let groupID { await groupCalls?.manager.refreshActive(groupID: groupID.lowercased()) }
        if let id = pendingMessageID {
            pendingMessageID = nil
            showMessage(id)
        }
        await service.refresh()
        await messages?.sync()
    }

    /// Уход с экрана: чат больше не открыт, черновик сохранён.
    func onDisappear() {
        isVisible = false
        // Точка для предпросмотра без экрана не нужна; идущая трансляция продолжается (C-0118).
        geo?.pause()
        // Голосовое: запись отменяется, проигрывание останавливается.
        if recorder.isRecording { cancelVoice() }
        // Кружок: запись отменяется, камера выключается (C-0054).
        if videoRecorder.isRecording { cancelVideoNote() }
        media?.player.stop()
        // Превью ссылки брошено: файл картинки убирается, при возврате плашка снова возможна (C-0053).
        clearLinkPreview()
        linkDismissedURL = nil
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
