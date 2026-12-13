//
//  StickerStore.swift
//  Inly · Services · Stickers
//
//  Что делает: наборы стикеров на устройстве (C-0072, ADR-079): вшитый базовый набор (`Stickers/inly.bundle`),
//  загруженные с сервера целиком — в `<dir>/<pack>/<v>/` (manifest.json + <i>.webp), картинки по ссылке `st` и
//  «недавние» (`<dir>/recent.json`, только на этом устройстве).
//  Зачем: стикер — ссылка на набор, а не файл; картинку для ленты и пикера даёт это хранилище, без сети.
//  Связи: ChatSticker; StickerBackendProviding; Android — StickerService.kt; протокол — e2e.md § «Стикеры».
//

import Foundation

/// Набор стикеров.
struct StickerPack: Equatable, Identifiable {
    /// id набора.
    let id: String
    /// Версия.
    let v: Int
    /// Название по языкам (`ru`, `en`).
    let title: [String: String]
    /// Обложка — стикер набора.
    let cover: ChatSticker
    /// Стикеры по порядку манифеста.
    let stickers: [ChatSticker]

    /// Название на языке `language`, иначе английское, иначе id.
    func title(_ language: String) -> String { title[language] ?? title["en"] ?? id }
}

/// Манифест набора (`manifest.json`).
struct StickerManifest: Decodable {
    /// Стикер в манифесте.
    struct Item: Decodable {
        /// id стикера.
        let i: String
        /// Эмодзи.
        let e: String
    }

    /// id набора.
    let id: String
    /// Версия.
    let v: Int
    /// Название по языкам.
    let title: [String: String]?
    /// id обложки.
    let cover: String
    /// Стикеры.
    let stickers: [Item]

    /// Набор; кривой (id, пусто, нет обложки) — nil.
    var pack: StickerPack? {
        let list = stickers.map { ChatSticker(pack: id, id: $0.i, emoji: $0.e) }.filter(\.isValid)
        guard ChatSticker.validID(id), v > 0, let first = list.first(where: { $0.id == cover }) else { return nil }
        return StickerPack(id: id, v: v, title: title ?? [:], cover: first, stickers: list)
    }

    /// Набор из байтов манифеста; не разобрался — nil.
    static func pack(_ data: Data) -> StickerPack? { (try? JSONDecoder().decode(StickerManifest.self, from: data))?.pack }
}

/// Хранилище наборов.
@MainActor
final class StickerStore: ObservableObject {
    /// Наборы на устройстве: базовый первым, затем загруженные.
    @Published private(set) var packs: [StickerPack] = []
    /// Недавно отправленные с этого устройства, новые первыми.
    @Published private(set) var recent: [ChatSticker] = []

    /// Папка базового набора в приложении; nil — нет.
    private let baseDir: URL?
    /// Папка загруженных наборов и недавних.
    private let dir: URL
    /// Сервер наборов; nil — устройство ещё без учётной записи.
    private let backend: () -> StickerBackendProviding?
    /// Часы (пауза после неудачной загрузки).
    private let now: () -> Date
    /// Картинки, уже прочитанные с диска.
    private var cache: [String: Data] = [:]
    /// Набор → время последней неудачной загрузки.
    private var failedAt: [String: Date] = [:]
    /// Идёт загрузка набора.
    private var loading: [String: Task<Bool, Never>] = [:]

    /// Недавних не больше.
    static let recentLimit = 16
    /// Повтор загрузки после неудачи — не раньше, секунд.
    static let retrySeconds: TimeInterval = 60
    /// Предел архива и распакованного набора.
    static let maxBytes = 8 * 1024 * 1024

    init(baseDir: URL? = Bundle.main.url(forResource: "inly", withExtension: "bundle"), dir: URL,
         backend: @escaping () -> StickerBackendProviding?, now: @escaping () -> Date = Date.init) {
        self.baseDir = baseDir
        self.dir = dir
        self.backend = backend
        self.now = now
        packs = load()
        recent = readRecent()
    }

    /// WebP картинки `sticker`; nil — набора или стикера нет на устройстве (показать эмодзи).
    func image(_ sticker: ChatSticker) -> Data? {
        guard let pack = packs.first(where: { $0.id == sticker.pack }),
              pack.stickers.contains(where: { $0.id == sticker.id }) else { return nil }
        let key = "\(pack.id)/\(pack.v)/\(sticker.id)"
        if let data = cache[key] { return data }
        let url = folder(of: pack).appendingPathComponent("\(sticker.id).webp")
        guard let data = try? Data(contentsOf: url) else { return nil }
        if cache.count > 64 { cache.removeAll() }
        cache[key] = data
        return data
    }

    /// Набор `pack` на устройстве: есть — сразу true, нет — качает целиком с сервера; не вышло — false.
    func ensure(_ pack: String) async -> Bool {
        guard ChatSticker.validID(pack) else { return false }
        if packs.contains(where: { $0.id == pack }) { return true }
        if let running = loading[pack] { return await running.value }
        if let failed = failedAt[pack], now().timeIntervalSince(failed) < Self.retrySeconds { return false }
        let task = Task { await download(pack) }
        loading[pack] = task
        let ok = await task.value
        loading[pack] = nil
        if ok { packs = load() } else { failedAt[pack] = now() }
        return ok
    }

    /// Стикер отправлен — в начало «недавних».
    func used(_ sticker: ChatSticker) {
        recent = Array(([sticker] + recent.filter { $0 != sticker }).prefix(Self.recentLimit))
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        if let data = try? JSONEncoder().encode(recent) { try? data.write(to: dir.appendingPathComponent("recent.json"), options: .atomic) }
    }

    // MARK: - Файлы

    /// Папка картинок набора: загруженная копия или вшитый базовый.
    private func folder(of pack: StickerPack) -> URL {
        let downloaded = dir.appendingPathComponent("\(pack.id)/\(pack.v)")
        if FileManager.default.fileExists(atPath: downloaded.appendingPathComponent("manifest.json").path) { return downloaded }
        return baseDir ?? downloaded
    }

    /// Базовый набор, затем загруженные (самая новая версия каждого).
    private func load() -> [StickerPack] {
        var result: [StickerPack] = []
        if let baseDir, let data = try? Data(contentsOf: baseDir.appendingPathComponent("manifest.json")),
           let base = StickerManifest.pack(data) {
            result.append(base)
        }
        let names = (try? FileManager.default.contentsOfDirectory(atPath: dir.path)) ?? []
        for name in names.sorted() where ChatSticker.validID(name) && !result.contains(where: { $0.id == name }) {
            let packDir = dir.appendingPathComponent(name)
            let versions = ((try? FileManager.default.contentsOfDirectory(atPath: packDir.path)) ?? [])
                .compactMap(Int.init).sorted(by: >)
            for v in versions {
                guard let data = try? Data(contentsOf: packDir.appendingPathComponent("\(v)/manifest.json")),
                      let pack = StickerManifest.pack(data), pack.id == name, pack.v == v else { continue }
                result.append(pack)
                break
            }
        }
        return result
    }

    /// Недавние из файла; нет или битый — пусто.
    private func readRecent() -> [ChatSticker] {
        guard let data = try? Data(contentsOf: dir.appendingPathComponent("recent.json")),
              let list = try? JSONDecoder().decode([ChatSticker].self, from: data) else { return [] }
        return Array(list.compactMap(\.normalized).prefix(Self.recentLimit))
    }

    /// Каталог → zip → проверка → `<pack>/<v>`.
    private func download(_ pack: String) async -> Bool {
        guard let backend = backend(),
              let info = try? await backend.stickerCatalog().first(where: { $0.id == pack }),
              info.v > 0, info.size <= Self.maxBytes,
              let zip = try? await backend.stickerPack(pack, v: info.v),
              let files = Self.storedZipEntries(zip),
              let manifest = files["manifest.json"], let parsed = StickerManifest.pack(manifest),
              parsed.id == pack, parsed.v == info.v,
              parsed.stickers.allSatisfy({ files["\($0.id).webp"] != nil }) else {
            NSLog("стикеры: набор не загружен")
            return false
        }
        let target = dir.appendingPathComponent("\(pack)/\(info.v)")
        let temp = dir.appendingPathComponent("\(pack)/.tmp-\(info.v)")
        let fm = FileManager.default
        try? fm.removeItem(at: temp)
        do {
            try fm.createDirectory(at: temp, withIntermediateDirectories: true)
            for (name, data) in files { try data.write(to: temp.appendingPathComponent(name)) }
            try? fm.removeItem(at: target)
            try fm.moveItem(at: temp, to: target)
            return true
        } catch {
            try? fm.removeItem(at: temp)
            return false
        }
    }

    // MARK: - Zip без сжатия

    /// Файлы архива без сжатия (метод stored, e2e.md § «Стикеры»): только `manifest.json` и `<id>.webp` в корне,
    /// всего не больше `maxBytes`; сжатая часть, кривой заголовок или выход за границы — nil.
    nonisolated static func storedZipEntries(_ zip: Data) -> [String: Data]? {
        let bytes = [UInt8](zip)
        func u16(_ at: Int) -> Int { Int(bytes[at]) | Int(bytes[at + 1]) << 8 }
        func u32(_ at: Int) -> Int { u16(at) | u16(at + 2) << 16 }
        var files: [String: Data] = [:]
        var at = 0
        var total = 0
        while at + 30 <= bytes.count, u32(at) == 0x0403_4B50 {
            let flags = u16(at + 6)
            let method = u16(at + 8)
            let size = u32(at + 18)
            let nameLength = u16(at + 26)
            let extraLength = u16(at + 28)
            let start = at + 30 + nameLength + extraLength
            // Сжатие и размер после данных (бит 3) не поддерживаются: архив собирает scripts/stickers-pack.sh (zip -0).
            guard method == 0, flags & 0x08 == 0, start + size <= bytes.count, at + 30 + nameLength <= bytes.count else { return nil }
            let name = String(decoding: bytes[(at + 30)..<(at + 30 + nameLength)], as: UTF8.self)
            total += size
            guard total <= maxBytes else { return nil }
            let isWebP = name.hasSuffix(".webp") && ChatSticker.validID(String(name.dropLast(5)))
            if name == "manifest.json" || isWebP { files[name] = Data(bytes[start..<(start + size)]) }
            at = start + size
        }
        return files.isEmpty ? nil : files
    }
}
