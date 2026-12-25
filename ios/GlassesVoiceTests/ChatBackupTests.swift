//
// ChatBackupTests.swift
// Inly iOS · Тесты · Копия переписки и перенос
//
// Что делает: проверяет C-0065 (protocol/history-transfer.md): векторы ключа фразы как на Android; файл копии туда и обратно,
// чужая фраза, обрезка, смена фразы; пакет истории туда и обратно (кадры chat, file, file_ref); копия в папке → новый
// телефон восстанавливает переписку и вложения; копия прежнего телефона не затирается; разбор QR переноса;
// ECIES-ключ пакета открывается одноразовым ключом.
// Зачем: копия и перенос — ключи и криптография; формат обязан совпадать с Android и протоколом.
// Связи: BackupCrypto, BackupFile, BackupMedia, BackupService, DirectoryBackupStorage, HistoryUploader, HistoryReader,
// TransferQr, LabelsCipher.
//

import CryptoKit
import XCTest
@testable import GlassesVoice

/// Копия переписки и перенос по QR.
@MainActor
final class ChatBackupTests: XCTestCase {
    /// Временная папка теста.
    private var dir: URL!

    /// Новая папка.
    override func setUp() async throws {
        dir = FileManager.default.temporaryDirectory.appendingPathComponent("chat-backup-\(UUID().uuidString)", isDirectory: true)
        try FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
    }

    /// Папка и тестовые записи Keychain стёрты.
    override func tearDown() async throws {
        try? FileManager.default.removeItem(at: dir)
        for account in accounts { KeychainStore.set("", account: account) }
        accounts = []
    }

    /// Записи Keychain, созданные тестом.
    private var accounts: [String] = []

    /// K_phrase — те же векторы, что в protocol/history-transfer.md и BackupFileTest на Android.
    func testPhraseKeyVectors() {
        XCTAssertEqual(BackupCrypto.phraseKey(Data(repeating: 0x00, count: 16)).base64URL, "sjwWKk7X2vW2lmZ_DD6g7h0PCiL5s2tBc4424IbqIJU")
        XCTAssertEqual(BackupCrypto.phraseKey(Data(repeating: 0x7f, count: 16)).base64URL, "xqEZlzMrQ-8iBIX1v0LqMJbaMcUS-pkCGdwOl2bi80Q")
        XCTAssertEqual(BackupCrypto.phraseKey(Data(repeating: 0xff, count: 16)).base64URL, "caNTFgXBbeJdDpfWFYZdqN1ewx8oq0zJI6NfNvEdrd0")
    }

    /// Файл копии: открывается своей фразой, чужой — нет; обрезанный — «повреждена»; новая обёртка — новой фразой.
    func testBackupFileRoundTrip() throws {
        let phrase = Data(repeating: 1, count: 32), other = Data(repeating: 2, count: 32)
        let mbk = BackupCrypto.newKey()
        let plain = url("plain"), sealed = url("sealed"), opened = url("opened")
        let body = Data((0..<(BackupFile.chunk + 100)).map { UInt8($0 % 251) })
        try body.write(to: plain)
        let wrap = try XCTUnwrap(BackupCrypto.wrapMbk(phraseKey: phrase, mbk: mbk))
        let wraps = [BackupWrap(type: BackupFile.wrapPhrase, iv: wrap.iv, ct: wrap.ct)]
        try BackupFile.write(plain: plain, to: sealed, mbk: mbk, deviceID: "d1", createdAt: 1000, wraps: wraps)
        let unwrapWith: (Data) -> ([BackupWrap]) -> Data? = { key in { ws in
            ws.lazy.compactMap { BackupCrypto.unwrapMbk(phraseKey: key, wrapped: WrappedKey(iv: $0.iv, ct: $0.ct)) }.first } }

        guard case .opened(let header, let gotMbk) = BackupFile.read(sealed, to: opened, unwrap: unwrapWith(phrase)) else {
            return XCTFail("не открылась")
        }
        XCTAssertEqual(header.parts, 2)
        XCTAssertEqual(gotMbk, mbk)
        XCTAssertEqual(try Data(contentsOf: opened), body)
        guard case .wrongKey = BackupFile.read(sealed, to: opened, unwrap: unwrapWith(other)) else { return XCTFail("чужая фраза открыла") }

        let cut = url("cut")
        try (try Data(contentsOf: sealed)).prefix(BackupFile.chunk + 200).write(to: cut)
        guard case .corrupt = BackupFile.read(cut, to: opened, unwrap: unwrapWith(phrase)) else { return XCTFail("обрезка прошла молча") }

        let newWrap = try XCTUnwrap(BackupCrypto.wrapMbk(phraseKey: other, mbk: mbk))
        let rewrapped = url("rewrapped")
        XCTAssertTrue(BackupFile.rewrap(sealed, to: rewrapped, wraps: [BackupWrap(type: "phrase", iv: newWrap.iv, ct: newWrap.ct)]))
        guard case .opened = BackupFile.read(rewrapped, to: opened, unwrap: unwrapWith(other)) else { return XCTFail("новая фраза не открыла") }
        guard case .wrongKey = BackupFile.read(rewrapped, to: opened, unwrap: unwrapWith(phrase)) else { return XCTFail("старая фраза открыла") }
    }

    /// Вложение: туда и обратно; обрезанное — false.
    func testMediaCipher() throws {
        let key = BackupCrypto.newKey()
        let source = url("src"), sealed = url("sealed"), opened = url("opened")
        let body = Data((0..<(BackupFile.chunk * 2)).map { UInt8($0 % 241) })
        try body.write(to: source)
        try BackupMedia.seal(source, to: sealed, key: key)
        XCTAssertTrue(BackupMedia.open(sealed, to: opened, key: key))
        XCTAssertEqual(try Data(contentsOf: opened), body)
        try (try Data(contentsOf: sealed)).prefix(BackupFile.chunk).write(to: sealed)
        XCTAssertFalse(BackupMedia.open(sealed, to: opened, key: key))
    }

    /// Пакет истории: сообщения, файл, ссылка на вложение копии и имена контактов доходят до читателя.
    func testHistoryPackageRoundTrip() throws {
        let files = AttachmentFiles(directory: dir.appendingPathComponent("files-a"))
        let photo = Data([1, 2, 3, 4])
        let name = try files.write(photo, extension: "jpg")
        let chats = ["c1": [message("m1", text: "привет"), message("m2", file: name)]]
        let plain = url("package")
        let ref = FileRef(contactID: "c1", messageID: "m2", object: "abc", key: "k", size: 4)
        try HistoryUploader.write(chats: chats, files: files, to: plain, refs: [ref], labels: ["C1": "Мама"])

        let target = AttachmentFiles(directory: dir.appendingPathComponent("files-b"))
        var refs: [FileRef] = []
        var labels: [String: String] = [:]
        let read = HistoryReader.read(plain, files: target, refs: &refs, labels: &labels)
        XCTAssertEqual(labels, ["c1": "Мама"])
        XCTAssertEqual(read["c1"]?.map(\.id), ["m1", "m2"])
        XCTAssertEqual(read["c1"]?.first?.text, "привет")
        XCTAssertEqual(refs, [ref])
        let local = try XCTUnwrap(read["c1"]?.last?.attachment?.localFile)
        XCTAssertEqual(try Data(contentsOf: target.url(for: local)), photo)
    }

    /// Своё имя (ERR-0101): кадр `profile` доходит до читателя; без имени кадра нет.
    func testProfileFrameRoundTrip() throws {
        let plain = url("profile")
        try HistoryUploader.write(chats: [:], files: nil, to: plain, profile: "Anya")
        var refs: [FileRef] = []
        var labels: [String: String] = [:]
        var profile = ""
        _ = HistoryReader.read(plain, files: nil, refs: &refs, labels: &labels, profile: &profile)
        XCTAssertEqual(profile, "Anya")
        let empty = url("no-profile")
        try HistoryUploader.write(chats: [:], files: nil, to: empty)
        var none = ""
        _ = HistoryReader.read(empty, files: nil, refs: &refs, labels: &labels, profile: &none)
        XCTAssertEqual(none, "")
    }

    /// Векторы между платформами (F23 С1, protocol/vectors/history): пакет и копия Android и iOS читаются одинаково.
    func testCrossPlatformVectors() throws {
        // Папка векторов в корне репозитория.
        let folder = vectorsFolder()
        // Открытый текст пакета вектора — он же открытый текст копии.
        let plain = url("vectors-package")
        try HistoryUploader.write(chats: Self.vectorChats, files: nil, to: plain,
                                  now: Date(timeIntervalSince1970: TimeInterval(Self.vectorCreatedAt)),
                                  refs: Self.vectorRefs, labels: Self.vectorLabels)
        // Ключ фразы вектора.
        let phraseKey = BackupCrypto.phraseKey(Self.vectorEntropy)
        // Генерация: пишем свои файлы векторов и дальше не читаем — чужие могут быть ещё не созданы.
        if ProcessInfo.processInfo.environment["INLY_WRITE_VECTORS"] == "1" {
            try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
            let package = try Data(contentsOf: plain)
            try package.base64EncodedString()
                .write(to: folder.appendingPathComponent("package-ios.b64"), atomically: true, encoding: .utf8)
            let wrap = try XCTUnwrap(BackupCrypto.wrapMbk(phraseKey: phraseKey, mbk: Self.vectorMbk))
            let sealed = url("vectors-backup")
            try BackupFile.write(plain: plain, to: sealed, mbk: Self.vectorMbk, deviceID: Self.vectorDevice,
                                 createdAt: Self.vectorCreatedAt,
                                 wraps: [BackupWrap(type: BackupFile.wrapPhrase, iv: wrap.iv, ct: wrap.ct)])
            let backup = try Data(contentsOf: sealed)
            try backup.base64EncodedString()
                .write(to: folder.appendingPathComponent("backup-ios.inlybak.b64"), atomically: true, encoding: .utf8)
            return
        }
        // Пакеты: свой и чужой.
        for name in ["package-android.b64", "package-ios.b64"] {
            let package = try unbase64(name, from: folder, to: url("read-\(name)"))
            var refs: [FileRef] = []
            var labels: [String: String] = [:]
            let chats = HistoryReader.read(package, files: nil, refs: &refs, labels: &labels)
            assertVectorChats(chats, name: name)
            XCTAssertEqual(refs, Self.vectorRefs, name)
            XCTAssertEqual(labels, Self.vectorLabels, name)
        }
        // Копии: своя и чужая открываются ключом фразы, MBK = 0x22…
        let unwrap: ([BackupWrap]) -> Data? = { wraps in
            wraps.lazy.compactMap {
                BackupCrypto.unwrapMbk(phraseKey: phraseKey, wrapped: WrappedKey(iv: $0.iv, ct: $0.ct))
            }
            .first
        }
        let foreignKey = BackupCrypto.phraseKey(Self.foreignEntropy)
        let unwrapForeign: ([BackupWrap]) -> Data? = { wraps in
            wraps.lazy.compactMap {
                BackupCrypto.unwrapMbk(phraseKey: foreignKey, wrapped: WrappedKey(iv: $0.iv, ct: $0.ct))
            }
            .first
        }
        for name in ["backup-android.inlybak.b64", "backup-ios.inlybak.b64"] {
            let backup = try unbase64(name, from: folder, to: url("backup-\(name)"))
            let opened = url("opened-\(name)")
            guard case .opened(let header, let mbk) = BackupFile.read(backup, to: opened, unwrap: unwrap) else {
                return XCTFail("\(name): копия не открылась")
            }
            XCTAssertEqual(header.deviceID, Self.vectorDevice, name)
            XCTAssertEqual(header.createdAt, Self.vectorCreatedAt, name)
            XCTAssertEqual(mbk, Self.vectorMbk, name)
            // Открытый текст копии — тот же пакет.
            var refs: [FileRef] = []
            var labels: [String: String] = [:]
            let chats = HistoryReader.read(opened, files: nil, refs: &refs, labels: &labels)
            assertVectorChats(chats, name: name)
            XCTAssertEqual(refs, Self.vectorRefs, name)
            XCTAssertEqual(labels, Self.vectorLabels, name)
            // Чужая фраза — «не та фраза».
            guard case .wrongKey = BackupFile.read(backup, to: url("wrong-\(name)"), unwrap: unwrapForeign) else {
                return XCTFail("\(name): чужая фраза открыла")
            }
        }
    }

    /// Правило имён (ERR-0091, F23 С7): своя метка не затирается, пустая — заменяется, пустое входящее — мимо.
    func testContactNamesMissing() {
        let own = ["c1": "Своя метка", "c2": ""]
        let incoming = ["c1": "Мама", "c2": "Папа", "c3": ""]
        XCTAssertEqual(ContactNames.missing(own: own, incoming: incoming), ["c2": "Папа"])
    }

    /// Копия с вложением → «новый телефон» ключом той же фразы; копия прежнего телефона не затирается новой фразой.
    func testBackupServiceRestoreAndForeignCopy() async throws {
        let cloud = DirectoryBackupStorage(root: dir.appendingPathComponent("cloud"))
        let phrase = Data(repeating: 9, count: 32)
        let filesA = AttachmentFiles(directory: dir.appendingPathComponent("a"))
        let photo = Data((0..<1000).map { UInt8($0 % 200) })
        let oldStore = MessagesStore(storage: nil, files: filesA)
        oldStore.importHistory(["c1": [message("m1", text: "раз"), message("m2", file: try filesA.write(photo, extension: "jpg"))]])
        let oldKeys = keys()
        oldKeys.wrapWithPhrase(phrase)
        let old = BackupService(keys: oldKeys, deviceID: { "dev" }, store: { oldStore }, tempDir: dir.appendingPathComponent("tmp-a"))
        guard case .saved(_, let media) = await old.backup(cloud, options: BackupOptions(media: true)) else { return XCTFail("не записана") }
        XCTAssertEqual(media, 1)

        // Новый телефон (тот же device_id после восстановления) успел создать новую фразу до возврата переписки.
        let filesB = AttachmentFiles(directory: dir.appendingPathComponent("b"))
        let newStore = MessagesStore(storage: nil, files: filesB)
        let newKeys = keys()
        newKeys.wrapWithPhrase(Data(repeating: 3, count: 32))
        let fresh = BackupService(keys: newKeys, deviceID: { "dev" }, store: { newStore }, tempDir: dir.appendingPathComponent("tmp-b"))
        let rewrapped = await fresh.rewrap(cloud)
        XCTAssertTrue(rewrapped)
        guard case .saved = await fresh.backup(cloud) else { return XCTFail("новая копия не записана") }
        XCTAssertEqual(cloud.backups().count, 2)

        let restored = await fresh.restore(cloud, phraseKey: phrase)
        XCTAssertEqual(restored, .imported(messages: 2, files: 1))
        XCTAssertEqual(newStore.messages(for: "c1").map(\.id), ["m1", "m2"])
        let local = try XCTUnwrap(newStore.messages(for: "c1").last?.attachment?.localFile)
        XCTAssertEqual(try Data(contentsOf: filesB.url(for: local)), photo)
        XCTAssertEqual(cloud.backups(), ["dev.inlybak"])
        let wrong = await fresh.restore(cloud, phraseKey: Data(repeating: 4, count: 32))
        XCTAssertEqual(wrong, .wrongPhrase)
    }

    /// QR переноса: своя строка разбирается, чужая и испорченная — нет.
    func testTransferQr() {
        let key = Data(repeating: 5, count: 65).base64URL
        let nonce = Data(repeating: 6, count: 16).base64URL
        let qr = TransferQr(publicKey: key, nonce: nonce, agreementKey: key)
        XCTAssertEqual(TransferQr.parse(qr.uri), qr)
        XCTAssertNil(TransferQr.parse("inly-link:abc"))
        XCTAssertNil(TransferQr.parse("inly://transfer?v=2&k=\(key)&n=\(nonce)&e=\(key)"))
        XCTAssertNil(TransferQr.parse("inly://transfer?v=1&k=\(key)&n=AAAA&e=\(key)"))
    }

    /// Ключ пакета переноса: запечатан на одноразовый ключ `e` из QR и им же открывается.
    func testTransferBoxOpensWithAgreementKey() throws {
        let agreement = P256.KeyAgreement.PrivateKey()
        let key = SymmetricKey(size: .bits256)
        let box = try XCTUnwrap(LabelsCipher.sealKey(recipientSPKI: agreement.publicKey.derRepresentation.base64URL, key: key))
        let opened = try XCTUnwrap(LabelsCipher.open(privateKey: agreement, box: box))
        XCTAssertEqual(String(decoding: opened, as: UTF8.self), key.withUnsafeBytes { Data($0) }.base64URL)
        XCTAssertNil(LabelsCipher.open(privateKey: P256.KeyAgreement.PrivateKey(), box: box))
    }

    // MARK: - Помощники

    /// Время пакета и копии вектора, unix-с.
    private static let vectorCreatedAt = 1_764_800_000
    /// Энтропия фразы E — 16 байт `0x11`.
    private static let vectorEntropy = Data(repeating: 0x11, count: 16)
    /// Чужая энтропия фразы — 16 байт `0x12`.
    private static let foreignEntropy = Data(repeating: 0x12, count: 16)
    /// Ключ копии MBK — 32 байта `0x22`.
    private static let vectorMbk = Data(repeating: 0x22, count: 32)
    /// id телефона копии.
    private static let vectorDevice = "vec-device"
    /// Ссылка на вложение копии в облаке (кадр `file_ref`).
    private static let vectorRefs = [FileRef(contactID: "c1", messageID: "m3", object: "abc", key: "k", size: 4)]
    /// Имена контактов (кадр `labels`).
    private static let vectorLabels = ["c1": "Мама"]

    /// Сообщения вектора: m1 своё «привет», m2 чужой ответ с правкой и реакцией, m3 своё фото без файла.
    private static var vectorChats: [String: [ChatMessage]] {
        var reply = ChatMessage(id: "m2", clientID: nil, contactID: "c1", outgoing: false, text: "ответ",
                                createdAt: Date(timeIntervalSince1970: 110))
        reply.replyTo = "m1"
        reply.editedAt = Date(timeIntervalSince1970: 150)
        reply.reactionMine = "👍"
        var photo = ChatMessage(id: "m3", clientID: nil, contactID: "c1", outgoing: true,
                                createdAt: Date(timeIntervalSince1970: 120))
        photo.attachment = ChatAttachment(kind: .image, mime: "image/jpeg", name: nil, size: 4, localFile: nil)
        let first = ChatMessage(id: "m1", clientID: nil, contactID: "c1", outgoing: true, text: "привет",
                                createdAt: Date(timeIntervalSince1970: 100))
        // Чат группы (C-0051): отправитель, его имя и реакции участников.
        var group = ChatMessage(id: "m4", clientID: nil, contactID: "g:g1", outgoing: false, text: "всем",
                                createdAt: Date(timeIntervalSince1970: 130))
        group.senderMemberID = "u2"
        group.senderName = "Боря"
        group.memberReactions = ["u1": "❤️", "u2": "👍"]
        return ["c1": [first, reply, photo], "g:g1": [group]]
    }

    /// Папка векторов `protocol/vectors/history`: от файла теста вверх до корня репозитория.
    private func vectorsFolder() -> URL {
        var dir = URL(fileURLWithPath: #filePath).deletingLastPathComponent()
        while dir.path != "/" {
            if FileManager.default.fileExists(atPath: dir.appendingPathComponent("protocol/history-package.md").path) {
                return dir.appendingPathComponent("protocol/vectors/history", isDirectory: true)
            }
            dir.deleteLastPathComponent()
        }
        XCTFail("не найден корень репозитория с protocol/vectors/history")
        return dir
    }

    /// Файл вектора `name` из папки `folder`, байты из base64; по пути `target`.
    private func unbase64(_ name: String, from folder: URL, to target: URL) throws -> URL {
        // Строка base64 из файла вектора.
        let text = try String(contentsOf: folder.appendingPathComponent(name), encoding: .utf8)
        guard let bytes = Data(base64Encoded: text.trimmingCharacters(in: .whitespacesAndNewlines)) else {
            throw CocoaError(.fileReadCorruptFile)
        }
        try bytes.write(to: target)
        return target
    }

    /// Сверка сообщений вектора: m1 «привет», m2 ответ с правкой и реакцией, m3 фото без файла.
    private func assertVectorChats(_ chats: [String: [ChatMessage]], name: String) {
        guard let list = chats["c1"] else { return XCTFail("\(name): нет чата c1") }
        XCTAssertEqual(list.map(\.id), ["m1", "m2", "m3"], name)
        guard list.count == 3 else { return XCTFail("\(name): сообщений \(list.count)") }
        XCTAssertEqual(list[0].outgoing, true, name)
        XCTAssertEqual(list[0].text, "привет", name)
        XCTAssertEqual(list[0].createdAt, Date(timeIntervalSince1970: 100), name)
        XCTAssertEqual(list[1].outgoing, false, name)
        XCTAssertEqual(list[1].text, "ответ", name)
        XCTAssertEqual(list[1].replyTo, "m1", name)
        XCTAssertEqual(list[1].editedAt, Date(timeIntervalSince1970: 150), name)
        XCTAssertEqual(list[1].reactionMine, "👍", name)
        XCTAssertEqual(list[2].outgoing, true, name)
        XCTAssertEqual(list[2].attachment?.kind, .image, name)
        XCTAssertEqual(list[2].attachment?.mime, "image/jpeg", name)
        XCTAssertEqual(list[2].attachment?.size, 4, name)
        XCTAssertNil(list[2].attachment?.localFile, name)
        // Чат группы: кто написал и реакции участников (C-0051).
        guard let group = chats["g:g1"]?.first else { return XCTFail("\(name): нет чата группы") }
        XCTAssertEqual(group.text, "всем", name)
        XCTAssertEqual(group.senderMemberID, "u2", name)
        XCTAssertEqual(group.senderName, "Боря", name)
        XCTAssertEqual(group.memberReactions, ["u1": "❤️", "u2": "👍"], name)
    }

    /// Файл в папке теста.
    private func url(_ name: String) -> URL { dir.appendingPathComponent(name) }

    /// Ключи копии на своих записях Keychain.
    private func keys() -> BackupKeyStore {
        let suffix = UUID().uuidString
        let key = "test.backup.mbk.\(suffix)", wrap = "test.backup.wrap.\(suffix)", auto = "test.backup.auto.\(suffix)"
        accounts += [key, wrap, auto]
        return BackupKeyStore(keyAccount: key, wrapAccount: wrap, autoAccount: auto)
    }

    /// Своё отправленное сообщение чата c1.
    private func message(_ id: String, text: String? = nil, file: String? = nil) -> ChatMessage {
        var message = ChatMessage(id: id, clientID: nil, contactID: "c1", outgoing: true, text: text,
                                  createdAt: Date(timeIntervalSince1970: id == "m1" ? 100 : 200))
        if let file {
            message.attachment = ChatAttachment(kind: .image, mime: "image/jpeg", name: nil, size: 4, localFile: file)
        }
        return message
    }
}
