//
//  ContactsStoreTests.swift
//  Inly · Тесты «Общения»
//
//  Что делает: локальные данные «Общения» — метки контактов переживают перезапуск, пустая метка стирается, лишние
//  метки чистятся по списку сервера, имя обрезается и ограничено длиной, «имя в превью» по умолчанию включено.
//  Зачем: метки живут только на устройстве (план §3) — потерять их или отправить на сервер нельзя.
//  Связи: ContactsStore, StorageKeys.Defaults.
//

import XCTest
@testable import GlassesVoice

/// Тесты локального хранилища «Общения».
@MainActor
final class ContactsStoreTests: XCTestCase {
    /// Свой набор настроек.
    private var defaults: UserDefaults!
    /// Имя набора.
    private let suite = "ContactsStoreTests"

    /// Чистый набор перед каждым тестом.
    override func setUp() async throws {
        defaults = UserDefaults(suiteName: suite)
        defaults.removePersistentDomain(forName: suite)
    }

    /// Метка сохраняется и читается новым хранилищем; пустая — стирается.
    func testLabelsPersist() {
        let store = ContactsStore(defaults: defaults)
        store.setLabel("  Анна  ", for: "c1")
        XCTAssertEqual(ContactsStore(defaults: defaults).label(for: "c1"), "Анна")
        store.setLabel("", for: "c1")
        XCTAssertNil(ContactsStore(defaults: defaults).label(for: "c1"))
    }

    /// Имя из телефонной книги сильнее метки и не пишется на диск (C-0018, ADR-043).
    func testPhoneNameWinsOverLabel() {
        let store = ContactsStore(defaults: defaults)
        store.setLabel("Аня", for: "c1")
        store.setLabel("Боря", for: "c2")
        store.setPhoneNames(["c1": "Анна Петрова"])
        XCTAssertEqual(store.label(for: "c1"), "Анна Петрова")
        XCTAssertEqual(store.label(for: "c2"), "Боря")
        XCTAssertTrue(store.isPhoneLinked("c1"))
        XCTAssertFalse(store.isPhoneLinked("c2"))
        XCTAssertEqual(ContactsStore(defaults: defaults).label(for: "c1"), "Аня")
    }

    /// Метки удалённых на сервере контактов забываются.
    func testCallJournal() {
        let store = ContactsStore(defaults: defaults)
        store.recordCall(RecentCall(id: "a", outgoing: true, viaLink: false, contactID: "c1"))
        store.recordCall(RecentCall(id: "b", outgoing: false, viaLink: true))
        store.recordCall(RecentCall(id: "a", outgoing: true, viaLink: false, contactID: "c1"))
        XCTAssertEqual(store.callJournal.map(\.id), ["b", "a"], "новые сверху, повтор id не пишется")
        XCTAssertEqual(ContactsStore(defaults: defaults).callJournal.map(\.id), ["b", "a"], "журнал переживает перезапуск")
        store.forgetCalls(contactID: "c1")
        XCTAssertEqual(store.callJournal.map(\.id), ["b"])
        for i in 0..<(ContactsStore.maxJournal + 5) { store.recordCall(RecentCall(id: "x\(i)", outgoing: true, viaLink: true)) }
        XCTAssertEqual(store.callJournal.count, ContactsStore.maxJournal)
    }

        func testPrune() {
        let store = ContactsStore(defaults: defaults)
        store.setLabel("A", for: "c1")
        store.setLabel("B", for: "c2")
        store.prune(keeping: ["c2"])
        XCTAssertNil(store.label(for: "c1"))
        XCTAssertEqual(store.label(for: "c2"), "B")
    }

    /// Имя: без пробелов по краям, пустое — `nil`, не длиннее предела.
    func testDisplayName() {
        let store = ContactsStore(defaults: defaults)
        XCTAssertNil(store.trimmedDisplayName)
        store.displayName = "  Сергей "
        XCTAssertEqual(store.trimmedDisplayName, "Сергей")
        store.displayName = String(repeating: "x", count: ContactsStore.maxLabelLength + 10)
        XCTAssertEqual(store.trimmedDisplayName?.count, ContactsStore.maxLabelLength)
    }

    /// «Показывать имя в превью» — по умолчанию да; выбор запоминается.
    func testPreviewNameDefault() {
        XCTAssertTrue(ContactsStore(defaults: defaults).showsNameInPreview)
        ContactsStore(defaults: defaults).showsNameInPreview = false
        XCTAssertFalse(ContactsStore(defaults: defaults).showsNameInPreview)
    }

    /// Ф9c: не больше трёх закреплённых, архив открепляет, всё переживает перезапуск; prune чистит закрепы и архив.
    func testPinsArchive() {
        let store = ContactsStore(defaults: defaults)
        for (index, id) in ["a", "b", "c"].enumerated() {
            XCTAssertTrue(store.setPinned(true, for: id, at: Date(timeIntervalSince1970: Double(index))))
        }
        XCTAssertFalse(store.setPinned(true, for: "d"), "no more than maxPinned chats")
        store.setArchived(true, for: "a")
        XCTAssertNil(store.pinned["a"], "an archived chat is unpinned")
        let reloaded = ContactsStore(defaults: defaults)
        XCTAssertEqual(Set(reloaded.pinned.keys), ["b", "c"])
        XCTAssertEqual(reloaded.archived, ["a"])
        reloaded.prune(keeping: ["b"])
        XCTAssertEqual(Set(reloaded.pinned.keys), ["b"])
        XCTAssertTrue(reloaded.archived.isEmpty)
    }

    /// Закреп с сервера (общий): закрепов несколько (C-0056); «откреплено» снимает только тот же закреп.
    func testServerPin() {
        let store = ContactsStore(defaults: defaults)
        store.applyServerPin(messageID: "m1", contactID: "c1", pinned: true)
        XCTAssertEqual(store.pinnedMessages["c1"], ["m1"])
        store.applyServerPin(messageID: "m2", contactID: "c1", pinned: false)
        XCTAssertEqual(store.pinnedMessages["c1"], ["m1"], "an unpinned other message keeps the pin")
        store.applyServerPin(messageID: "m2", contactID: "c1", pinned: true)
        XCTAssertEqual(store.pinnedMessages["c1"], ["m1", "m2"], "a second pin keeps the first")
        XCTAssertEqual(ContactsStore(defaults: defaults).pinnedMessages["c1"], ["m1", "m2"], "pins survive reload")
        store.applyServerPin(messageID: "m1", contactID: "c1", pinned: false)
        XCTAssertEqual(store.pinnedMessages["c1"], ["m2"])
        store.clearPinnedMessages(for: "c1")
        XCTAssertNil(store.pinnedMessages["c1"])
    }

    /// Старая запись закрепа (одна строка на чат, до C-0056) читается списком из одного.
    func testLegacySinglePinMigrates() {
        defaults.set(["c1": "m1"], forKey: StorageKeys.Defaults.chatPinnedMessage)
        XCTAssertEqual(ContactsStore(defaults: defaults).pinnedMessages["c1"], ["m1"])
    }
}
