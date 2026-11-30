//
//  InviteListView.swift
//  Inly · Приглашение · «Мои приглашения»
//
//  Что делает: список действующих приглашений: крупно код «XXXX-XXXX», под ним имя (если приглашали с именем) и
//  «Действует до <дата>», справа «Отозвать» с подтверждением; пусто — «Действующих приглашений нет», ошибка — текст и
//  «Повторить».
//  Зачем: лишние коды убирают до истечения 72 часов, не заводя новый (H-0006).
//  Связи: InviteListViewModel, ActiveInvite, InviteSheet (push внутри листа, НЕ второй лист — ERR-0018).
//

import SwiftUI

/// Список действующих приглашений.
struct InviteListView: View {
    /// Модель списка.
    @State private var viewModel: InviteListViewModel

    /// Список поверх готовой модели.
    init(viewModel: InviteListViewModel) {
        _viewModel = State(initialValue: viewModel)
    }

    /// Строки, пустое состояние и ошибка с повтором.
    var body: some View {
        Form {
            if let error = viewModel.errorText {
                Section {
                    InlyStatusText(text: error, kind: .warning)
                    Button(L10n.Invite.listRetry) { Task { await viewModel.load() } }
                        .buttonStyle(.inlyQuiet)
                }
            }
            if viewModel.isLoading && !viewModel.hasLoaded {
                Section { ProgressView().frame(maxWidth: .infinity) }
            } else if viewModel.isEmpty {
                Section { Text(L10n.Invite.listEmpty).foregroundStyle(InlyColor.textSecondary) }
            } else if !viewModel.items.isEmpty {
                Section {
                    ForEach(viewModel.items) { item in row(item) }
                }
                .listRowBackground(InlyColor.surfaceCard)
            }
        }
        .inlyFormBackdrop()
        .navigationTitle(L10n.Invite.listTitle)
        .navigationBarTitleDisplayMode(.inline)
        .task { await viewModel.onAppear() }
        .refreshable { await viewModel.load() }
        // Код берётся из `presenting`: при закрытии диалога биндинг обнуляет `confirmRevoke` раньше, чем срабатывает кнопка.
        .confirmationDialog(L10n.Invite.listConfirmTitle, isPresented: asksRevoke, titleVisibility: .visible,
                            presenting: viewModel.confirmRevoke) { code in
            Button(L10n.Invite.listRevoke, role: .destructive) { Task { await viewModel.revoke(code: code) } }
            Button(L10n.Common.actionCancel, role: .cancel) { viewModel.cancelRevoke() }
        } message: { _ in
            Text(L10n.Invite.listConfirmMessage)
        }
    }

    /// Строка: код с «Отозвать», ниже имя и срок.
    private func row(_ item: ActiveInvite) -> some View {
        VStack(alignment: .leading, spacing: InlySpacing.xxs) {
            HStack(alignment: .firstTextBaseline, spacing: InlySpacing.s) {
                Text(item.displayCode).inlyFont(.headline).monospaced()
                Spacer(minLength: InlySpacing.s)
                Button(L10n.Invite.listRevoke, role: .destructive) { viewModel.askRevoke(item) }
                    .buttonStyle(.borderless)
                    .foregroundStyle(InlyColor.error)
            }
            if let label = item.label {
                Text(label).inlyFont(.subheadline)
            }
            Text(item.reusable ? L10n.Invite.listPersonal : L10n.Invite.listExpires(item.expiresAt.shortStamp()))
                .inlyFont(.footnote)
                .foregroundStyle(InlyColor.textSecondary)
                .accessibilityElement(children: .combine)
        }
    }

    /// Вопрос «Отозвать приглашение?» показан, пока выбран код.
    private var asksRevoke: Binding<Bool> {
        Binding(get: { viewModel.confirmRevoke != nil },
                set: { shown in if !shown { viewModel.cancelRevoke() } })
    }
}

#if DEBUG
#Preview("Мои приглашения") {
    // Контейнер превью.
    let container = AppContainer.preview()
    NavigationStack {
        InviteListView(viewModel: InviteListViewModel(container: container))
    }
    .preferredColorScheme(.dark)
}
#endif
