//
//  ServerDirectory.swift
//  Inly · Конфиг сервера
//
//  Что делает: знает, на какой адрес сервера сейчас ходить. Держит последний валидный подписанный конфиг (кэш в
//  UserDefaults переживает перезапуск, подпись проверяется заново при чтении), перебирает `servers` по `priority`:
//  обновление идёт по списку, пока кто-то не ответит; сетевой сбой обычного запроса переключает на следующий адрес.
//  Обновление — при старте и раз в 6 ч.
//  Зачем: прямой inly.chat (Россия) и поддомен через Cloudflare (Европа) — один сервер двумя путями (ADR-030);
//  список меняется без релиза (C-0010). Без конфига — адрес по умолчанию https://inly.chat.
//  Связи: ConfigVerifier, ClientConfig, SessionClientFactory (адрес клиента), BackendSessionClient (сбой сети),
//  ServerFeatures (флаги из конфига); StorageKeys.Defaults.clientConfig; Android — ServerDirectory.kt.
//

#if !os(watchOS)
import Foundation

/// Каталог адресов сервера.
@MainActor
final class ServerDirectory {
    /// Каталог приложения.
    static let shared = ServerDirectory()

    /// Период обновления конфига: 6 ч (цикл — `ServerFeatures.keepFresh`).
    static let refreshPeriod: Duration = .seconds(6 * 3600)

    /// Адрес, на который сейчас ходят запросы.
    private(set) var activeURL: URL
    /// Принятый конфиг (флаги, пределы, адреса) или `nil`.
    private(set) var current: ClientConfig?

    /// Хранилище кэша.
    private let defaults: UserDefaults
    /// `GET <адрес>/v1/config`: тело удачного ответа или `nil` (сеть, отказ).
    private let fetch: @Sendable (URL) async -> Data?
    /// Проверка подписи.
    private let verifier: ConfigVerifier
    /// Часы.
    private let now: () -> Date
    /// Адрес, пока нет валидного конфига.
    private let defaultURL: URL
    /// Идёт обновление (второе не начинается).
    private var refreshing = false

    /// Каталог; без аргументов — боевой (UserDefaults, URLSession, зашитые ключи).
    init(defaults: UserDefaults = .standard,
         fetch: @escaping @Sendable (URL) async -> Data? = ServerDirectory.fetchConfig,
         verifier: ConfigVerifier = ConfigVerifier(),
         now: @escaping () -> Date = Date.init,
         defaultURL: URL = URL(string: AppLinks.defaultBackendAddress)!) {
        self.defaults = defaults
        self.fetch = fetch
        self.verifier = verifier
        self.now = now
        self.defaultURL = defaultURL
        activeURL = defaultURL
        load()
    }

    /// Адреса по порядку: из конфига или один адрес по умолчанию.
    private var candidates: [URL] {
        let urls = current?.orderedURLs ?? []
        return urls.isEmpty ? [defaultURL] : urls
    }

    /// Читает кэш: валидный и не просроченный конфиг ставит первый адрес.
    private func load() {
        guard let data = defaults.data(forKey: StorageKeys.Defaults.clientConfig),
              let config = verifier.verify(data, now: now()), let first = config.orderedURLs.first else { return }
        current = config
        activeURL = first
    }

    /// Обновляет конфиг: адреса по порядку, первый ответ с валидной подписью (не старше принятого) принимается, его
    /// адрес становится текущим. Никто не ответил — всё прежнее. Возвращает, принят ли конфиг.
    @discardableResult
    func refresh() async -> Bool {
        guard !refreshing else { return false }
        refreshing = true
        defer { refreshing = false }
        for url in candidates {
            // Тело ответа и проверенный конфиг.
            guard let body = await fetch(url), let config = verifier.verify(body, now: now()),
                  config.issuedAt >= (current?.issuedAt ?? 0) else { continue }
            current = config
            defaults.set(body, forKey: StorageKeys.Defaults.clientConfig)
            let urls = config.orderedURLs
            activeURL = urls.contains(url) ? url : (urls.first ?? defaultURL)
            return true
        }
        AppLog.trace(.telemetry, "конфиг сервера: не обновлён")
        return false
    }

    /// Адрес из списка каталога (а не адрес разработчика из настроек).
    func knows(_ url: URL) -> Bool { url == activeURL || candidates.contains(url) }

    /// Сетевой сбой запроса на `url`: если это текущий адрес, переключиться на следующий по кругу.
    func reportNetworkFailure(_ url: URL) {
        // Адреса и место текущего среди них.
        let list = candidates
        guard list.count > 1, url.absoluteString.hasPrefix(activeURL.absoluteString) else { return }
        let index = list.firstIndex(of: activeURL) ?? -1
        activeURL = list[(index + 1) % list.count]
        AppLog.trace(.telemetry, "сервер недоступен: следующий адрес из конфига")
    }

    /// Боевой запрос конфига: без токена, 200 — тело, иначе `nil`.
    nonisolated static func fetchConfig(_ base: URL) async -> Data? {
        var request = URLRequest(url: base.appendingPathComponent(BackendEndpoint.config))
        request.timeoutInterval = BackendEndpoint.requestTimeoutSeconds
        guard let (data, response) = try? await URLSession.shared.data(for: request),
              (response as? HTTPURLResponse)?.statusCode == 200 else { return nil }
        return data
    }
}
#endif
