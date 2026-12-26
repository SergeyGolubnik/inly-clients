//
//  ContactChatScreen.swift
//  Inly · Экран контакта
//
//  Что делает: экран контакта = чат «как в WhatsApp» (push из списка «Общения»): в шапке — аватар, имя и «печатает…» /
//  «в сети» / «Говорит на: …» (касание — «Инфо»), справа — «Позвонить» и меню с «Переводить входящие»; лента
//  сообщений и звонков с разделителями дней и «Новые сообщения»; снизу — композер (ответ, изменение) или подпись,
//  почему писать нельзя; без сообщений на сервере — «Позвонить», как в 2.0. Листы: набор, «Инфо», «Инфо о группе»,
//  «Переслать», причины жалобы; вопрос «Удалить у меня / у всех»; поиск по чату (меню «Поиск» — поле над лентой, найденное
//  касанием показывается в чате; Ф9c); клавиатура: лента поднимается к последней строке, касание ленты её убирает (приёмка 15.10);
//  запись видеокружка — круг предпросмотра над композером (C-0054); отложенные сообщения — плашка «Запланировано»
//  над полем ввода и список (C-0069); в чате группы — кнопки «Звонок»/«Видеозвонок» в шапке и плашка «Идёт звонок · N ·
//  Войти» под шапкой (C-0071).
//  Зачем: владелец 12.10 — сначала контакт, в нём всё; 2.0-B, Ф9 — переписка с переводом.
//  Связи: ContactChatViewModel(+Messages), ContactChatHeader, ChatMessageView, InlyComposer, InlyDaySeparator,
//  InlyEventBubble, CallSetupSheet, ContactDetailSheet, ChatForwardSheet, ChatReportSheet, GroupInfoSheet; CommunicationScreen.
//

import SwiftUI

/// Последний замер ленты. Не наблюдается: экран из-за него не перерисовывается.
private final class TimelineMeasure {
    /// Лента помещается на экран.
    var fits = true
}

/// Экран контакта.
struct ContactChatScreen: View {
    /// Модель экрана.
    @State private var viewModel: ContactChatViewModel
    /// Контейнер (листы создают свои модели).
    @Environment(AppContainer.self) private var container
    /// Вернуться к списку (контакт удалён).
    @Environment(\.dismiss) private var dismiss
    /// Лента уже прокручена к цели открытия (дальше — только к новой последней строке).
    @State private var scrolledOnOpen = false
    /// Лента целиком помещается на экран: явная прокрутка не нужна, низ держит `defaultScrollAnchor` (ERR-0016).
    /// Последний замер, а не состояние из обработчика: при нескольких разметках за кадр SwiftUI пропускает
    /// последнее срабатывание, и лента не доезжала до нового сообщения (C-0126, ERR-0398).
    @State private var measured = TimelineMeasure()
    /// Лента целиком на экране.
    private var contentFits: Bool { measured.fits }
    /// Цель открытия, отложенная до первой разметки: геометрия ленты приходит позже первой прокрутки (баг 20.11 — чат открывался вверху).
    @State private var pendingOpenTarget: ChatTimelineEntry.ScrollTarget?
    /// Клавиатура открыта (курсор в поле ввода): лента поднимается к последней строке, касание ленты убирает клавиатуру.
    @State private var composerFocused = false
    /// Номер закрепа на плашке (0 — самый новый); касание плашки листает к более старому (C-0056).
    @State private var pinnedIndex = 0
    /// Открыт лист «Закреплённые сообщения».
    @State private var showsPinnedList = false
    /// Общий список покупок этой группы.
    @State private var showsShopping = false
    /// Календарь этой группы.
    @State private var showsCalendar = false
    /// Альбомы этой группы.
    @State private var showsAlbums = false

    /// Экран поверх готовой модели.
    init(viewModel: ContactChatViewModel) {
        _viewModel = State(initialValue: viewModel)
    }

    /// Лента, нижняя панель, шапка и листы.
    var body: some View {
        timeline
            .inlyBackdrop(.chat)
            .safeAreaInset(edge: .top) {
                VStack(spacing: 0) {
                    searchBar
                    pinnedBar
                    groupCallBar
                    liveBar
                    simpleActions
                }
            }
            .safeAreaInset(edge: .bottom) { if !viewModel.isSearching { bottomBar } }
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { toolbar }
            .toolbar(.hidden, for: .tabBar)
            .task { await viewModel.onAppear() }
            .onDisappear { viewModel.onDisappear() }
            .onChange(of: viewModel.exists) { _, exists in
                if !exists { dismiss() }
            }
            // Записано 60 с — кружок останавливается и уходит сам, без отпускания пальца (C-0054).
            .onChange(of: viewModel.videoRecorder.limitReached) { _, reached in
                if reached { viewModel.finishVideoNote() }
            }
            .chatAttachments(viewModel)
            .sheet(item: $viewModel.callSetup) { target in
                CallSetupSheet(viewModel: CallSetupViewModel(container: container, target: target))
            }
            .sheet(isPresented: $viewModel.showsInfo) {
                ContactDetailSheet(viewModel: ContactDetailViewModel(container: container, contactID: viewModel.contactID))
            }
            .sheet(isPresented: $viewModel.showsGroupInfo) { groupInfoSheet }
            .sheet(isPresented: $showsShopping) {
                ChatShoppingSheet(list: { viewModel.shoppingList }, hasTimer: viewModel.disappearTimer > 0,
                                  onChange: viewModel.changeShopping, onRetry: viewModel.retryShopping)
            }
            .sheet(isPresented: $showsCalendar) { ChatCalendarSheet(model: viewModel) }
            .sheet(isPresented: $showsAlbums) { ChatAlbumsSheet(model: viewModel) }
            // Отметка (C-0121): лист помнит чат, для которого открыт.
            .sheet(isPresented: $viewModel.showsArrivalSheet) {
                ChatArrivalSheet(name: viewModel.name, phrases: viewModel.arrivalPhrases) { [viewModel] phrase in
                    Task { await viewModel.sendArrival(phrase) }
                }
            }
            // Геопозиция (C-0118): лист отправки и карта участников.
            .sheet(isPresented: locationSheetShown) {
                if let geo = viewModel.geo { ChatLocationSheet(name: viewModel.name, geo: geo) }
            }
            .fullScreenCover(isPresented: locationViewerShown) {
                ChatLocationViewer(rows: shownPlaces, peer: viewModel.name) { viewModel.geo?.viewerID = nil }
            }
            // Сообщение удалено или трансляция закончилась, пока карта открыта.
            .onChange(of: shownPlaces.isEmpty) { _, empty in if empty { viewModel.geo?.viewerID = nil } }
            .onChange(of: viewModel.canShop) { _, available in
                if !available { (showsShopping, showsCalendar, showsAlbums) = (false, false, false) }
            }
            .sheet(item: $viewModel.reportTarget) { row in
                ChatReportSheet { reason in Task { await viewModel.report(row, reason: reason) } }
            }
            // Таймер исчезающих: лист на экране, а не на меню; срок — параметром из листа (ERR-0060).
            .sheet(isPresented: $viewModel.showsDisappearSheet) {
                ChatDisappearSheet(current: viewModel.disappearTimer) { seconds in
                    Task { await viewModel.pickDisappear(seconds) }
                }
            }
            .sheet(isPresented: $viewModel.scheduleSheet) {
                ChatScheduleSheet { date in Task { await viewModel.schedulePick(date) } }
            }
            .sheet(isPresented: $viewModel.scheduledListSheet) { scheduledListSheet }
            // Опросы группы (C-0070): лист «Новый опрос», лист «Голоса» и вопрос о закрытии опроса.
            .sheet(isPresented: $viewModel.pollSheetShown) {
                ChatPollSheet { question, options, multi, anon in
                    Task { await viewModel.sendPoll(question: question, options: options, multi: multi, anon: anon) }
                }
            }
            .sheet(item: $viewModel.pollVoters) { voters in
                ChatPollVotersSheet(voters: voters)
            }
            // Стикеры (C-0072): кнопка-смайлик композера открывает лист выбора; касание стикера отправляет его.
            .sheet(isPresented: $viewModel.stickerSheetShown) {
                if let stickers = viewModel.stickers {
                    ChatStickerSheet(store: stickers) { sticker in
                        Task { await viewModel.sendSticker(sticker) }
                    }
                }
            }
            .confirmationDialog(L10n.Chat.pollClose, isPresented: pollCloseShown, titleVisibility: .visible,
                                presenting: viewModel.pollCloseID) { id in
                Button(L10n.Chat.pollClose, role: .destructive) { Task { await viewModel.closePoll(messageID: id) } }
                Button(L10n.Common.actionCancel, role: .cancel) { viewModel.cancelClosePoll() }
            } message: { _ in
                Text(L10n.Chat.pollCloseConfirm)
            }
            .sheet(isPresented: $showsPinnedList) {
                ChatPinnedListSheet(rows: viewModel.pinnedMessages, onSelect: { id in
                    viewModel.showMessage(id)
                    // Плашка — на следующий после выбранного.
                    let rows = viewModel.pinnedMessages
                    if let position = rows.firstIndex(where: { $0.id == id }) { pinnedIndex = (position + 1) % rows.count }
                }, onUnpin: viewModel.unpin, onUnpinAll: viewModel.unpinAll)
            }
            .sheet(item: $viewModel.forwardTarget) { row in
                ChatForwardSheet(rows: viewModel.forwardCandidates) { id in Task { await viewModel.forward(row, to: id) } }
            }
            // Сообщение — из `presenting`: закрытие вопроса обнуляет кандидата раньше, чем выполняется кнопка (приёмка 15.10).
            .confirmationDialog(L10n.Chat.deleteTitle, isPresented: deleteDialogShown, titleVisibility: .visible,
                                presenting: viewModel.deleteCandidate) { row in
                if row.canDeleteForEveryone {
                    Button(L10n.Chat.deleteForEveryone, role: .destructive) { Task { await viewModel.deleteForEveryone(row) } }
                }
                Button(L10n.Chat.deleteForMe, role: .destructive) { viewModel.deleteForMe(row) }
                Button(L10n.Common.actionCancel, role: .cancel) { viewModel.deleteCandidate = nil }
            }
    }

    /// Лента событий у нижнего края: при открытии — к «Новые сообщения» или к последней строке, новая последняя
    /// строка — к ней (15.10, ERR-0226: ленивые строки разной высоты сдвигали низ `defaultScrollAnchor`).
    private var timeline: some View {
        // Строки ленты (вычисляются один раз за проход).
        let entries = viewModel.entries
        return ScrollViewReader { proxy in
            ScrollView {
                LazyVStack(spacing: InlySpacing.s) {
                    if entries.isEmpty, let emptyText = viewModel.emptyText {
                        // Плашка: подсказка не теряется на узоре (C-0126).
                        InlyHintText(text: emptyText, alignment: .center)
                            .padding(InlySpacing.m)
                            .background(InlyColor.surfaceCard, in: RoundedRectangle(cornerRadius: InlyRadius.banner))
                            .padding(.top, InlySpacing.screen)
                    }
                    ForEach(entries) { entry in
                        switch entry {
                        case .day(_, let title): InlyDaySeparator(title: title)
                        case .newMessages: InlyDaySeparator(title: L10n.Chat.newMessages, highlighted: true)
                        case .service(_, let text): InlyDaySeparator(title: text)
                        case .call(let item):
                            InlyEventBubble(symbol: item.symbol, title: item.title, detail: item.detail, isMine: item.isMine,
                                            showsTail: item.showsTail)
                        case .message(let row):
                            if viewModel.isSearching {
                                // Найденное: касание — показать в чате (меню — после выхода из поиска).
                                ChatMessageView(row: row, videoNoteURL: viewModel.videoNoteURL(row), stickers: viewModel.stickers) { _ in }
                                    .allowsHitTesting(false)
                                    .overlay {
                                        Color.clear.contentShape(Rectangle())
                                            .onTapGesture { viewModel.showInChat(messageID: row.id) }
                                    }
                                    .accessibilityAddTraits(.isButton)
                                    .accessibilityAction { viewModel.showInChat(messageID: row.id) }
                            } else {
                                ChatMessageView(row: row, videoNoteURL: viewModel.videoNoteURL(row), stickers: viewModel.stickers,
                                                onShowVoteButton: {
                                    // Высота изменилась без смены id. Сдвинуть только обрезанную часть пузыря (ERR-0230).
                                    proxy.scrollTo(entry.id)
                                }) { action in
                                    Task { await viewModel.perform(action, on: row) }
                                }
                            }
                        }
                    }
                }
                .padding(.vertical, InlySpacing.m)
                .inlyReadableWidth()
            }
            // Окно чата во всю ширину (владелец 15.10): поля — своей прокрутке.
            .contentMargins(.horizontal, InlySpacing.chatSideInset, for: .scrollContent)
            .defaultScrollAnchor(.bottom)
            .defaultScrollAnchor(.bottom, for: .sizeChanges)
            .onScrollGeometryChange(for: Bool.self) { [measured] geo in
                let fits = geo.contentSize.height + geo.contentInsets.top + geo.contentInsets.bottom <= geo.containerSize.height + 1
                measured.fits = fits
                return fits
            } action: { _, fits in
                // Лента оказалась длиннее экрана уже после открытия — доводим её к цели открытия.
                if !fits, let target = pendingOpenTarget {
                    pendingOpenTarget = nil
                    scroll(proxy, to: target, animated: false)
                }
            }
            .scrollDismissesKeyboard(.interactively)
            // Касание ленты или сообщения убирает клавиатуру, как в WhatsApp (сообщение при этом обрабатывает касание само).
            .simultaneousGesture(TapGesture().onEnded { composerFocused = false })
            .onChange(of: composerFocused) { _, focused in
                // Клавиатура выехала — последняя строка над полем ввода (после анимации клавиатуры).
                guard focused, !contentFits, let last = entries.last?.id else { return }
                Task { @MainActor in
                    try? await Task.sleep(for: .milliseconds(Self.keyboardSettleDelay))
                    withAnimation(.easeOut(duration: 0.2)) { proxy.scrollTo(last, anchor: .bottom) }
                }
            }
            .onChange(of: entries.last?.id, initial: true) { _, last in
                // Поиск и прокрутка к найденному — сами решают, где лента.
                guard !viewModel.isSearching, viewModel.scrollRequest == nil else { return }
                // Первая непустая лента — цель открытия (без анимации); дальше — новая последняя строка (плавно).
                if scrolledOnOpen {
                    guard let last else { return }
                    scroll(proxy, to: ChatTimelineEntry.ScrollTarget(id: last, atTop: false), animated: true)
                } else if let target = ChatTimelineEntry.openingTarget(in: entries) {
                    scrolledOnOpen = true
                    // После первой разметки: тогда уже известно, помещается ли лента (ERR-0016).
                    // Если геометрия ещё не пришла — прокрутит обработчик геометрии.
                    pendingOpenTarget = target
                    Task { @MainActor in
                        await Task.yield()
                        guard !contentFits, pendingOpenTarget != nil else { return }
                        pendingOpenTarget = nil
                        scroll(proxy, to: target, animated: false)
                    }
                }
            }
            .onChange(of: viewModel.scrollRequest) { _, request in
                // Найденное сообщение — в середину экрана, когда вся лента снова на месте.
                guard let request else { return }
                scrolledOnOpen = true
                Task { @MainActor in
                    await Task.yield()
                    withAnimation(.easeOut(duration: 0.25)) { proxy.scrollTo(request, anchor: .center) }
                    viewModel.scrollRequest = nil
                }
            }
        }
    }

    /// Сколько ждать анимации клавиатуры перед прокруткой ленты (мс).
    private static var keyboardSettleDelay: Int { 350 }

    /// Прокрутка к строке: сразу и ещё раз после разметки (высоты ленивых строк досчитываются позже).
    private func scroll(_ proxy: ScrollViewProxy, to target: ChatTimelineEntry.ScrollTarget, animated: Bool) {
        // Край экрана, к которому ставится строка.
        let anchor: UnitPoint = target.atTop ? .top : .bottom
        // Короткая лента: scrollTo к нижнему краю уводил строки под поле ввода при открытии (ERR-0016).
        guard !contentFits else { return }
        proxy.scrollTo(target.id, anchor: anchor)
        Task { @MainActor in
            await Task.yield()
            if animated {
                withAnimation(.easeOut(duration: 0.2)) { proxy.scrollTo(target.id, anchor: anchor) }
            } else {
                proxy.scrollTo(target.id, anchor: anchor)
            }
        }
    }

    /// Поиск по чату (Ф9c): поле и «Отменить» над лентой, пока поиск открыт.
    @ViewBuilder
    private var searchBar: some View {
        if viewModel.isSearching {
            HStack(spacing: InlySpacing.s) {
                InlySearchField(text: $viewModel.searchText, prompt: L10n.Chat.searchPrompt, clearLabel: L10n.Common.actionClear,
                                focusOnAppear: true)
                Button(L10n.Common.actionCancel, action: viewModel.closeSearch)
                    .buttonStyle(.inlyQuiet)
            }
            .padding(.horizontal, InlySpacing.chatSideInset)
            .padding(.vertical, InlySpacing.s)
            .background(InlyColor.screenBackground)
        }
    }

    /// Закреплённые под шапкой (не при поиске): касание — к текущему сообщению и к следующему (более старому, по кругу);
    /// один закреп — крестик «Открепить», несколько — «Все закреплённые» (C-0056).
    @ViewBuilder
    private var pinnedBar: some View {
        let pinned = viewModel.pinnedMessages
        if !viewModel.isSearching, !pinned.isEmpty {
            // Текущий закреп: список стал короче — номер внутри него.
            let current = min(pinnedIndex, pinned.count - 1)
            InlyPinnedMessageBar(title: pinned.count > 1 ? L10n.Chat.pinnedPosition(current + 1, pinned.count) : L10n.Chat.pinnedTitle,
                                 text: pinned[current].text, unpinLabel: L10n.Chat.listUnpin,
                                 onTap: {
                                     viewModel.showMessage(pinned[current].id)
                                     pinnedIndex = (current + 1) % pinned.count
                                 },
                                 onUnpin: { viewModel.unpin(pinned[current].id) },
                                 count: pinned.count, position: current, allLabel: L10n.Chat.pinnedAll,
                                 onShowAll: { showsPinnedList = true })
        }
    }

    /// Плашка идущего звонка группы под шапкой (не при поиске): «Идёт звонок · N» и «Войти» (C-0071).
    @ViewBuilder
    private var groupCallBar: some View {
        if !viewModel.isSearching, let banner = viewModel.groupCallBanner {
            ChatGroupCallBanner(banner: banner, joinLabel: L10n.GroupCall.join, onJoin: viewModel.joinGroupCall)
        }
    }

    /// Своя трансляция в этом чате (C-0118): срок и «Остановить» видны всегда, пока она идёт.
    @ViewBuilder
    private var liveBar: some View {
        if let geo = viewModel.geo, let share = geo.running {
            ChatLiveBanner(until: share.until, onStop: geo.stop)
        }
    }

    /// Точки для открытой карты.
    private var shownPlaces: [ChatMessageRow] {
        guard let id = viewModel.geo?.viewerID else { return [] }
        return ChatLocationViewer.shown(id, in: viewModel.entries)
    }

    /// Лист отправки геопозиции показан.
    private var locationSheetShown: Binding<Bool> {
        Binding(get: { viewModel.geo?.sheetShown == true }, set: { viewModel.geo?.sheetShown = $0 })
    }

    /// Карта показана.
    private var locationViewerShown: Binding<Bool> {
        Binding(get: { viewModel.geo?.viewerID != nil }, set: { shown in if !shown { viewModel.geo?.viewerID = nil } })
    }

    /// Низ экрана: уведомление, композер или подпись; без сообщений — «Позвонить».
    @ViewBuilder
    private var bottomBar: some View {
        VStack(spacing: 0) {
            // Круг предпросмотра записи кружка (C-0054): кадр камеры, кольцо до предела записи, смена камеры.
            if viewModel.videoRecorder.isRecording {
                InlyVideoNoteRecorderView(session: viewModel.videoRecorder.session,
                                          progress: viewModel.videoRecorder.elapsed / VideoNoteRecorder.maxSeconds,
                                          elapsed: ChatAttachment.duration(Int(viewModel.videoRecorder.elapsed * 1000)),
                                          flipLabel: L10n.Chat.videoNoteFlipCamera, onFlip: viewModel.flipVideoNoteCamera)
                    .frame(maxWidth: .infinity)
            }
            if let notice = viewModel.notice {
                InlyInlineBanner(symbol: InlySymbol.errorCircle, message: notice,
                                 actionTitle: viewModel.noticeOpensSettings ? L10n.Chat.attachOpenSettings : L10n.Common.actionClose,
                                 tone: .warning) {
                    if viewModel.noticeOpensSettings { viewModel.openSettings() } else { viewModel.notice = nil }
                }
                    .padding(.horizontal, InlySpacing.chatSideInset)
            }
            if viewModel.canWrite {
                scheduledBar
                linkPreviewBar
                mentionSuggestions
                InlyComposer(text: $viewModel.composerText, prompt: viewModel.composerPrompt, sendLabel: L10n.Chat.composerSend,
                             canSend: viewModel.canSend, accessoryTitle: viewModel.accessoryTitle, accessoryText: viewModel.accessoryText,
                             cancelLabel: L10n.Common.actionCancel, onCancelAccessory: viewModel.cancelAccessory,
                             isFocused: $composerFocused, attachLabel: viewModel.canAttach || viewModel.canShareLocation ? L10n.Chat.attachMenu : nil,
                             attachMenu: attachMenu,
                             stickerLabel: stickerLabel,
                             onSticker: stickerAction,
                             voice: viewModel.voiceControl,
                             onSendLongPress: sendLongPress) {
                    Task { await viewModel.send() }
                }
            } else if let blocked = viewModel.writeBlockedText {
                InlyHintText(text: blocked, alignment: .center)
                    .padding(.vertical, InlySpacing.screenPadding)
                    .padding(.horizontal, InlySpacing.chatSideInset)
                    .frame(maxWidth: .infinity)
                    .background(InlyColor.screenBackground)
            } else if viewModel.canCall {
                Button(action: viewModel.call) { Label(L10n.Contact.detailCall, sova: InlySymbol.call) }
                    .buttonStyle(.inlyPrimary(.wide))
                    .padding(.horizontal, InlySpacing.chatSideInset)
                    .padding(.top, InlySpacing.s)
                    .padding(.bottom, InlySpacing.s + InlySpacing.bottomControls)
                    .background(InlyColor.screenBackground)
            }
        }
    }

    /// Подпись кнопки стикеров композера: наборов нет или идёт правка сообщения — кнопки нет (C-0072).
    private var stickerLabel: String? { viewModel.canStickers ? L10n.Chat.stickerButton : nil }

    /// Кнопка стикеров нажата — лист выбора.
    private var stickerAction: (() -> Void)? {
        // Нет наборов или идёт правка — кнопки нет.
        guard viewModel.canStickers else { return nil }
        return { viewModel.openStickers() }
    }

    /// Долгое нажатие на «Отправить» — «Отправить позже»; при правке сообщения его нет (C-0069).
    private var sendLongPress: (() -> Void)? {
        guard viewModel.editingID == nil else { return nil }
        return { viewModel.sendLater() }
    }

    /// Плашка отложенных над полем ввода (C-0069): «Запланировано: N», касание — список.
    @ViewBuilder
    private var scheduledBar: some View {
        let count = viewModel.scheduled.count
        if count > 0 {
            // Фон экрана: плашка во вставке снизу, лента под ней не должна просвечивать.
            ChatScheduledBar(count: count, onTap: viewModel.openScheduledList)
                .padding(.horizontal, InlySpacing.chatSideInset)
                .padding(.top, InlySpacing.xs)
                .frame(maxWidth: .infinity)
                .background(InlyColor.screenBackground)
        }
    }

    /// Лист отложенных (C-0069): «Отправить сейчас», «Изменить время», «Удалить» у строки.
    private var scheduledListSheet: some View {
        // Строки читаются листом на каждой отрисовке: после действий список обновляется и закрывается, когда опустел.
        let rows = { viewModel.scheduled.map { message in
            ChatScheduledRow(id: message.id, text: scheduledText(message), deliverAt: message.deliverAt ?? Date())
        } }
        return ChatScheduledListSheet(rows: rows, onSendNow: { id in Task { await viewModel.sendScheduledNow(id) } },
                                      onChangeTime: { id, date in
                                          viewModel.rescheduleID = id
                                          Task { await viewModel.schedulePick(date) }
                                      },
                                      onDelete: { id in Task { await viewModel.deleteScheduled(id) } })
    }

    /// Текст строки отложенного: подпись сообщения, а у вложения без подписи — его вид (C-0069).
    private func scheduledText(_ message: ChatMessage) -> String {
        if let text = message.displayText, !text.isEmpty { return text }
        switch message.attachment?.kind {
        case .image: return L10n.Chat.attachKindPhoto
        case .video: return L10n.Chat.attachKindVideo
        case .voice: return L10n.Chat.attachKindVoice
        case .file, nil: return L10n.Chat.attachDocument
        }
    }

    /// Плашка превью ссылки над полем ввода (C-0053): миниатюра, заголовок, сайт и крестик.
    @ViewBuilder
    private var linkPreviewBar: some View {
        if let bar = viewModel.linkPreviewBar {
            HStack(spacing: InlySpacing.s) {
                // Миниатюра картинки превью; пока страница грузится — кольцо.
                ZStack {
                    if bar.loading {
                        ProgressView()
                    } else if let image = viewModel.linkThumbnail(bar.imageFile) {
                        Image(uiImage: image).resizable().scaledToFill()
                            .frame(width: InlySize.avatar, height: InlySize.avatar).clipped()
                    }
                }
                .frame(width: InlySize.avatar, height: InlySize.avatar)
                .background(InlyColor.surfaceCardStroke)
                .clipShape(RoundedRectangle(cornerRadius: InlyRadius.languageChip))
                VStack(alignment: .leading, spacing: InlySpacing.xxxs) {
                    // Заголовок одной строкой (пока грузится — «Загрузка превью…», без заголовка — ссылка).
                    Text(bar.title ?? (bar.loading ? L10n.Chat.linkPreviewLoading : bar.url))
                        .inlyFont(.subheadlineEmphasized)
                        .foregroundStyle(InlyColor.textPrimary)
                        .lineLimit(1)
                    if let site = bar.site {
                        Text(site)
                            .inlyFont(.caption)
                            .foregroundStyle(InlyColor.textSecondary)
                            .lineLimit(1)
                    }
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                // Крестик: превью этой ссылки больше не строится.
                InlyIconButton(symbol: InlySymbol.close, accessibilityLabel: L10n.Chat.linkPreviewDismiss, style: .muted,
                               action: viewModel.dismissLinkPreview)
            }
            .padding(.horizontal, InlySpacing.l)
            .padding(.vertical, InlySpacing.xs)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(InlyColor.surfaceCard)
        }
    }

    /// Подсказки «@» над полем ввода: участники группы с инициалами, касание — «@Имя » (C-0052); пусто — нет списка.
    @ViewBuilder
    private var mentionSuggestions: some View {
        let suggestions = viewModel.mentionSuggestions
        if !suggestions.isEmpty {
            VStack(spacing: 0) {
                ForEach(suggestions) { suggestion in
                    Button {
                        viewModel.pickMention(suggestion)
                    } label: {
                        HStack(spacing: InlySpacing.s) {
                            InlyAvatar(initials: InlyAvatar.initials(of: suggestion.name), size: InlySize.avatarSmall)
                            Text(suggestion.name)
                                .inlyFont(.body)
                                .foregroundStyle(InlyColor.textPrimary)
                                .lineLimit(1)
                            Spacer(minLength: InlySpacing.xxs)
                        }
                        .padding(.horizontal, InlySpacing.chatSideInset)
                        .padding(.vertical, InlySpacing.xs)
                        .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(InlyColor.surfaceCard)
            .accessibilityElement(children: .contain)
            .accessibilityLabel(L10n.Chat.mentionSuggestions)
        }
    }

    /// Шапка, «Позвонить» и меню.
    @ToolbarContentBuilder
    private var toolbar: some ToolbarContent {
        ToolbarItem(placement: .principal) {
            ContactChatHeader(name: viewModel.name, initials: viewModel.initials, image: viewModel.avatar, subtitle: viewModel.subtitle,
                              infoLabel: L10n.Communication.chatInfo, disappearing: viewModel.disappearTimer > 0,
                              onTap: viewModel.openInfo)
        }
        ToolbarItemGroup(placement: .topBarTrailing) {
            // Группа: «Звонок в группе» и «Видеозвонок в группе» — системный звонок и комнату ведёт GroupCallRinger (C-0071).
            if viewModel.canGroupCall {
                InlyIconButton(symbol: InlySymbol.video, accessibilityLabel: L10n.GroupCall.videoCallGroup) {
                    viewModel.groupCall(video: true)
                }
                InlyIconButton(symbol: InlySymbol.call, accessibilityLabel: L10n.GroupCall.chatCall) {
                    viewModel.groupCall(video: false)
                }
            }
            if viewModel.canVideoCall {
                InlyIconButton(symbol: InlySymbol.video, accessibilityLabel: L10n.Communication.chatVideoLabel, action: viewModel.videoCall)
                    .accessibilityIdentifier(AccessibilityID.contactChatVideoCall)
            }
            if viewModel.canCall {
                InlyIconButton(symbol: InlySymbol.call, accessibilityLabel: L10n.Communication.chatCallLabel, action: viewModel.call)
            }
            if viewModel.messagesEnabled {
                Menu {
                    if !viewModel.arrivalPhrases.isEmpty {
                        Button { viewModel.showsArrivalSheet = true } label: { Label(L10n.Chat.arrivalHome, sova: InlySymbol.home) }
                            .accessibilityIdentifier(AccessibilityID.chatArrival)
                    }
                    if viewModel.canShop {
                        Button { showsShopping = true } label: { Label(L10n.Chat.shoppingTitle, sova: InlySymbol.shopping) }
                        Button { showsCalendar = true } label: { Label(L10n.Chat.calendarTitle, sova: InlySymbol.calendar) }
                        Button { showsAlbums = true } label: { Label(L10n.Chat.albumsTitle, sova: InlySymbol.gallery) }
                    }
                    // Исчезающие сообщения — только у того, кто вправе менять таймер (C-0068).
                    if viewModel.canChangeTimer {
                        Button(action: viewModel.openDisappearSheet) {
                            Label(L10n.Chat.disappearTitle + " · " + DisappearTimer.label(viewModel.disappearTimer),
                                  sova: InlySymbol.retention)
                        }
                    }
                    Button(action: viewModel.openSearch) { Label(L10n.Chat.searchAction, sova: InlySymbol.search) }
                    Button(action: viewModel.openInfo) {
                        Label(viewModel.isGroup ? L10n.Groups.infoTitle : L10n.Communication.chatInfo, sova: InlySymbol.contacts)
                    }
                } label: {
                    Image(sova: InlySymbol.more).accessibilityLabel(L10n.Chat.menuMore)
                }
                .accessibilityIdentifier(AccessibilityID.chatMenu)
            }
        }
    }

    /// В простом режиме действия видны сразу. Выбор фразы и список те же, что в меню.
    @ViewBuilder
    private var simpleActions: some View {
        if container.communication.store.simpleMode, !viewModel.isSearching, !composerFocused,
           viewModel.canShop || !viewModel.arrivalPhrases.isEmpty {
            InlyFlowLayout(spacing: InlySpacing.s) { simpleButtons }
            .padding(.horizontal, InlySpacing.chatSideInset)
            .padding(.vertical, InlySpacing.xxs)
            .frame(maxWidth: .infinity)
            .background(InlyColor.surfaceCard)
        }
    }

    /// Клавиатура скрывает кнопки, чтобы оставить место для истории и черновика.
    @ViewBuilder
    private var simpleButtons: some View {
        if !viewModel.arrivalPhrases.isEmpty {
            Button { viewModel.showsArrivalSheet = true } label: {
                Label(L10n.Chat.arrivalHome, sova: InlySymbol.home)
                    .inlyFont(.headline)
                    .fixedSize(horizontal: false, vertical: true)
                    .frame(minHeight: InlySize.minTapHeight)
            }
            .buttonStyle(.inlySecondary)
            .accessibilityHint(L10n.Simple.arrivalHint)
            .accessibilityIdentifier(AccessibilityID.simpleArrival)
        }
        if viewModel.canShop {
            Button { showsShopping = true } label: {
                Label(L10n.Chat.shoppingTitle, sova: InlySymbol.shopping)
                    .inlyFont(.headline)
                    .fixedSize(horizontal: false, vertical: true)
                    .frame(minHeight: InlySize.minTapHeight)
            }
            .buttonStyle(.inlySecondary)
            .accessibilityIdentifier(AccessibilityID.simpleShopping)
            Button { showsCalendar = true } label: {
                Label(L10n.Chat.calendarTitle, sova: InlySymbol.calendar)
                    .inlyFont(.headline)
                    .fixedSize(horizontal: false, vertical: true)
                    .frame(minHeight: InlySize.minTapHeight)
            }
            .buttonStyle(.inlySecondary)
            .accessibilityIdentifier(AccessibilityID.simpleCalendar)
            Button { showsAlbums = true } label: {
                Label(L10n.Chat.albumsTitle, sova: InlySymbol.gallery)
                    .inlyFont(.headline)
                    .fixedSize(horizontal: false, vertical: true)
                    .frame(minHeight: InlySize.minTapHeight)
            }
            .buttonStyle(.inlySecondary)
            .accessibilityIdentifier(AccessibilityID.simpleAlbums)
        }
    }

    /// «Инфо о группе»: лист группы; вышел или меня удалили — экран чата закрывается.
    @ViewBuilder
    private var groupInfoSheet: some View {
        if let groupID = viewModel.groupID,
           let model = GroupInfoViewModel(container: container, groupID: groupID, onLeft: {
               viewModel.showsGroupInfo = false
               dismiss()
           }) {
            GroupInfoSheet(viewModel: model)
        }
    }

    /// Меню «скрепки»: галерея, камера, документ (Ф9b), «Геопозиция» (C-0118); в группе — ещё «Опрос» (C-0070).
    private var attachMenu: [InlyMenuItem] {
        // Файлы сервер может отключить, геопозиция от них не зависит.
        var items = !viewModel.canAttach ? [] : [
            InlyMenuItem(title: L10n.Chat.attachPhotos, symbol: InlySymbol.gallery, action: viewModel.chooseGallery),
            InlyMenuItem(title: L10n.Chat.attachCamera, symbol: InlySymbol.camera, action: viewModel.chooseCamera),
            InlyMenuItem(title: L10n.Chat.attachDocument, symbol: InlySymbol.document, action: viewModel.chooseDocument),
        ]
        if viewModel.canShareLocation, let geo = viewModel.geo {
            items.append(InlyMenuItem(title: L10n.Chat.locationTitle, symbol: InlySymbol.location, action: geo.open))
        }
        // Опросы живут только в группах: личному чату они не нужны (ADR-077 п.1).
        if viewModel.isGroup {
            items.append(InlyMenuItem(title: L10n.Chat.attachPoll, symbol: InlySymbol.pinnedList, action: viewModel.openPollSheet))
        }
        return items
    }

    /// Вопрос «Закрыть опрос?» показан (закрытие необратимо, ADR-077 п.2).
    private var pollCloseShown: Binding<Bool> {
        Binding(get: { viewModel.pollCloseID != nil }, set: { shown in if !shown { viewModel.cancelClosePoll() } })
    }

    /// Вопрос «Удалить» показан.
    private var deleteDialogShown: Binding<Bool> {
        Binding(get: { viewModel.deleteCandidate != nil }, set: { shown in if !shown { viewModel.deleteCandidate = nil } })
    }
}

#if DEBUG
#Preview("Чат с контактом") {
    // Контейнер превью с демо-контактами и перепиской.
    let container = AppContainer.preview()
    NavigationStack {
        ContactChatScreen(viewModel: ContactChatViewModel(container: container, contactID: CommunicationPreviewData.anna.id))
    }
    .environment(container)
    .preferredColorScheme(.dark)
    .onAppear {
        CommunicationPreviewData.fill(container.communication)
        ChatPreviewData.fill(container.messages)
    }
}
#endif
