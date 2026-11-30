//
//  InlySwipeRow.swift
//  Inly · Кит / Управление
//
//  Что делает: строка со свайпом в обычном `ScrollView` (системный `.swipeActions` работает только в `List`): вправо —
//  действия слева (закрепить), влево — справа (без звука, архив, удалить); открытая строка одна на список (`openID`),
//  касание мимо кнопок закрывает её (сама открытая строка касаний не принимает — 15.10: касание кнопки открывало чат);
//  для VoiceOver те же действия — `accessibilityActions`.
//  Зачем: 2.0-B, Ф9c — строка чата «как в WhatsApp» (владелец 12.10: «удалить чат свайпом»); список «Общения» — карточки
//  в `ScrollView`, менять его на `List` — терять вид кита.
//  Связи: InlySwipeAction, InlyHorizontalPan (жест), InlySize.swipeAction, CommunicationChatRow.
//

import SwiftUI

/// Строка с действиями свайпа.
struct InlySwipeRow<Content: View>: View {
    /// Id строки (для `openID`).
    let id: String
    /// Какая строка списка открыта (nil — ни одна).
    @Binding var openID: String?
    /// Действия слева (видны при свайпе вправо).
    var leading: [InlySwipeAction] = []
    /// Действия справа (видны при свайпе влево).
    var trailing: [InlySwipeAction] = []
    /// Содержимое строки.
    @ViewBuilder let content: () -> Content

    /// Сдвиг открытой строки (влево — отрицательный).
    @State private var restOffset: CGFloat = 0
    /// Сдвиг пальцем поверх `restOffset`.
    @State private var dragOffset: CGFloat = 0

    /// Сколько надо протащить, чтобы строка осталась открытой (доля ширины кнопок).
    private static var openThreshold: CGFloat { 0.35 }
    /// Скорость «броска», с которой строка открывается или закрывается без учёта расстояния (pt/с).
    private static var flickVelocity: CGFloat { 500 }

    /// Ширина кнопок слева.
    private var leadingWidth: CGFloat { CGFloat(leading.count) * InlySize.swipeAction }
    /// Ширина кнопок справа.
    private var trailingWidth: CGFloat { CGFloat(trailing.count) * InlySize.swipeAction }
    /// Итоговый сдвиг в пределах кнопок.
    private var offset: CGFloat { min(leadingWidth, max(-trailingWidth, restOffset + dragOffset)) }

    /// Сдвигаемое содержимое, «ловушка» касаний открытой строки и кнопки в открытой части поверх.
    var body: some View {
        ZStack {
            content()
                // Непрозрачная подложка как у карточки (фон экрана + полупрозрачный цвет карточки): не светлеет от
                // двойного наложения.
                .background(InlyColor.surfaceCard)
                .background(InlyColor.screenBackground)
                .offset(x: offset)
                // Открытая или тянущаяся строка касаний не принимает: чат не открывается ни по кнопке, ни после свайпа.
                .allowsHitTesting(restOffset == 0 && dragOffset == 0)
                .accessibilityActions {
                    ForEach(leading + trailing) { item in
                        Button(item.title, action: item.action)
                    }
                }
            if restOffset != 0 {
                // Касание мимо кнопок закрывает строку.
                Color.clear.contentShape(Rectangle()).onTapGesture { close() }
            }
            HStack(spacing: 0) {
                // Кнопки только в открытой части: `clipped` прячет остальное, `contentShape` — не даёт ловить касания.
                buttons(leading).frame(width: max(0, offset), alignment: .leading).clipped().contentShape(Rectangle())
                Spacer(minLength: 0)
                buttons(trailing).frame(width: max(0, -offset), alignment: .trailing).clipped().contentShape(Rectangle())
            }
            .allowsHitTesting(restOffset != 0)
        }
        .clipped()
        .gesture(InlyHorizontalPan(onChange: { dragOffset = $0 }, onEnd: finishDrag))
        .onChange(of: openID) { _, open in
            if open != id, restOffset != 0 { withAnimation(.snappy) { restOffset = 0 } }
        }
    }

    /// Кнопки одной стороны во всю ширину (рамку открытой части задаёт `body`).
    private func buttons(_ actions: [InlySwipeAction]) -> some View {
        HStack(spacing: 0) {
            ForEach(actions) { item in
                Button {
                    close()
                    item.action()
                } label: {
                    VStack(spacing: InlySpacing.xxs) {
                        Image(sova: item.symbol).inlyFont(.headline)
                        Text(item.title).inlyFont(.caption2Semibold).lineLimit(1).minimumScaleFactor(0.7)
                    }
                    .foregroundStyle(item.foreground)
                    .frame(width: InlySize.swipeAction)
                    .frame(maxHeight: .infinity)
                    .background(item.background)
                }
                .buttonStyle(.plain)
                .accessibilityHidden(true)
            }
        }
        .fixedSize(horizontal: true, vertical: false)
    }

    /// Палец отпущен: открыть сторону (протащили дальше порога или бросили) или вернуть строку на место.
    private func finishDrag(_ shift: CGFloat, _ velocity: CGFloat) {
        // Где остановилась бы строка.
        let final = restOffset + shift
        withAnimation(.snappy) {
            dragOffset = 0
            if !trailing.isEmpty, final < -trailingWidth * Self.openThreshold || (velocity < -Self.flickVelocity && final < 0) {
                restOffset = -trailingWidth
                openID = id
            } else if !leading.isEmpty, final > leadingWidth * Self.openThreshold || (velocity > Self.flickVelocity && final > 0) {
                restOffset = leadingWidth
                openID = id
            } else {
                restOffset = 0
                if openID == id { openID = nil }
            }
        }
    }

    /// Вернуть строку на место.
    private func close() {
        withAnimation(.snappy) {
            restOffset = 0
            dragOffset = 0
        }
        if openID == id { openID = nil }
    }
}

#if DEBUG
#Preview("Строка со свайпом") {
    // Открытая строка превью.
    @Previewable @State var open: String?
    VStack(spacing: 0) {
        ForEach(["Anna", "Mark"], id: \.self) { name in
            InlySwipeRow(id: name, openID: $open,
                         leading: [InlySwipeAction(title: String("Pin"), symbol: InlySymbol.pin, role: .accent) {}],
                         trailing: [InlySwipeAction(title: String("Mute"), symbol: InlySymbol.mute) {},
                                    InlySwipeAction(title: String("Archive"), symbol: InlySymbol.archive) {},
                                    InlySwipeAction(title: String("Delete"), symbol: InlySymbol.delete, role: .destructive) {}]) {
                InlyContactRow(title: name, subtitle: String("See you tomorrow!"), initials: String(name.prefix(1))) {}
            }
            Divider()
        }
    }
    .inlyCard()
    .inlyPreviewCanvas()
}
#endif
