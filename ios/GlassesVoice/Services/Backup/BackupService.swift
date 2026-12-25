//
// BackupService.swift
// Inly iOS · Services · Копия переписки
//
// Что делает: копия переписки (C-0065, ADR-070, protocol/history-transfer.md § Б): запись `<device_id>.inlybak`
// (пакет истории без файлов + ссылки `file_ref` на вложения в `inly-media/`, только новые, с чисткой ненужных),
// восстановление (своя копия первой, затем остальные от новых к старым), новая обёртка после новой фразы.
// Копия прежнего телефона с тем же device_id (после восстановления) не затирается и не переобёртывается (ERR-0089).
// Зачем: телефон потерян — фраза возвращает и учётную запись, и переписку.
// Связи: BackupFile, BackupMedia, BackupKeyStore, BackupStorage, HistoryUploader / HistoryReader, MessagesStore;
// пара на Kotlin — services/backup/BackupService.kt; тест — BackupServiceTests.
//

import Foundation

/// Копия переписки.
final class BackupService: @unchecked Sendable {
    /// Расширение файла копии.
    static let fileExtension = ".inlybak"

    /// Ключ копии и обёртка.
    private let keys: BackupKeyStore
    /// Id телефона учётной записи.
    private let deviceID: () -> String?
    /// История телефона.
    private let store: @MainActor () -> MessagesStore?
    /// Временные файлы: открытый текст живёт там только во время записи и чтения.
    private let tempDir: URL
    /// Часы.
    private let now: () -> Date
    /// Имена контактов (кадр `labels`, ERR-0091).
    private let names: ContactNames

    /// Сервис на ключах `keys` и истории `store`.
    init(keys: BackupKeyStore, deviceID: @escaping () -> String?, store: @escaping @MainActor () -> MessagesStore?,
         tempDir: URL = FileManager.default.temporaryDirectory.appendingPathComponent("backup", isDirectory: true),
         now: @escaping () -> Date = Date.init, names: ContactNames = ContactNames()) {
        self.keys = keys
        self.deviceID = deviceID
        self.store = store
        self.tempDir = tempDir
        self.now = now
        self.names = names
    }

    // MARK: - Запись

    /// Записать копию в `storage`.
    func backup(_ storage: BackupStorage, options: BackupOptions = BackupOptions()) async -> BackupOutcome {
        let wraps = keys.wraps()
        guard !wraps.isEmpty else { return .noPhrase }
        guard let id = deviceID() else { return .noAccount }
        guard let (chats, files) = await MainActor.run(body: { store().map { ($0.archive.chats, $0.files) } }) else { return .noAccount }
        let labels = await MainActor.run { names.read() }
        let profile = await MainActor.run { names.readProfile() }
        let channelKeys = await MainActor.run { names.readChannelKeys() }
        let mbk = keys.mbk()
        guard preserveForeign(storage, id: id, mbk: mbk) else { return .failed }
        let existing = storage.mediaNames()
        let refs = options.media ? uploadMedia(storage, chats: chats, files: files, mbk: mbk, existing: existing, options: options) : []
        let plain = temp("backup"), sealed = temp("sealed")
        defer {
            try? FileManager.default.removeItem(at: plain)
            try? FileManager.default.removeItem(at: sealed)
        }
        let createdAt = Int(now().timeIntervalSince1970)
        do {
            try HistoryUploader.write(chats: chats, files: nil, to: plain, now: now(), refs: refs, labels: labels,
                                      profile: profile, channelKeys: channelKeys)
            try BackupFile.write(plain: plain, to: sealed, mbk: mbk, deviceID: id, createdAt: createdAt, wraps: wraps)
        } catch {
            return .failed
        }
        guard storage.put(id + Self.fileExtension, from: sealed) else {
            AppLog.trace(.talk, "копия: облако не записало")
            return .failed
        }
        // Вложения, на которые копия больше не ссылается, — после удачной записи; чужие копии рядом — не трогаем.
        if storage.backups().allSatisfy({ $0 == id + Self.fileExtension }) {
            let kept = Set(refs.map(\.object))
            for name in existing.subtracting(kept) { storage.delete("\(BackupMedia.dir)/\(name)") }
        }
        AppLog.trace(.talk, "копия: записана, вложений \(refs.count)")
        return .saved(createdAt: createdAt, mediaFiles: refs.count)
    }

    /// Новая фраза: перезаписать заголовок своей копии новой обёрткой; true — перезаписан (копии нет — тоже true).
    func rewrap(_ storage: BackupStorage) async -> Bool {
        let wraps = keys.wraps()
        guard !wraps.isEmpty, let id = deviceID() else { return false }
        let name = id + Self.fileExtension
        let local = temp("rewrap-in"), out = temp("rewrap-out")
        defer {
            try? FileManager.default.removeItem(at: local)
            try? FileManager.default.removeItem(at: out)
        }
        guard storage.fetch(name, to: local) else { return true }
        // Копия под другим MBK (прежний телефон) — новая обёртка её бы сломала.
        guard own(local, mbk: keys.mbk()) else { return true }
        return BackupFile.rewrap(local, to: out, wraps: wraps) && storage.put(name, from: out)
    }

    /// Файл копии `local` открывается нашим `mbk`.
    private func own(_ local: URL, mbk: Data) -> Bool {
        guard let header = BackupFile.header(local) else { return true }
        return BackupCrypto.unwrapDataKey(mbk: mbk, wrapped: header.dataKey, deviceID: header.deviceID, createdAt: header.createdAt) != nil
    }

    /// Своя по имени копия под другим MBK — копия прежнего телефона: переложить в `<id>.<created_at>.inlybak`.
    private func preserveForeign(_ storage: BackupStorage, id: String, mbk: Data) -> Bool {
        let local = temp("foreign")
        defer { try? FileManager.default.removeItem(at: local) }
        guard storage.fetch(id + Self.fileExtension, to: local), !own(local, mbk: mbk),
              let header = BackupFile.header(local) else { return true }
        let kept = storage.put("\(id).\(header.createdAt)\(Self.fileExtension)", from: local)
        AppLog.trace(.talk, "копия: прежняя копия сохранена рядом (\(kept))")
        return kept
    }

    /// Вложения новые первыми до предела; грузятся только те, которых нет.
    private func uploadMedia(_ storage: BackupStorage, chats: [String: [ChatMessage]], files: AttachmentFiles?, mbk: Data,
                             existing: Set<String>, options: BackupOptions) -> [FileRef] {
        guard let files else { return [] }
        let candidates = chats.values.joined()
            .filter { $0.delivery == .sent && $0.attachment?.localFile != nil && (options.video || $0.attachment?.kind != .video) }
            .sorted { $0.createdAt > $1.createdAt }
        var refs: [FileRef] = []
        var total = 0
        for message in candidates {
            guard let name = message.attachment?.localFile else { continue }
            let local = files.url(for: name)
            guard let size = (try? FileManager.default.attributesOfItem(atPath: local.path)[.size] as? NSNumber)?.intValue,
                  total + size <= options.mediaLimit else { continue }
            let object = BackupMedia.name(mbk: mbk, contactID: message.contactID, messageID: message.id)
            let key = BackupMedia.key(mbk: mbk, contactID: message.contactID, messageID: message.id)
            if !existing.contains(object) {
                let sealed = temp("media")
                defer { try? FileManager.default.removeItem(at: sealed) }
                guard (try? BackupMedia.seal(local, to: sealed, key: key)) != nil,
                      storage.put("\(BackupMedia.dir)/\(object)", from: sealed) else { continue }
            }
            refs.append(FileRef(contactID: message.contactID, messageID: message.id, object: object, key: key.base64URL, size: size))
            total += size
        }
        return refs
    }

    // MARK: - Восстановление

    /// Вернуть переписку из `storage` ключом фразы `phraseKey` (по умолчанию — от прошедшего восстановления).
    func restore(_ storage: BackupStorage, phraseKey: Data? = nil) async -> RestoreOutcome {
        guard let key = phraseKey ?? keys.takeRecoveredPhraseKey() else { return .noPhraseKey }
        let own = deviceID().map { $0 + Self.fileExtension }
        let all = storage.backups()
        let others = newestFirst(storage, names: all.filter { $0 != own })
        let candidates = (own.flatMap { all.contains($0) ? [$0] : nil } ?? []) + others
        var failure = RestoreOutcome.notFound
        for name in candidates {
            let outcome = await readOne(storage, name: name, phraseKey: key)
            if case .imported = outcome {
                // Отложенная рядом копия прежнего телефона своё отслужила.
                if name != own { storage.delete(name) }
                return outcome
            }
            if outcome == .corrupt || failure == .notFound { failure = outcome }
        }
        return failure
    }

    /// Открыть и импортировать одну копию `name`.
    private func readOne(_ storage: BackupStorage, name: String, phraseKey: Data) async -> RestoreOutcome {
        let local = temp("restore-in"), plain = temp("restore")
        defer {
            try? FileManager.default.removeItem(at: local)
            try? FileManager.default.removeItem(at: plain)
        }
        guard storage.fetch(name, to: local) else { return .notFound }
        switch BackupFile.read(local, to: plain, unwrap: { keys.unwrap(phraseKey: phraseKey, wraps: $0) }) {
        case .opened(let header, let mbk): return await importBackup(storage, plain: plain, mbk: mbk, wraps: header.wraps)
        case .wrongKey: return .wrongPhrase
        case .notBackup, .corrupt: return .corrupt
        }
    }

    /// Открытая копия → база телефона; вложения — из облака.
    private func importBackup(_ storage: BackupStorage, plain: URL, mbk: Data, wraps: [BackupWrap]) async -> RestoreOutcome {
        let files = await MainActor.run { store()?.files }
        var refs: [FileRef] = []
        var labels: [String: String] = [:]
        var profile = ""
        var channelKeys: [String: [Int: String]] = [:]
        var chats = HistoryReader.read(plain, files: nil, refs: &refs, labels: &labels, profile: &profile, channelKeys: &channelKeys)
        var restored = 0
        if let files {
            for ref in refs where restoreMedia(storage, ref: ref, chats: &chats, files: files) { restored += 1 }
        }
        let count = chats.values.reduce(0) { $0 + $1.count }
        let merged = chats, names = labels, ownName = profile, epochKeys = channelKeys
        await MainActor.run {
            store()?.importHistory(merged)
            store()?.flush()
            if !names.isEmpty { self.names.apply(names) }
            if !epochKeys.isEmpty { self.names.applyChannelKeys(epochKeys) }
            if !ownName.isEmpty { self.names.applyProfile(ownName) }
        }
        // Новой фразы ещё нет — берём ключ прежней копии: вложения в облаке не придётся грузить заново.
        keys.adopt(mbk, wraps: wraps)
        AppLog.trace(.talk, "копия: восстановлено сообщений \(count), вложений \(restored)")
        return .imported(messages: count, files: restored)
    }

    /// Одно вложение по ссылке: расшифровать в папку вложений и привязать; true — вернулось.
    private func restoreMedia(_ storage: BackupStorage, ref: FileRef, chats: inout [String: [ChatMessage]], files: AttachmentFiles) -> Bool {
        let contact = ref.contactID.lowercased(), message = ref.messageID.lowercased()
        guard let attachment = chats[contact]?.first(where: { $0.id == message })?.attachment,
              let key = Data(base64URL: ref.key) else { return false }
        let sealed = temp("media-in"), opened = temp("media-out")
        defer {
            try? FileManager.default.removeItem(at: sealed)
            try? FileManager.default.removeItem(at: opened)
        }
        guard storage.fetch("\(BackupMedia.dir)/\(ref.object)", to: sealed), BackupMedia.open(sealed, to: opened, key: key),
              let data = try? Data(contentsOf: opened),
              let name = try? files.write(data, extension: HistoryReader.fileExtension(mime: attachment.mime, name: attachment.name),
                                          fileName: attachment.kind == .file ? attachment.name : nil)
        else { return false }
        return HistoryReader.attach(&chats, contactID: contact, messageID: message, name: name)
    }

    /// Копии от новых к старым.
    private func newestFirst(_ storage: BackupStorage, names: [String]) -> [String] {
        names.compactMap { name -> (String, Int)? in
            let local = temp("header")
            defer { try? FileManager.default.removeItem(at: local) }
            guard storage.fetch(name, to: local), let header = BackupFile.header(local) else { return nil }
            return (name, header.createdAt)
        }
        .sorted { $0.1 > $1.1 }
        .map(\.0)
    }

    /// Новый временный файл.
    private func temp(_ prefix: String) -> URL {
        try? FileManager.default.createDirectory(at: tempDir, withIntermediateDirectories: true)
        return tempDir.appendingPathComponent("\(prefix)-\(UUID().uuidString).tmp")
    }
}
