//
//  CommunicationNewChatMenu.swift
//  Inly · Общение · Подвью
//
//  Что делает: круглая кнопка «+» в шапке «Чатов» с меню: «Новая группа» (C-0051, только когда группы включены),
//  «Добавить контакт» (написать и позвонить) и «Позвонить по ссылке».
//  Зачем: владелец 15.10 — одна кнопка напротив заголовка вместо двух больших, ближе к WhatsApp; теперь с контактом
//  можно не только звонить, но и писать, а с группой — переписываться.
//  Связи: CommunicationScreen, CommunicationViewModel (newGroup, addContact, callByLink), AccessibilityID.
//

import SwiftUI

/// Кнопка «+» с меню нового чата.
struct CommunicationNewChatMenu: View {
    /// «Новая группа»; `nil` — группы выключены на сервере, пункта нет.
    var onNewGroup: (() -> Void)?
    /// «Добавить контакт».
    let onAddContact: () -> Void
    /// «Позвонить по ссылке».
    let onCallByLink: () -> Void

    /// Меню и круглая кнопка.
    var body: some View {
        Menu {
            if let onNewGroup {
                Button(action: onNewGroup) { Label(L10n.Groups.createTitle, sova: InlySymbol.group) }
                    .accessibilityIdentifier(AccessibilityID.communicationNewGroup)
            }
            Button(action: onAddContact) { Label(L10n.Communication.actionAddContact, sova: InlySymbol.personAdd) }
                .accessibilityIdentifier(AccessibilityID.communicationAddContact)
            Button(action: onCallByLink) { Label(L10n.Communication.actionCallByLink, sova: InlySymbol.link) }
                .accessibilityIdentifier(AccessibilityID.communicationCallByLink)
        } label: {
            Image(sova: InlySymbol.newChat)
                .inlyFont(.headline)
                .foregroundStyle(InlyColor.onAccent)
                .frame(width: InlySize.avatar, height: InlySize.avatar)
                .background(InlyColor.accent, in: Circle())
                .frame(minWidth: InlySize.minTapHeight, minHeight: InlySize.minTapHeight)
                .contentShape(Rectangle())
        }
        .accessibilityLabel(L10n.Chat.listNewChat)
        .accessibilityIdentifier(AccessibilityID.communicationNewChat)
    }
}

#if DEBUG
#Preview("Чаты: кнопка «+»") {
    HStack {
        InlyHeroTitle(L10n.Chat.listTitle)
        Spacer()
        CommunicationNewChatMenu(onAddContact: {}, onCallByLink: {})
    }
    .padding()
    .inlyPreviewCanvas()
}
#endif
