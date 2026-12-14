//
//  ChannelCoreTests.swift
//  Inly · Тесты каналов
//
//  Что делает: шифр поста канала сверяется с образцом из protocol/channels.md (тот же, что на Android), чужие AAD
//  и ключ не открывают пост; хранилище ключей эпох — первый ключ побеждает, кривые пропускаются, экспорт/импорт.
//  Зачем: пост шифруется один раз ключом эпохи и читается на обеих платформах — байты должны совпасть (ADR-080).
//  Связи: ChannelCipher, ChannelKeyStore, InMemorySecureStore; как ChannelServiceTest на Android.
//

import XCTest
@testable import GlassesVoice

/// Тесты ядра каналов без сети.
@MainActor
final class ChannelCoreTests: XCTestCase {
    private let gid = "11111111-1111-1111-1111-111111111111"
    private let key = Data(0..<32)

    /// Образец из protocol/channels.md: ключ 00..1f, nonce нули, ep 1, client_id c1, «hi».
    func testCipherMatchesProtocolSample() {
        let body = ChannelCipher.seal(key, groupID: gid, ep: 1, clientID: "c1", Data("hi".utf8), nonce: Data(count: 12))
        XCTAssertEqual(body, "AAAAAAAAAAAAAAAAZtWqD+t6nH6zPx3jI81OoAvb")
        XCTAssertEqual(ChannelCipher.open(key, groupID: gid, ep: 1, clientID: "c1", body!), Data("hi".utf8))
    }

    /// Другая эпоха, client_id или ключ не открывают пост.
    func testCipherRejectsForeignContext() {
        let body = ChannelCipher.seal(key, groupID: gid, ep: 1, clientID: "c1", Data("hi".utf8))!
        XCTAssertNil(ChannelCipher.open(key, groupID: gid, ep: 2, clientID: "c1", body))
        XCTAssertNil(ChannelCipher.open(key, groupID: gid, ep: 1, clientID: "c2", body))
        XCTAssertNil(ChannelCipher.open(ChannelCipher.newKey(), groupID: gid, ep: 1, clientID: "c1", body))
        XCTAssertNil(ChannelCipher.open(key, groupID: gid, ep: 1, clientID: "c1", "мусор"))
    }

    /// Первый ключ эпохи побеждает; негодные ключи и эпохи пропускаются; onChange — только на новое.
    func testKeyStoreFirstWins() {
        let store = ChannelKeyStore(secure: InMemorySecureStore())
        var changes = 0
        store.onChange = { changes += 1 }
        XCTAssertTrue(store.put(gid.uppercased(), [1: key]))
        XCTAssertFalse(store.put(gid, [1: ChannelCipher.newKey()]))
        XCTAssertFalse(store.put(gid, [0: key, 2: Data(count: 5)]))
        XCTAssertEqual(store.key(gid, 1), key)
        XCTAssertFalse(store.has(gid, 2))
        XCTAssertEqual(store.groups(), [gid])
        XCTAssertEqual(changes, 1)
    }

    /// Экспорт для пакета истории переносит все эпохи на новое устройство.
    func testKeyStoreExportImport() {
        let source = ChannelKeyStore(secure: InMemorySecureStore())
        let k2 = ChannelCipher.newKey()
        source.put(gid, [1: key, 2: k2])
        let target = ChannelKeyStore(secure: InMemorySecureStore())
        target.importKeys(source.export())
        XCTAssertEqual(target.keys(gid), [1: key, 2: k2])
    }
}
