//
//  GroupInfoSheet.swift
//  Inly · Группы · Лист
//
//  Что делает: лист «Инфо о группе» (C-0051) — шапка группы и «N участников», «Без звука», участники с ролями и
//  меню действий, действия владельца и админа (название, добавление контактов, ссылка группы и её отзыв,
//  «Исчезающие сообщения», «Вступление с одобрением», заявки, жалобы), «Выйти из группы» и «Удалить группу» с вопросами;
//  отказ — строкой сверху листа.
//  Зачем: всё о группе в одном листе, а доступное зависит от роли (таблица «Права» protocol/groups.md); правила
//  решает модель (ADR-0009), вью только показывает.
//  Связи: GroupInfoViewModel, InlySheetScaffold, InlyAvatar, InlyActionRow, InlyOverlineHeader, InlyHintText,
//  InlyStatusText, InlySize, InlySpacing, InlyColor, InlySymbol, ChatDisappearSheet.
//

import SwiftUI

/// Лист «Инфо о группе».
struct GroupInfoSheet: View {
    /// Модель листа.
    @State private var viewModel: GroupInfoViewModel
    /// Закрыть лист.
    @Environment(\.dismiss) private var dismiss

    /// Лист поверх готовой модели.
    init(viewModel: GroupInfoViewModel) {
        _viewModel = State(initialValue: viewModel)
    }

    /// Шапка, состояние и разделы листа по правам; у канала свои подписи и нет исчезающих.
    var body: some View {
        InlySheetScaffold(title: viewModel.infoTitle, spacing: InlySpacing.l,
                          closeTitle: L10n.Common.actionClose, onClose: { dismiss() }) {
            if viewModel.isMissing {
                InlyStatusText(text: L10n.Groups.errorNotFound, kind: .warning)
            } else {
                header
                if let error = viewModel.errorText {
                    InlyStatusText(text: error, kind: .warning)
                }
                muteSection
                membersSection
                if viewModel.canManage {
                    manageSection
                    if viewModel.showsDisappear { disappearSection }
                    joinApprovalSection
                    requestsSection
                    reportsSection
                } else if viewModel.showsDisappear && viewModel.disappearTimer > 0 {
                    // Участнику без прав таймер виден, но менять его нельзя — строка только для чтения.
                    disappearReadOnlySection
                }
                if let note = viewModel.keyNoteText { InlyHintText(text: note) }
                leaveSection
            }
        }
        .task { await viewModel.load() }
        .onDisappear { viewModel.stopObserving() }
        .sheet(isPresented: $viewModel.showsAddMembers) {
            GroupInfoAddMembersSheet(viewModel: viewModel)
        }
        // Таймер исчезающих: лист на экране, а не на секции; срок — параметром из листа (ERR-0060, ERR-0080).
        .sheet(isPresented: $viewModel.showsDisappearSheet) {
            ChatDisappearSheet(current: viewModel.disappearTimer) { seconds in
                Task { await viewModel.pickDisappear(seconds) }
            }
        }
        .alert(L10n.Groups.renameTitle, isPresented: $viewModel.showsRename) {
            TextField(L10n.Groups.renameTitle, text: $viewModel.renameTitle)
            Button(L10n.Groups.actionSave) { Task { await viewModel.rename() } }
            Button(L10n.Common.actionCancel, role: .cancel) {}
        } message: {
            Text(L10n.Groups.renameFootnote)
        }
        .confirmationDialog(viewModel.confirmationTitle, isPresented: confirmationShown, titleVisibility: .visible) {
            Button(viewModel.confirmationAction, role: .destructive) {
                // Вопрос берётся сразу: при закрытии диалога привязка обнулит его раньше задачи.
                let asked = viewModel.confirmation
                Task { await viewModel.confirm(asked) }
            }
            Button(L10n.Common.actionCancel, role: .cancel) { viewModel.confirmation = nil }
        } message: {
            Text(viewModel.confirmationMessage)
        }
        .onChange(of: viewModel.isFinished) { _, finished in
            if finished { dismiss() }
        }
    }

    /// Шапка: аватар группы, название, «N участников».
    private var header: some View {
        VStack(spacing: InlySpacing.s) {
            InlyAvatar(initials: InlyAvatar.initials(of: viewModel.title), size: InlySize.avatarLarge)
            Text(viewModel.title)
                .inlyFont(.screenTitle)
                .foregroundStyle(InlyColor.textPrimary)
                .multilineTextAlignment(.center)
            InlyHintText(text: viewModel.countText, alignment: .center)
        }
        .frame(maxWidth: .infinity)
    }

    /// «Без звука» — мои уведомления по группе.
    private var muteSection: some View {
        toggleRow(L10n.Groups.infoMute, symbol: InlySymbol.mute,
                  isOn: Binding(get: { viewModel.isMuted }, set: { on in Task { await viewModel.setMuted(on) } }))
            .inlyCard()
    }

    /// «Участники»: имя, роль и меню действий по правам.
    private var membersSection: some View {
        VStack(alignment: .leading, spacing: InlySpacing.s) {
            InlyOverlineHeader(viewModel.membersTitle)
            VStack(spacing: 0) {
                ForEach(viewModel.memberRows) { row in
                    if row.id != viewModel.memberRows.first?.id {
                        Divider().padding(.leading, InlySpacing.listDividerInset)
                    }
                    memberRow(row)
                }
            }
            .inlyCard(.list)
        }
    }

    /// Действия владельца и админа: название, участники, ссылка группы.
    private var manageSection: some View {
        VStack(spacing: InlySpacing.xxs) {
            InlyActionRow(L10n.Groups.actionRename, symbol: InlySymbol.edit) { viewModel.beginRename() }
            InlyActionRow(viewModel.isChannel ? L10n.Channels.actionAddSubscribers : L10n.Groups.actionAddMembers, symbol: InlySymbol.personAdd) { viewModel.showsAddMembers = true }
            inviteRow
            if viewModel.inviteURL != nil {
                InlyActionRow(L10n.Groups.actionRevokeInvite, symbol: InlySymbol.removeItem, isDestructive: true) {
                    Task { await viewModel.revokeInvite() }
                }
            }
        }
        .inlyCard()
    }

    /// «Ссылка на группу»: пока ссылки нет — создаём, созданную отдаём системным «Поделиться».
    @ViewBuilder
    private var inviteRow: some View {
        if let url = viewModel.inviteURL {
            ShareLink(item: url) {
                Label(L10n.Groups.actionShareInvite, sova: InlySymbol.share)
                    .frame(maxWidth: .infinity, minHeight: InlySize.minTapHeight, alignment: .leading)
                    .contentShape(Rectangle())
            }
        } else {
            InlyActionRow(viewModel.isChannel ? L10n.Channels.actionInvite : L10n.Groups.actionInvite, symbol: InlySymbol.link) { Task { await viewModel.createInvite() } }
        }
    }

    /// «Вступление с одобрением» — заявки на вступление по ссылке.
    private var joinApprovalSection: some View {
        toggleRow(L10n.Groups.infoJoinApproval, symbol: InlySymbol.shield,
                  isOn: Binding(get: { viewModel.joinApproval },
                                set: { on in Task { await viewModel.setJoinApproval(on) } }))
            .inlyCard()
    }

    /// «Исчезающие сообщения»: текущий срок, касание — лист выбора (владелец и админ; C-0068).
    private var disappearSection: some View {
        InlyActionRow(L10n.Chat.disappearTitle + " · " + DisappearTimer.label(viewModel.disappearTimer),
                      symbol: InlySymbol.retention) { viewModel.showsDisappearSheet = true }
            .inlyCard()
    }

    /// «Исчезающие сообщения» участнику без прав: только срок, без касания.
    private var disappearReadOnlySection: some View {
        HStack(spacing: InlySpacing.m) {
            Label(L10n.Chat.disappearTitle, sova: InlySymbol.retention)
                .inlyFont(.body)
                .foregroundStyle(InlyColor.textPrimary)
            Spacer(minLength: InlySpacing.s)
            Text(DisappearTimer.label(viewModel.disappearTimer))
                .inlyFont(.body)
                .foregroundStyle(InlyColor.textSecondary)
        }
        .frame(minHeight: InlySize.minTapHeight)
        .inlyCard()
    }

    /// «Заявки»: принять или отклонить; пусто — раздела нет.
    @ViewBuilder
    private var requestsSection: some View {
        if !viewModel.requestRows.isEmpty {
            VStack(alignment: .leading, spacing: InlySpacing.s) {
                InlyOverlineHeader(L10n.Groups.infoRequests)
                VStack(spacing: 0) {
                    ForEach(viewModel.requestRows) { row in
                        if row.id != viewModel.requestRows.first?.id {
                            Divider().padding(.leading, InlySpacing.listDividerInset)
                        }
                        requestRow(row)
                    }
                }
                .inlyCard(.list)
            }
        }
    }

    /// «Жалобы»: копия текста, причина и разбор; пусто — раздела нет.
    @ViewBuilder
    private var reportsSection: some View {
        if !viewModel.reportRows.isEmpty {
            VStack(alignment: .leading, spacing: InlySpacing.s) {
                InlyOverlineHeader(L10n.Groups.infoReports)
                ForEach(viewModel.reportRows) { report in
                    reportCard(report)
                }
            }
        }
    }

    /// «Выйти из группы» и (владельцу) «Удалить группу».
    private var leaveSection: some View {
        VStack(spacing: InlySpacing.xxs) {
            // Владелец канала не подписчик: «Отписаться» ему не показывается (C-0074).
            if viewModel.showsLeave {
                InlyActionRow(viewModel.leaveTitle, symbol: InlySymbol.removeItem, isDestructive: true) { viewModel.askLeave() }
            }
            if viewModel.isOwner {
                InlyActionRow(viewModel.deleteTitle, symbol: InlySymbol.delete, isDestructive: true) {
                    viewModel.askDeleteGroup()
                }
            }
        }
        .inlyCard()
    }

    /// Вопрос об опасном действии показан, пока он выбран.
    private var confirmationShown: Binding<Bool> {
        Binding(get: { viewModel.confirmation != nil }, set: { if !$0 { viewModel.confirmation = nil } })
    }

    /// Строка с переключателем: знак, подпись и сам переключатель.
    private func toggleRow(_ title: String, symbol: String, isOn: Binding<Bool>) -> some View {
        HStack(spacing: InlySpacing.m) {
            Label(title, sova: symbol)
                .inlyFont(.body)
                .foregroundStyle(InlyColor.textPrimary)
            Spacer(minLength: InlySpacing.s)
            Toggle(title, isOn: isOn)
                .labelsHidden()
                .tint(InlyColor.accent)
        }
        .frame(minHeight: InlySize.minTapHeight)
    }

    /// Строка участника: аватар, имя, роль и меню действий.
    private func memberRow(_ row: GroupInfoViewModel.MemberRow) -> some View {
        HStack(spacing: InlySpacing.m) {
            InlyAvatar(initials: InlyAvatar.initials(of: row.name), size: InlySize.avatarSmall)
            VStack(alignment: .leading, spacing: InlySpacing.xxxs) {
                Text(row.name)
                    .inlyFont(.bodyEmphasized)
                    .foregroundStyle(InlyColor.textPrimary)
                    .lineLimit(1)
                if let role = row.roleText {
                    Text(role)
                        .inlyFont(.footnote)
                        .foregroundStyle(InlyColor.textSecondary)
                }
            }
            Spacer(minLength: InlySpacing.s)
            if row.hasActions { memberMenu(row) }
        }
        .padding(.horizontal, InlySpacing.listRowHorizontal)
        .padding(.vertical, InlySpacing.s)
        .frame(minHeight: InlySize.minTapHeight)
    }

    /// Меню действий над участником (по ролям).
    private func memberMenu(_ row: GroupInfoViewModel.MemberRow) -> some View {
        Menu {
            ForEach(row.actions) { action in
                Button(action.title) { Task { await viewModel.choose(action, member: row) } }
            }
        } label: {
            Image(sova: InlySymbol.more)
                .foregroundStyle(InlyColor.textSecondary)
        }
        .accessibilityLabel(L10n.Groups.memberActions)
    }

    /// Строка заявки: имя и кнопки «Принять» / «Отклонить».
    private func requestRow(_ row: GroupInfoViewModel.RequestRow) -> some View {
        HStack(spacing: InlySpacing.m) {
            InlyAvatar(initials: InlyAvatar.initials(of: row.name), size: InlySize.avatarSmall)
            Text(row.name)
                .inlyFont(.bodyEmphasized)
                .foregroundStyle(InlyColor.textPrimary)
                .lineLimit(1)
            Spacer(minLength: InlySpacing.s)
            Button(L10n.Groups.requestApprove) { Task { await viewModel.decide(row.id, approve: true) } }
                .buttonStyle(.inlyQuiet)
                .inlyFont(.subheadlineEmphasized)
            Button(L10n.Groups.requestDecline) { Task { await viewModel.decide(row.id, approve: false) } }
                .buttonStyle(.inlyQuiet)
                .inlyFont(.subheadline)
        }
        .padding(.horizontal, InlySpacing.listRowHorizontal)
        .padding(.vertical, InlySpacing.s)
        .frame(minHeight: InlySize.minTapHeight)
    }

    /// Карточка жалобы: копия текста, причина и три действия разбора.
    private func reportCard(_ report: GroupInfoViewModel.ReportRow) -> some View {
        VStack(alignment: .leading, spacing: InlySpacing.m) {
            VStack(alignment: .leading, spacing: InlySpacing.xxs) {
                Text(report.text)
                    .inlyFont(.body)
                    .foregroundStyle(InlyColor.textPrimary)
                InlyHintText(text: report.reason)
            }
            VStack(spacing: InlySpacing.xxs) {
                InlyActionRow(L10n.Groups.reportDelete, symbol: InlySymbol.delete) {
                    Task { await viewModel.resolve(report.id, action: "delete") }
                }
                InlyActionRow(L10n.Groups.reportRemove, symbol: InlySymbol.block) {
                    Task { await viewModel.resolve(report.id, action: "remove") }
                }
                InlyActionRow(L10n.Groups.reportDismiss, symbol: InlySymbol.removeItem) {
                    Task { await viewModel.resolve(report.id, action: "dismiss") }
                }
            }
        }
        .inlyCard()
    }
}

/// Выбор моих контактов, которых в группе ещё нет.
private struct GroupInfoAddMembersSheet: View {
    /// Модель листа группы.
    let viewModel: GroupInfoViewModel
    /// Закрыть выбор.
    @Environment(\.dismiss) private var dismiss

    /// Список контактов с галочками и кнопка «Добавить участников».
    var body: some View {
        InlySheetScaffold(title: L10n.Groups.addMembersTitle, spacing: InlySpacing.l,
                          closeTitle: L10n.Common.actionCancel, onClose: { dismiss() }) {
            if viewModel.candidates.isEmpty {
                InlyHintText(text: L10n.Groups.addMembersEmpty)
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
        } bottomBar: {
            Button(L10n.Groups.actionAddMembers) { Task { await viewModel.addMembers() } }
                .buttonStyle(.inlyPrimary(.tall))
                .disabled(!viewModel.canAddMembers)
                .padding(.horizontal, InlySpacing.screenPadding)
                .padding(.vertical, InlySpacing.s)
                .background(InlyColor.screenBackground)
        }
    }

    /// Строка контакта с галочкой: вся строка — кнопка выбора.
    private func candidateRow(_ candidate: GroupInfoViewModel.Candidate) -> some View {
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
}

#if DEBUG
/// Сервер групп для превью: одна группа с участниками, заявкой и жалобой.
@MainActor
private final class PreviewInfoBackend: GroupsBackend {
    /// id группы превью.
    static let groupID = "11111111-1111-1111-1111-111111111111"

    /// Одна группа.
    func list() async throws -> [String] { [Self.groupID] }

    /// Группа с участниками: я владелец, два моих контакта.
    func get(_ id: String) async throws -> GroupEntry {
        let group = ChatGroup(id: Self.groupID, title: "Family", photoVersion: nil, myRole: .owner,
                              myMemberID: "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa", joinApproval: true, muted: false,
                              memberCount: 3, createdAt: Date())
        let members = [
            GroupMember(memberID: "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa", role: .owner, contactID: nil, me: true,
                        avatarVersion: nil, devices: [1]),
            GroupMember(memberID: "bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb", role: .admin,
                        contactID: CommunicationPreviewData.anna.id, me: false, avatarVersion: nil, devices: [1]),
            GroupMember(memberID: "cccccccc-cccc-cccc-cccc-cccccccccccc", role: .member,
                        contactID: CommunicationPreviewData.mark.id, me: false, avatarVersion: nil, devices: [1]),
        ]
        return GroupEntry(group: group, members: members)
    }

    /// Заявка и жалоба для разделов владельца.
    func call(_ method: String, _ path: String, _ body: [String: Any]?) async throws -> [String: Any] {
        if path.hasSuffix("/requests") {
            return ["requests": [["id": "dddddddd-dddd-dddd-dddd-dddddddddddd", "contact_id": CommunicationPreviewData.anna.id,
                                  "created_at": Date().timeIntervalSince1970]]]
        }
        if path.hasSuffix("/reports") {
            return ["reports": [["id": "eeeeeeee-eeee-eeee-eeee-eeeeeeeeeeee", "message_id": "ffffffff-ffff-ffff-ffff-ffffffffffff",
                                 "sender_member_id": "cccccccc-cccc-cccc-cccc-cccccccccccc",
                                 "reporter_member_id": "bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb", "reason": "spam",
                                 "text": "Buy now, cheap!"]]]
        }
        if path.hasSuffix("/invite") { return ["code": "7K2M9QXA", "url": "https://inly.chat/g/7K2M9QXA"] }
        return [:]
    }
}

#Preview("Инфо о группе") {
    // Контейнер превью с демо-контактами и группой на сервере превью.
    let container = AppContainer.preview()
    GroupInfoSheet(viewModel: GroupInfoViewModel(
        groupID: PreviewInfoBackend.groupID,
        groups: GroupsService(backend: PreviewInfoBackend(), engine: nil, fileURL: nil),
        communication: container.communication,
        onLeft: {}))
        .onAppear { CommunicationPreviewData.fill(container.communication) }
}
#endif
