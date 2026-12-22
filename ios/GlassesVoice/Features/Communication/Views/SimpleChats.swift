//
//  SimpleChats.swift
//  Inly · Общение · Простой режим
//
//  Что делает: карточки избранного и выбор контактов и групп на этой вкладке.
//  Зачем: голосовой вызов — отдельная крупная кнопка, касание имени всегда открывает переписку.
//  Связи: CommunicationScreen, CommunicationViewModel, ContactsStore, InlyAvatar (C-0114).
//

import SwiftUI

/// Начало вкладки чатов в простом режиме.
struct SimpleChats: View {
    /// Текущий список на этом устройстве.
    let model: CommunicationViewModel
    /// Положение внутри вкладки. При выборе касание меняет только отметку.
    enum Page {
        /// Избранные.
        case favorites
        /// Выбор избранного.
        case choose
        /// Обычный список чатов.
        case all
    }
    /// Переход между карточками, выбором и обычным списком.
    @Binding var page: Page
    /// При увеличении шрифта подписи получают всю ширину.
    @Environment(\.dynamicTypeSize) private var typeSize

    /// «Все чаты» доступно и при пустом избранном.
    var body: some View {
        VStack(alignment: .leading, spacing: InlySpacing.l) {
            if page == .choose {
                choices
            } else {
                favorites
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }

    /// При обычном шрифте заголовок и переход помещаются в одной строке.
    private var favorites: some View {
        let candidates = model.simpleCandidates
        let rows = model.favorites(in: candidates)
        let layout = typeSize >= .xxLarge ? AnyLayout(VStackLayout(alignment: .leading, spacing: InlySpacing.s))
                                          : AnyLayout(HStackLayout(spacing: InlySpacing.m))
        return Group {
            layout {
                Text(L10n.Simple.favorites)
                    .inlyFont(.pageTitle)
                    .accessibilityAddTraits(.isHeader)
                    .frame(maxWidth: .infinity, alignment: .leading)
                Button { page = .all } label: {
                    Text(L10n.Simple.all)
                        .inlyFont(.headline)
                        .fixedSize(horizontal: false, vertical: true)
                        .frame(minHeight: InlySize.minTapHeight)
                }
                .buttonStyle(.inlySecondary)
                .accessibilityIdentifier(AccessibilityID.simpleAll)
            }
            if rows.isEmpty {
                Text(candidates.isEmpty ? L10n.Simple.none : L10n.Simple.empty)
                    .inlyFont(.body)
            }
            ForEach(rows) { row in
                card(row)
            }
            if !candidates.isEmpty {
                Button { page = .choose } label: {
                    actionLabel(L10n.Simple.choose, symbol: InlySymbol.edit)
                        .inlyFont(.headline)
                        .fixedSize(horizontal: false, vertical: true)
                        .frame(minHeight: InlySize.minTapHeight)
                }
                .buttonStyle(.inlySecondary(fullWidth: true))
                .accessibilityIdentifier(AccessibilityID.simpleChoose)
            }
        }
    }

    /// На двух самых крупных кеглях декоративная иконка отняла бы у надписи целое слово.
    @ViewBuilder
    private func actionLabel(_ title: String, symbol: String) -> some View {
        if typeSize >= .accessibility4 {
            Text(title)
        } else {
            Label(title, sova: symbol)
        }
    }

    /// Имя и аватар — отдельная кнопка. Группу нельзя вызвать случайно.
    private func card(_ row: ContactRowModel) -> some View {
        VStack(spacing: InlySpacing.m) {
            Button { model.open(contactID: row.id) } label: {
                identity(row) {
                    actionLabel(L10n.Simple.open, symbol: row.isGroup ? InlySymbol.group : InlySymbol.message)
                        .inlyFont(.bodyEmphasized)
                        .foregroundStyle(InlyColor.accent)
                    if row.unread > 0 {
                        Text(L10n.Simple.unread(row.unread)).inlyFont(.body)
                    }
                }
            }
            .buttonStyle(.plain)
            .accessibilityIdentifier(AccessibilityID.simpleOpen)
            if row.canCall {
                Button { Task { await model.callFavorite(row.id) } } label: {
                    actionLabel(L10n.Call.setupCall, symbol: InlySymbol.call)
                        .inlyFont(.sheetTitle)
                        .fixedSize(horizontal: false, vertical: true)
                        .frame(minHeight: InlySize.minTapHeight)
                }
                .buttonStyle(.inlyPrimary(.wide))
                .disabled(!model.canStartFavoriteCall)
                .accessibilityLabel(L10n.Simple.callName(row.title))
                .accessibilityIdentifier(AccessibilityID.simpleCall)
            }
        }
        .inlyCard()
        .accessibilityElement(children: .contain)
    }

    /// Отметка видна и озвучивается независимо от цвета.
    private var choices: some View {
        let store = model.service.store
        return Group {
            Text(L10n.Simple.choose).inlyFont(.screenTitle).accessibilityAddTraits(.isHeader)
            LazyVStack(spacing: InlySpacing.m) {
                ForEach(model.simpleCandidates) { row in
                    let selected = store.favorites.contains(row.id)
                    Button { store.setFavorite(!selected, for: row.id) } label: {
                        HStack(spacing: InlySpacing.m) {
                            identity(row) {
                                if row.isGroup { Text(L10n.Groups.chatUntitled).inlyFont(.body) }
                            }
                            Image(sova: selected ? InlySymbol.groupSelected : InlySymbol.groupUnselected)
                                .inlyFont(.sheetTitle)
                                .foregroundStyle(selected ? InlyColor.accent : InlyColor.textSecondary)
                                .accessibilityHidden(true)
                        }
                        .inlyCard()
                        .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                    .accessibilityAddTraits(selected ? .isSelected : [])
                    .accessibilityIdentifier(AccessibilityID.simpleOption)
                }
            }
        }
    }

    /// Перенос длинного имени без сокращения. На крупных кеглях имя помещается под аватаром.
    private func identity<Detail: View>(_ row: ContactRowModel, @ViewBuilder detail: () -> Detail) -> some View {
        let layout = typeSize.isAccessibilitySize ? AnyLayout(VStackLayout(alignment: .leading, spacing: InlySpacing.s))
                                                  : AnyLayout(HStackLayout(spacing: InlySpacing.l))
        return layout {
            InlyAvatar(initials: row.initials, size: page == .choose ? InlySize.avatar : InlySize.avatarLarge, image: row.avatar)
            VStack(alignment: .leading, spacing: InlySpacing.xs) {
                Text(row.title).inlyFont(.screenTitle)
                detail()
            }
            .multilineTextAlignment(.leading)
            .fixedSize(horizontal: false, vertical: true)
            .frame(maxWidth: .infinity, alignment: .leading)
        }
        .frame(minHeight: InlySize.minTapHeight)
        .contentShape(Rectangle())
    }
}

#if DEBUG
#Preview("Простой режим") {
    let container = AppContainer.preview()
    InlyScreenScaffold {
        SimpleChats(model: CommunicationViewModel(container: container), page: .constant(.favorites))
            .onAppear {
                CommunicationPreviewData.fill(container.communication)
                container.communication.store.setFavorite(true, for: CommunicationPreviewData.anna.id)
            }
    }
}
#endif
