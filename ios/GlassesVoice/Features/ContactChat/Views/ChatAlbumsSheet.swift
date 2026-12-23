//
//  ChatAlbumsSheet.swift
//  Inly · Экран контакта · Подвью
//
//  Что делает: показывает альбомы группы: список, создание, удаление, состояние очереди и показ новым участникам.
//  Зачем: семейные фото не теряются в переписке, а собирать их могут все.
//  Связи: ContactChatViewModel+Albums, ChatAlbumPage, GroupAlbums (C-0116, ADR-107).
//

import SwiftUI

/// Лист альбомов: список или один открытый альбом.
struct ChatAlbumsSheet: View {
    /// Модель чата.
    let model: ContactChatViewModel
    /// Закрытие листа.
    @Environment(\.dismiss) private var dismiss
    /// Открытый альбом; nil — список.
    @State private var openID: String?
    /// Название нового альбома; nil — окно ввода закрыто.
    @State private var newName: String?
    /// Альбом, который спрашиваем удалить.
    @State private var removal: Album?
    /// Предотвращает повторный запуск ручной отправки.
    @State private var busy = false

    /// Альбом, удалённый на другом устройстве, закрывается сам.
    var body: some View {
        let albums = model.albums
        Group {
            if let album = albums.albums.first(where: { $0.id == openID }) {
                ChatAlbumPage(model: model, album: album, status: { notices(albums) }, onBack: { openID = nil })
                    .id(album.id)
            } else {
                list(albums)
            }
        }
        .presentationDetents([.large])
    }

    /// Список альбомов и кнопка создания.
    private func list(_ albums: GroupAlbums) -> some View {
        InlySheetScaffold(title: L10n.Chat.albumsTitle, spacing: InlySpacing.l,
                          closeTitle: L10n.Common.actionClose, onClose: { dismiss() }) {
            if albums.albums.isEmpty {
                InlyEmptyState(title: L10n.Chat.albumsTitle, subtitle: L10n.Chat.albumsEmpty) { EmptyView() }
            } else {
                VStack(spacing: 0) {
                    ForEach(albums.albums) { album in
                        if album.id != albums.albums.first?.id { Divider().padding(.leading, InlySpacing.listRowHorizontal) }
                        row(album)
                    }
                }
                .inlyCard(.list)
            }
            if model.disappearTimer > 0 {
                InlyHintText(text: L10n.Chat.albumsTimer)
                    .padding(.horizontal, InlySpacing.listRowHorizontal)
            }
        } bottomBar: {
            VStack(spacing: InlySpacing.s) {
                notices(albums)
                Button(L10n.Chat.albumsCreate) { newName = "" }
                    .buttonStyle(.inlyPrimary(.wide))
                    .accessibilityIdentifier(AccessibilityID.albumsCreate)
            }
            .albumBottomBar()
        }
        .albumNameAlert(L10n.Chat.albumsCreate, name: $newName) { name in
            let change = AlbumChange.create(name)
            openID = change.id
            Task { await model.changeAlbums([change]) }
        }
        .confirmationDialog(L10n.Chat.albumsRemove, isPresented: removing, titleVisibility: .visible, presenting: removal) { album in
            Button(L10n.Common.actionDelete, role: .destructive) { Task { await model.changeAlbums([album.remove()]) } }
            Button(L10n.Common.actionCancel, role: .cancel) {}
        } message: { album in
            Text(L10n.Chat.albumsRemoveMessage(album.name))
        }
    }

    /// Вопрос об удалении для всех участников.
    private var removing: Binding<Bool> {
        Binding(get: { removal != nil }, set: { if !$0 { removal = nil } })
    }

    /// Касание строки открывает альбом, удаление — отдельной кнопкой.
    private func row(_ album: Album) -> some View {
        HStack(spacing: InlySpacing.s) {
            Button { openID = album.id } label: {
                VStack(alignment: .leading, spacing: InlySpacing.xxs) {
                    Text(album.name)
                        .inlyFont(.body)
                        .foregroundStyle(InlyColor.textPrimary)
                    InlyHintText(text: L10n.Chat.albumsCount(album.photos.count))
                }
                .multilineTextAlignment(.leading)
                .frame(maxWidth: .infinity, minHeight: InlySize.minTapHeight, alignment: .leading)
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            Button { removal = album } label: {
                Image(sova: InlySymbol.delete)
                    .frame(minWidth: InlySize.minTapHeight, minHeight: InlySize.minTapHeight)
                    .contentShape(Rectangle())
            }
            .accessibilityLabel(L10n.Common.actionDelete + ": " + album.name)
        }
        .padding(.horizontal, InlySpacing.listRowHorizontal)
        .padding(.vertical, InlySpacing.xs)
    }

    /// Очередь отправки, а без неё — предложение показать фото новым участникам.
    @ViewBuilder
    private func notices(_ albums: GroupAlbums) -> some View {
        if albums.pending {
            HStack(spacing: InlySpacing.s) {
                InlyHintText(text: albums.failedIDs.isEmpty ? L10n.Chat.shoppingSending : L10n.Chat.shoppingPending)
                if !albums.failedIDs.isEmpty {
                    Spacer(minLength: 0)
                    Button(L10n.Communication.actionRetry) { run(model.retryAlbums) }
                        .buttonStyle(.inlyQuiet)
                        .disabled(busy)
                }
            }
        } else if model.canShareAlbums {
            VStack(spacing: InlySpacing.xxs) {
                InlyHintText(text: L10n.Chat.albumsShareHint)
                Button(L10n.Chat.albumsShare) { run(model.shareAlbums) }
                    .buttonStyle(.inlyQuiet)
                    .disabled(busy)
            }
        }
    }

    /// Одно действие за раз.
    private func run(_ action: @escaping () async -> Void) {
        busy = true
        Task {
            await action()
            busy = false
        }
    }
}

/// Общее оформление альбомов.
extension View {
    /// Нижняя панель листа.
    func albumBottomBar() -> some View {
        padding(.horizontal, InlySpacing.listRowHorizontal)
            .padding(.vertical, InlySpacing.s)
            .frame(maxWidth: .infinity)
            .background(InlyColor.screenBackground)
    }

    /// Окно ввода названия: открыто, пока `name` не nil; пустое название сохранить нельзя.
    func albumNameAlert(_ title: String, name: Binding<String?>, onSave: @escaping (String) -> Void) -> some View {
        let text = Binding(get: { name.wrappedValue ?? "" }, set: { value in
            // Предел контракта — в единицах UTF-16, символ целиком не режем.
            var short = value
            while short.utf16.count > AlbumChange.maxName { short.removeLast() }
            name.wrappedValue = short
        })
        return alert(title, isPresented: Binding(get: { name.wrappedValue != nil }, set: { if !$0 { name.wrappedValue = nil } })) {
            TextField(L10n.Chat.albumsNameExample, text: text)
                .accessibilityIdentifier(AccessibilityID.albumsName)
            Button(L10n.Contact.nameSave) {
                let clean = text.wrappedValue.trimmingCharacters(in: .whitespacesAndNewlines)
                name.wrappedValue = nil
                if !clean.isEmpty { onSave(clean) }
            }
            .disabled(text.wrappedValue.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
            Button(L10n.Common.actionCancel, role: .cancel) { name.wrappedValue = nil }
        } message: {
            Text(L10n.Chat.albumsNameHint)
        }
    }
}

#if DEBUG
#Preview("Альбомы") {
    ChatAlbumsSheet(model: ContactChatViewModel(container: .preview(), contactID: CommunicationPreviewData.anna.id))
}
#endif
