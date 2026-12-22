//
//  ChatShoppingSheet.swift
//  Inly · Экран контакта · Подвью
//
//  Что делает: общий список группы с быстрым вводом, отметками и редактированием покупок.
//  Зачем: в магазине строка отмечается одним касанием, а неотправленные изменения видны и без сети.
//  Связи: ContactChatScreen, ContactChatViewModel+Shopping, InlySheetScaffold, ShoppingList (C-0112).
//

import SwiftUI

/// Покупки в меню группы.
struct ChatShoppingSheet: View {
    /// Актуальные позиции и состояние очереди при каждой перерисовке.
    let list: () -> ShoppingList
    /// При включённом таймере важно пояснить срок жизни списка.
    let hasTimer: Bool
    /// Одна операция над позицией.
    let onChange: (ShoppingChange) async -> Void
    /// Повтор изменений, которые не удалось отправить.
    let onRetry: () async -> Void
    /// Закрытие листа.
    @Environment(\.dismiss) private var dismiss
    /// Черновик новой покупки сохраняется на время правки другой.
    @State private var draft = ""
    /// Текст правки.
    @State private var editText = ""
    /// Правимая позиция, если она ещё в списке.
    @State private var editingID: String?
    /// Покупка, которую спрашиваем удалить.
    @State private var removal: ShoppingItem?
    /// Фокус ввода для последовательного добавления.
    @FocusState private var focused: Bool
    /// Предотвращает повторный запуск ручной отправки.
    @State private var retrying = false

    /// Две секции списка и поле ввода над клавиатурой.
    var body: some View {
        let state = list()
        let editing = state.items.first { $0.id == editingID }
        InlySheetScaffold(title: L10n.Chat.shoppingTitle, spacing: InlySpacing.l,
                          closeTitle: L10n.Common.actionClose, onClose: { dismiss() }) {
            if state.items.isEmpty {
                InlyEmptyState(title: L10n.Chat.shoppingEmpty, subtitle: L10n.Chat.shoppingHint) { EmptyView() }
            } else {
                section(L10n.Chat.shoppingNeed, items: state.items.filter { !$0.bought })
                section(L10n.Chat.shoppingBought, items: state.items.filter(\.bought))
            }
            if hasTimer {
                InlyHintText(text: L10n.Chat.shoppingTimer)
                    .padding(.horizontal, InlySpacing.listRowHorizontal)
            }
        } bottomBar: {
            VStack(spacing: InlySpacing.s) {
                if state.pending { syncStatus(state) }
                editor(editing)
            }
            .padding(.horizontal, InlySpacing.listRowHorizontal)
            .padding(.vertical, InlySpacing.s)
            .background(InlyColor.screenBackground)
        }
        .presentationDetents([.large])
        .onChange(of: editing?.id) { _, id in if id == nil { editingID = nil } }
        .confirmationDialog(L10n.Chat.shoppingRemove(removal?.name ?? ""), isPresented: removing,
                            titleVisibility: .visible, presenting: removal) { item in
            Button(L10n.Common.actionDelete, role: .destructive) { Task { await onChange(item.remove()) } }
            Button(L10n.Common.actionCancel, role: .cancel) {}
        }
    }

    /// Вопрос об удалении для всех участников.
    private var removing: Binding<Bool> {
        Binding(get: { removal != nil }, set: { if !$0 { removal = nil } })
    }

    /// Непустая часть списка, сначала нужное, ниже купленное.
    @ViewBuilder
    private func section(_ title: String, items: [ShoppingItem]) -> some View {
        if !items.isEmpty {
            VStack(alignment: .leading, spacing: InlySpacing.s) {
                InlyOverlineHeader(title)
                    .padding(.horizontal, InlySpacing.listRowHorizontal)
                VStack(spacing: 0) {
                    ForEach(items) { item in
                        if item.id != items.first?.id {
                            Divider().padding(.leading, InlySpacing.listRowHorizontal)
                        }
                        row(item)
                    }
                }
                .inlyCard(.list)
            }
        }
    }

    /// Вся строка переключает отметку, кроме отдельного меню.
    private func row(_ item: ShoppingItem) -> some View {
        HStack(spacing: InlySpacing.s) {
            Button {
                focused = false
                Task { await onChange(item.check(!item.bought)) }
            } label: {
                HStack(spacing: InlySpacing.m) {
                    Image(sova: item.bought ? InlySymbol.groupSelected : InlySymbol.groupUnselected)
                        .inlyFont(.sheetTitle)
                        .foregroundStyle(InlyColor.accent)
                    Text(item.name)
                        .strikethrough(item.bought)
                        .inlyFont(.body)
                        .foregroundStyle(item.bought ? InlyColor.textSecondary : InlyColor.textPrimary)
                        .multilineTextAlignment(.leading)
                }
                .frame(maxWidth: .infinity, minHeight: InlySize.minTapHeight, alignment: .leading)
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .accessibilityLabel(item.name)
            .accessibilityValue(item.bought ? L10n.Chat.shoppingBought : L10n.Chat.shoppingNeed)
            .accessibilityHint(item.bought ? L10n.Chat.shoppingUncheck : L10n.Chat.shoppingCheck)
            Menu {
                Button {
                    editingID = item.id
                    editText = item.name
                    focused = true
                } label: { Label(L10n.Chat.menuEdit, sova: InlySymbol.edit) }
                Button(role: .destructive) { removal = item } label: {
                    Label(L10n.Common.actionDelete, sova: InlySymbol.delete)
                }
            } label: {
                Image(sova: InlySymbol.more)
                    .inlyFont(.headline)
                    .foregroundStyle(InlyColor.textSecondary)
                    .frame(minWidth: InlySize.minTapHeight, minHeight: InlySize.minTapHeight)
            }
            .accessibilityLabel(L10n.Chat.menuMore)
            .accessibilityValue(item.name)
        }
        .padding(.horizontal, InlySpacing.listRowHorizontal)
        .padding(.vertical, InlySpacing.xxs)
    }

    /// Даже после удаления последней позиции индикатор несохранённых на других устройствах правок остаётся виден.
    private func syncStatus(_ state: ShoppingList) -> some View {
        HStack(spacing: InlySpacing.s) {
            InlyHintText(text: state.failedIDs.isEmpty ? L10n.Chat.shoppingSending : L10n.Chat.shoppingPending)
            if !state.failedIDs.isEmpty {
                Spacer(minLength: 0)
                Button(L10n.Communication.actionRetry) {
                    retrying = true
                    Task {
                        await onRetry()
                        retrying = false
                    }
                }
                .buttonStyle(.inlyQuiet)
                .disabled(retrying)
            }
        }
    }

    /// Поле, кнопка «Добавить» или «Сохранить» и отмена правки.
    private func editor(_ item: ShoppingItem?) -> some View {
        let text = item == nil ? $draft : $editText
        let name = text.wrappedValue.trimmingCharacters(in: .whitespacesAndNewlines)
        let tooLong = name.utf16.count > ShoppingChange.maxName
        let enabled = !name.isEmpty && !tooLong && name != item?.name
        return VStack(alignment: .leading, spacing: InlySpacing.xxs) {
            if tooLong { InlyHintText(text: L10n.Chat.shoppingLimit(ShoppingChange.maxName)) }
            HStack(spacing: InlySpacing.s) {
                if item != nil {
                    Button { editingID = nil } label: {
                        Image(sova: InlySymbol.removeItem)
                            .frame(minWidth: InlySize.minTapHeight, minHeight: InlySize.minTapHeight)
                    }
                    .accessibilityLabel(L10n.Common.actionCancel)
                }
                TextField(L10n.Chat.shoppingPrompt, text: text)
                    .inlyFont(.body)
                    .padding(InlySpacing.m)
                    .background(InlyColor.surfaceCard, in: RoundedRectangle(cornerRadius: InlyRadius.banner))
                    .focused($focused)
                    .submitLabel(item == nil ? .next : .done)
                    .onSubmit { if enabled { submit(name, item: item) } }
                    .accessibilityLabel(item == nil ? L10n.Chat.shoppingAdd : L10n.Chat.menuEdit)
                Button { submit(name, item: item) } label: {
                    Image(sova: item == nil ? InlySymbol.newChat : InlySymbol.checkmark)
                        .inlyFont(.headline)
                }
                .buttonStyle(.inlyPrimary(.compact))
                .controlSize(.large)
                .disabled(!enabled)
                .accessibilityLabel(item == nil ? L10n.Chat.shoppingAdd : L10n.Groups.actionSave)
            }
        }
    }

    /// После добавления можно сразу вводить следующую позицию.
    private func submit(_ name: String, item: ShoppingItem?) {
        let change = item?.rename(name) ?? ShoppingChange.add(name)
        if item == nil { draft = "" } else { editingID = nil }
        focused = item == nil
        Task { await onChange(change) }
    }
}

#if DEBUG
#Preview("Покупки") {
    ChatShoppingSheet(list: { ShoppingList.from([]) }, hasTimer: true, onChange: { _ in }, onRetry: {})
}
#endif
