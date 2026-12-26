//
//  InlyComposer.swift
//  Inly · Дизайн-система · Общение
//
//  Что делает: нижняя панель чата — «скрепка» (вложения), многострочное поле (растёт до нескольких строк), кнопка
//  «Отправить», а при пустом поле — кнопка записи: микрофон голосового или камера видеокружка (C-0054); удержать —
//  запись, влево — отмена, вверх — «замок», отпустить — отправить (Ф9b). Над полем — необязательная полоска
//  «Ответ <имени>» / «Изменение сообщения» с цитатой и крестиком. Долгое нажатие на «Отправить» — «Отправить позже»
//  (C-0069). Между «скрепкой» и полем — кнопка стикеров (C-0072).
//  Зачем: 2.0-B, Ф9 (владелец 12.10: чат «как в WhatsApp»); тексты и подписи VoiceOver приходят готовыми (ADR-0009).
//  Связи: ContactChatScreen (композер чата), CallChatSheet (чат с гостем), InlyVoiceControl, InlyIconButton, InlyColor,
//  InlySymbol.
//

import SwiftUI

/// Композер чата.
struct InlyComposer: View {
    /// Текст поля.
    @Binding var text: String
    /// Подсказка в пустом поле.
    let prompt: String
    /// Подпись VoiceOver кнопки «Отправить».
    let sendLabel: String
    /// Можно отправить (есть текст, нет блокировки).
    var canSend = true
    /// Полоска над полем: заголовок («Ответ Анне», «Изменение»); `nil` — без полоски.
    var accessoryTitle: String?
    /// Полоска над полем: цитата.
    var accessoryText: String?
    /// Подпись VoiceOver крестика полоски.
    var cancelLabel = ""
    /// Крестик полоски.
    var onCancelAccessory: () -> Void = {}
    /// Текст изменился (для «печатает…»).
    var onEditing: () -> Void = {}
    /// Курсор в поле (клавиатура открыта); экран чата убирает клавиатуру касанием ленты и поднимает ленту (Ф9c).
    var isFocused: Binding<Bool> = .constant(false)
    /// «Скрепка» слева — подпись VoiceOver; nil — без неё (вложения выключены, Ф9b).
    var attachLabel: String?
    /// Меню «скрепки» (галерея, камера, документ) — открывается у кнопки.
    var attachMenu: [InlyMenuItem] = []
    /// Кнопка стикеров внутри поля (C-0072) — подпись VoiceOver; nil — кнопки нет (нет наборов или идёт правка).
    var stickerLabel: String?
    /// Кнопка стикеров нажата — лист выбора.
    var onSticker: (() -> Void)?
    /// Голосовое: микрофон вместо «Отправить» при пустом поле; nil — без микрофона (Ф9b).
    var voice: InlyVoiceControl?
    /// Долгое нажатие на «Отправить» — «Отправить позже» (C-0069); nil — долгого нажатия нет.
    var onSendLongPress: (() -> Void)?
    /// «Отправить».
    let onSend: () -> Void

    /// Фокус поля внутри компонента (синхронизируется с `isFocused`).
    @FocusState private var focused: Bool
    /// Жест микрофона начался (палец на кнопке).
    @State private var voiceDragStarted = false
    /// Жест микрофона уже закончился отменой или замком.
    @State private var voiceDragHandled = false

    /// Полоска, поле и кнопка.
    var body: some View {
        VStack(spacing: InlySpacing.xs) {
            if let accessoryTitle {
                HStack(spacing: InlySpacing.s) {
                    Rectangle().fill(InlyColor.accent).frame(width: InlySize.quoteBar)
                    VStack(alignment: .leading, spacing: InlySpacing.xxxs) {
                        Text(accessoryTitle).inlyFont(.captionBold).foregroundStyle(InlyColor.accent)
                        if let accessoryText {
                            Text(accessoryText).inlyFont(.caption).foregroundStyle(InlyColor.textSecondary).lineLimit(1)
                        }
                    }
                    Spacer(minLength: InlySpacing.s)
                    InlyIconButton(symbol: InlySymbol.close, accessibilityLabel: cancelLabel, style: .muted, action: onCancelAccessory)
                }
                .fixedSize(horizontal: false, vertical: true)
            }
            HStack(alignment: .bottom, spacing: InlySpacing.s) {
                if voice?.isRecording != true, let attachLabel, !attachMenu.isEmpty {
                    Menu {
                        ForEach(attachMenu) { item in
                            Button(action: item.action) { Label(item.title, sova: item.symbol) }
                        }
                    } label: {
                        Image(sova: InlySymbol.attach)
                            .inlyFont(.headline)
                            .foregroundStyle(InlyColor.textSecondary)
                            .frame(minWidth: InlySize.minTapHeight, minHeight: InlySize.minTapHeight)
                    }
                    .accessibilityLabel(attachLabel)
                    .accessibilityIdentifier(AccessibilityID.chatAttach)
                }
                // Поле не убирается на время записи — только прячется под строкой записи: иначе теряет фокус и клавиатура
                // падает вместе с микрофоном под пальцем (ERR-0237, владелец 16.10).
                ZStack(alignment: .bottomTrailing) {
                    field
                        .opacity(voice?.isRecording == true ? 0 : 1)
                        .allowsHitTesting(voice?.isRecording != true)
                        .accessibilityHidden(voice?.isRecording == true)
                    if let voice, voice.isRecording { recordingRow(voice) } else { stickerButton }
                }
                trailingButton
            }
        }
        // На iPad — та же колонка, что у ленты сообщений (C-0028); фон остаётся во всю ширину.
        .inlyReadableWidth()
        .padding(.horizontal, InlySpacing.chatSideInset)
        .padding(.top, InlySpacing.s)
        .padding(.bottom, InlySpacing.s + InlySpacing.bottomControls)
        .background(InlyColor.screenBackground)
    }

    /// Стикеры (C-0072): кнопка внутри поля справа — полю достаётся вся ширина строки (C-0126).
    @ViewBuilder
    private var stickerButton: some View {
        if let stickerLabel, let onSticker {
            Button(action: onSticker) {
                Image(sova: InlySymbol.sticker)
                    .inlyFont(.headline)
                    .foregroundStyle(InlyColor.textSecondary)
                    .frame(minWidth: InlySize.minTapHeight, minHeight: InlySize.minTapHeight)
                    .contentShape(Rectangle())
            }
            .accessibilityLabel(stickerLabel)
        }
    }

    /// Поле ввода.
    private var field: some View {
        TextField(prompt, text: $text, prompt: Text(prompt).foregroundStyle(InlyColor.textSecondary), axis: .vertical)
            .inlyFont(.body)
            .lineLimit(1...InlySize.composerMaxLines)
            .padding(.leading, InlySpacing.m)
            .padding(.trailing, onSticker == nil ? InlySpacing.m : InlySize.minTapHeight)
            .padding(.vertical, InlySpacing.s)
            .frame(minHeight: InlySize.minTapHeight)
            .background(InlyColor.surfaceCard, in: RoundedRectangle(cornerRadius: InlyRadius.banner))
            .overlay(RoundedRectangle(cornerRadius: InlyRadius.banner).stroke(InlyColor.surfaceCardStroke))
            .onChange(of: text) { _, _ in onEditing() }
            .focused($focused)
            .onChange(of: focused) { _, now in if isFocused.wrappedValue != now { isFocused.wrappedValue = now } }
            .onChange(of: isFocused.wrappedValue) { _, wanted in if focused != wanted { focused = wanted } }
    }

    /// Кнопка справа: «Отправить» записи с замком, микрофон при пустом поле или «Отправить» текста.
    @ViewBuilder
    private var trailingButton: some View {
        // Поле пустое (микрофон вместо самолётика).
        let empty = text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
        if let voice, voice.isRecording, voice.isLocked {
            roundButton(InlySymbol.send, label: voice.sendLabel, active: true, action: voice.onFinish)
        } else if let voice, voice.isRecording || (empty && accessoryTitle == nil) {
            micButton(voice)
        } else {
            sendButton(active: canSend)
                .disabled(!canSend)
        }
    }

    /// Кнопка «Отправить»: касание — сразу; `onSendLongPress` — удержание открывает «Отправить позже» (C-0069).
    @ViewBuilder
    private func sendButton(active: Bool) -> some View {
        // Долгое нажатие и касание — взаимоисключающие: сработавшее удержание отменяет касание, иначе ушло бы дважды.
        if let onSendLongPress {
            let sendLater = ExclusiveGesture(LongPressGesture(minimumDuration: Self.sendLongPressDelay), TapGesture())
            circle(InlySymbol.send, active: active)
                .contentShape(Circle())
                .gesture(sendLater.onEnded { result in
                    switch result {
                    case .first: onSendLongPress()
                    case .second: onSend()
                    }
                })
                .accessibilityElement()
                .accessibilityLabel(sendLabel)
                .accessibilityAddTraits(.isButton)
                .accessibilityAction { onSend() }
        } else {
            roundButton(InlySymbol.send, label: sendLabel, active: active, action: onSend)
        }
    }

    /// Сколько держать «Отправить», чтобы открылся лист времени (с, как долгое нажатие iOS).
    private static let sendLongPressDelay: TimeInterval = 0.5

    /// Круглая кнопка справа: самолётик в круге (владелец 15.10), как в WhatsApp.
    private func roundButton(_ symbol: String, label: String, active: Bool, action: @escaping () -> Void) -> some View {
        Button(action: action) { circle(symbol, active: active) }
            .accessibilityLabel(label)
    }

    /// Круг кнопки: значок на акценте или карточке, зона касания не меньше 44 pt.
    private func circle(_ symbol: String, active: Bool) -> some View {
        Image(sova: symbol)
            .inlyFont(.headline)
            .foregroundStyle(active ? InlyColor.onAccent : InlyColor.textSecondary)
            .frame(width: InlySize.avatar, height: InlySize.avatar)
            .background(active ? InlyColor.accent : InlyColor.surfaceCard, in: Circle())
            .frame(minWidth: InlySize.minTapHeight, minHeight: InlySize.minTapHeight)
    }

    /// Кнопка записи: микрофон голосового или камера видеокружка (C-0054); удержать — запись, влево — отмена,
    /// вверх — замок, отпустить — отправить.
    private func micButton(_ voice: InlyVoiceControl) -> some View {
        Image(sova: voice.videoMode ? InlySymbol.video : InlySymbol.voiceRecord)
            .inlyFont(.headline)
            .foregroundStyle(InlyColor.onAccent)
            .frame(width: InlySize.avatar, height: InlySize.avatar)
            .background(voice.isRecording ? InlyColor.error : InlyColor.accent, in: Circle())
            .scaleEffect(voice.isRecording ? InlyScale.voiceRecording : 1)
            .frame(minWidth: InlySize.minTapHeight, minHeight: InlySize.minTapHeight)
            .contentShape(Rectangle())
            .gesture(
                // В координатах экрана: сдвиг композера (клавиатура, полоска над полем) — не «влево» и не «вверх» пальца.
                DragGesture(minimumDistance: 0, coordinateSpace: .global)
                    .onChanged { value in
                        if !voiceDragStarted {
                            voiceDragStarted = true
                            voiceDragHandled = false
                            voice.onStart()
                        }
                        guard !voiceDragHandled else { return }
                        // Куда ушёл палец от точки касания.
                        let dx = value.location.x - value.startLocation.x
                        let dy = value.location.y - value.startLocation.y
                        if dx < -InlySpacing.voiceCancelDistance {
                            voiceDragHandled = true
                            voice.onCancel()
                        } else if dy < -InlySpacing.voiceLockDistance {
                            voiceDragHandled = true
                            voice.onLock()
                        }
                    }
                    .onEnded { _ in
                        if voiceDragStarted, !voiceDragHandled { voice.onFinish() }
                        voiceDragStarted = false
                        voiceDragHandled = false
                    }
            )
            .accessibilityElement()
            .accessibilityLabel(recordLabel(voice))
            .accessibilityAddTraits(.isButton)
            // VoiceOver не удерживает: двойное касание — запись с «замком», дальше — «Отправить» или корзина.
            .accessibilityAction {
                voice.onStart()
                voice.onLock()
            }
            .sensoryFeedback(.impact(weight: .medium), trigger: voice.isRecording)
    }

    /// Подпись кнопки записи для VoiceOver: что записывает и как переключить режим (C-0054).
    private func recordLabel(_ voice: InlyVoiceControl) -> String {
        [voice.recordLabel, voice.modeLabel].filter { !$0.isEmpty }.joined(separator: ". ")
    }

    /// Строка записи вместо поля: без замка — время и «влево — отмена», с замком — корзина и время.
    private func recordingRow(_ voice: InlyVoiceControl) -> some View {
        HStack(spacing: InlySpacing.s) {
            if voice.isLocked {
                InlyIconButton(symbol: InlySymbol.delete, accessibilityLabel: voice.deleteLabel, style: .muted, action: voice.onCancel)
            }
            Circle().fill(InlyColor.error).frame(width: InlySpacing.s, height: InlySpacing.s).accessibilityHidden(true)
            Text(voice.elapsed).inlyFont(.body).monospacedDigit()
            Spacer(minLength: InlySpacing.s)
            if !voice.isLocked {
                Label(voice.cancelHint, sova: InlySymbol.voiceCancel)
                    .inlyFont(.footnote)
                    .foregroundStyle(InlyColor.textSecondary)
                Image(sova: InlySymbol.voiceLock)
                    .inlyFont(.footnote)
                    .foregroundStyle(InlyColor.textSecondary)
                    .accessibilityLabel(voice.lockLabel)
            }
        }
        .frame(minHeight: InlySize.minTapHeight)
        .padding(.horizontal, InlySpacing.m)
        .background(InlyColor.surfaceCard, in: RoundedRectangle(cornerRadius: InlyRadius.banner))
    }
}

#if DEBUG
#Preview("Композер") {
    // Тексты полей превью.
    @Previewable @State var empty = ""
    @Previewable @State var reply = String("Sure, at 8")
    VStack {
        Spacer()
        InlyComposer(text: $empty, prompt: String("Message"), sendLabel: String("Send"), canSend: false, attachLabel: String("Attach"),
                     attachMenu: [InlyMenuItem(title: String("Photos"), symbol: InlySymbol.gallery) {}],
                     voice: InlyVoiceControl(recordLabel: String("Hold to record"), cancelHint: String("Slide to cancel"),
                                             lockLabel: String("Lock"), deleteLabel: String("Delete"), sendLabel: String("Send"),
                                             onStart: {}, onCancel: {}, onLock: {}, onFinish: {})) {}
        InlyComposer(text: $empty, prompt: String("Message"), sendLabel: String("Send"),
                     voice: InlyVoiceControl(isRecording: true, elapsed: String("0:07"), recordLabel: String("Hold to record"),
                                             cancelHint: String("Slide to cancel"), lockLabel: String("Lock"), deleteLabel: String("Delete"),
                                             sendLabel: String("Send"), onStart: {}, onCancel: {}, onLock: {}, onFinish: {})) {}
        InlyComposer(text: $reply, prompt: String("Message"), sendLabel: String("Send"), accessoryTitle: String("Reply to Anna"),
                     accessoryText: String("Can you call me tonight?"), cancelLabel: String("Cancel")) {}
    }
    .inlyPreviewCanvas()
}
#endif
