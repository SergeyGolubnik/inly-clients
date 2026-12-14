//
//  GroupCreateSheet.swift
//  Inly · Группы · Лист
//
//  Что делает: лист «Новая группа» (C-0051) в два шага: галочками выбираем мои контакты, затем название
//  1–64 символа; «Создать» неактивна без названия, отказ сервера — строкой статуса.
//  Зачем: новая группа в «Чатах» без похода в отдельный экран; правила шагов — в модели (ADR-0009).
//  Связи: GroupCreateViewModel, InlySheetScaffold, InlyContactRow-вид, InlyTextField, AccessibilityID.
//

import SwiftUI

/// Лист «Новая группа».
struct GroupCreateSheet: View {
    /// Модель листа.
    @State private var viewModel: GroupCreateViewModel
    /// Закрыть лист.
    @Environment(\.dismiss) private var dismiss

    /// Лист поверх готовой модели.
    init(viewModel: GroupCreateViewModel) {
        _viewModel = State(initialValue: viewModel)
    }

    /// Заголовок, шаг и нижняя панель с главной кнопкой.
    var body: some View {
        InlySheetScaffold(title: viewModel.isChannel ? L10n.Channels.createTitle : L10n.Groups.createTitle, spacing: InlySpacing.l,
                          closeTitle: L10n.Common.actionCancel, onClose: { dismiss() }) {
            content
        } bottomBar: {
            bottomBar
        }
    }

    /// Шаг листа и отказ сервера.
    @ViewBuilder
    private var content: some View {
        switch viewModel.stage {
        case .contacts: contactsStep
        case .name: nameStep
        }
        if let failure = viewModel.failure {
            InlyStatusText(text: failure, kind: .warning)
        }
    }

    /// Шаг 1: мои контакты с галочками.
    private var contactsStep: some View {
        VStack(alignment: .leading, spacing: InlySpacing.s) {
            InlyOverlineHeader(L10n.Groups.createChoose)
            if viewModel.candidates.isEmpty {
                InlyHintText(text: L10n.Groups.createEmpty)
            } else {
                VStack(spacing: 0) {
                    ForEach(viewModel.candidates) { candidate in
                        if candidate.id != viewModel.candidates.first?.id {
                            Divider().padding(.leading, InlySpacing.listDividerInset)
                        }
                        candidateRow(candidate)
                    }
                }
                .inlyCard(.list)
            }
        }
    }

    /// Шаг 2: название группы.
    private var nameStep: some View {
        let name = viewModel.isChannel ? L10n.Channels.createName : L10n.Groups.createName
        return VStack(alignment: .leading, spacing: InlySpacing.m) {
            if viewModel.canCreateChannel {
                Toggle(L10n.Channels.kind, isOn: $viewModel.isChannel)
                    .inlyFont(.body)
                    .tint(InlyColor.accent)
                    .inlyCard()
                    .disabled(viewModel.isBusy)
            }
            InlyTextField(title: name, text: $viewModel.title, prompt: name, footnote: L10n.Groups.createNameHint)
                .disabled(viewModel.isBusy)
        }
    }

    /// Строка контакта с галочкой: вся строка — кнопка выбора.
    private func candidateRow(_ candidate: GroupCreateViewModel.Candidate) -> some View {
        let selected = viewModel.isSelected(candidate.id)
        return Button { viewModel.toggle(candidate.id) } label: {
            HStack(spacing: InlySpacing.m) {
                InlyAvatar(initials: InlyAvatar.initials(of: candidate.name))
                Text(candidate.name)
                    .inlyFont(.bodyEmphasized)
                    .foregroundStyle(InlyColor.textPrimary)
                    .lineLimit(1)
                Spacer(minLength: InlySpacing.s)
                Image(sova: selected ? InlySymbol.groupSelected : InlySymbol.groupUnselected)
                    .foregroundStyle(selected ? InlyColor.accent : InlyColor.textSecondary)
            }
            .padding(.horizontal, InlySpacing.listRowHorizontal)
            .padding(.vertical, InlySpacing.s)
            .frame(minHeight: InlySize.minTapHeight)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityAddTraits(selected ? .isSelected : [])
    }

    /// Нижняя панель: «Далее» на первом шаге, «Создать» и «Назад» — на втором.
    @ViewBuilder
    private var bottomBar: some View {
        VStack(spacing: InlySpacing.s) {
            switch viewModel.stage {
            case .contacts:
                Button(L10n.Groups.actionNext) { viewModel.next() }
                    .buttonStyle(.inlyPrimary(.tall))
                    .accessibilityIdentifier(AccessibilityID.groupCreatePrimary)
            case .name:
                Button(L10n.Groups.actionCreate) { Task { await viewModel.create() } }
                    .buttonStyle(.inlyPrimary(.tall))
                    .disabled(!viewModel.canCreate || viewModel.isBusy)
                    .accessibilityIdentifier(AccessibilityID.groupCreatePrimary)
                Button(L10n.Groups.actionBack) { viewModel.back() }
                    .buttonStyle(.inlySecondary(fullWidth: true))
                    .disabled(viewModel.isBusy)
            }
        }
        .padding(.horizontal, InlySpacing.screenPadding)
        .padding(.vertical, InlySpacing.s)
        .background(InlyColor.screenBackground)
    }
}

#if DEBUG
/// Сервер групп для превью: групп нет, прочие маршруты — пустой ответ.
@MainActor
private final class PreviewGroupsBackend: GroupsBackend {
    /// Групп нет.
    func list() async throws -> [String] { [] }

    /// Группы нет.
    func get(_ id: String) async throws -> GroupEntry { throw GroupFailure.notFound }

    /// Пустой ответ.
    func call(_ method: String, _ path: String, _ body: [String: Any]?) async throws -> [String: Any] { [:] }
}

#Preview("Новая группа") {
    // Контейнер превью с демо-контактами; группы — пустой сервер превью.
    let container = AppContainer.preview()
    GroupCreateSheet(viewModel: GroupCreateViewModel(
        communication: container.communication,
        groups: GroupsService(backend: PreviewGroupsBackend(), engine: nil, fileURL: nil),
        onCreated: { _ in }))
        .onAppear { CommunicationPreviewData.fill(container.communication) }
}
#endif
