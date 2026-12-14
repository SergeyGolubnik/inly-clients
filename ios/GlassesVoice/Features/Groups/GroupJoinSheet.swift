//
//  GroupJoinSheet.swift
//  Inly · Группы · Лист
//
//  Что делает: лист вступления по ссылке `/g/<код>` (C-0051): «Проверяем ссылку…», затем название группы и
//  «N участников» с кнопкой «Вступить» (или «Открыть чат», если я уже в группе); заявка — «админ скоро ответит»,
//  неверная ссылка и прочие отказы — текстом.
//  Зачем: человек по ссылке видит, куда его зовут, и вступает без браузера; правила — в модели (ADR-0009).
//  Связи: GroupJoinViewModel, InlySheetScaffold, InlyAvatar, InlyHintText, InlyStatusText, AccessibilityID.
//

import SwiftUI

/// Лист вступления в группу по ссылке.
struct GroupJoinSheet: View {
    /// Модель листа.
    @State private var viewModel: GroupJoinViewModel
    /// Закрыть лист.
    @Environment(\.dismiss) private var dismiss

    /// Лист поверх готовой модели.
    init(viewModel: GroupJoinViewModel) {
        _viewModel = State(initialValue: viewModel)
    }

    /// Шапка группы или канала, состояние и главная кнопка.
    var body: some View {
        InlySheetScaffold(title: viewModel.sheetTitle, spacing: InlySpacing.l,
                          closeTitle: L10n.Common.actionClose, onClose: { dismiss() }) {
            header
            content
        } bottomBar: {
            bottomBar
        }
        .task { await viewModel.load() }
    }

    /// Название группы, инициалы и число участников.
    private var header: some View {
        VStack(spacing: InlySpacing.s) {
            InlyAvatar(initials: InlyAvatar.initials(of: viewModel.title), size: InlySize.avatarLarge)
            Text(viewModel.title)
                .inlyFont(.screenTitle)
                .multilineTextAlignment(.center)
            if let members = viewModel.membersText {
                InlyHintText(text: members, alignment: .center)
            }
        }
        .frame(maxWidth: .infinity)
    }

    /// Состояние листа: загрузка, заявка или отказ.
    @ViewBuilder
    private var content: some View {
        switch viewModel.stage {
        case .loading:
            VStack(spacing: InlySpacing.s) {
                ProgressView()
                InlyHintText(text: L10n.Groups.joinLoading, alignment: .center)
            }
            .frame(maxWidth: .infinity)
        case .pending:
            InlyStatusText(text: L10n.Groups.joinPending, kind: .ok)
        case .failed(let message):
            InlyStatusText(text: message, kind: .warning)
        case .invite:
            EmptyView()
        }
    }

    /// Нижняя панель: «Вступить» / «Подписаться» или «Открыть чат» / «Открыть канал»; у заявки и отказа кнопки нет.
    @ViewBuilder
    private var bottomBar: some View {
        if case .invite = viewModel.stage {
            Button(viewModel.actionTitle) {
                if viewModel.isMember { viewModel.openChat() } else { Task { await viewModel.join() } }
            }
            .buttonStyle(.inlyPrimary(.tall))
            .disabled(viewModel.isBusy)
            .accessibilityIdentifier(AccessibilityID.groupJoinPrimary)
            .padding(.horizontal, InlySpacing.screenPadding)
            .padding(.vertical, InlySpacing.s)
            .background(InlyColor.screenBackground)
        }
    }
}

#if DEBUG
/// Сервер групп для превью: одна группа-приглашение, прочие маршруты — пустой ответ.
@MainActor
private final class PreviewJoinBackend: GroupsBackend {
    /// Групп нет.
    func list() async throws -> [String] { [] }

    /// Группы нет.
    func get(_ id: String) async throws -> GroupEntry { throw GroupFailure.notFound }

    /// Превью ссылки и пустой ответ на прочее.
    func call(_ method: String, _ path: String, _ body: [String: Any]?) async throws -> [String: Any] {
        path.hasPrefix("v1/groups/join/") ? ["group_id": "11111111-1111-1111-1111-111111111111", "title": "Family",
                                             "member_count": 3, "join_approval": true, "member": false] : [:]
    }
}

#Preview("Вступление в группу") {
    GroupJoinSheet(viewModel: GroupJoinViewModel(
        code: String("7K2M9QXA"),
        groups: GroupsService(backend: PreviewJoinBackend(), engine: nil, fileURL: nil),
        onOpened: { _ in }))
}
#endif
