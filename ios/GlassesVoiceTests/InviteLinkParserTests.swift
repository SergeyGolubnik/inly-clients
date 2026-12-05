//
//  InviteLinkParserTests.swift
//  Inly · Тесты «Общения»
//
//  Что делает: разбор ссылок «Общения» — Universal Link на обоих доменах, `inly://c/<код>`, ручной ввод с дефисом и
//  путаницей O/0, I/L/1, чужие хосты, другие пути и мусор; вид «XXXX-XXXX».
//  Зачем: план «Общение», фаза 4, §11 — ссылка из iMessage и QR камерой должны открывать приложение, чужие — нет; код
//  приводится как на сервере (`backend/lib/invite-code.mjs`).
//  Связи: InviteLinkParser.
//

import XCTest
@testable import GlassesVoice

/// Тесты разбора ссылок и кодов.
final class InviteLinkParserTests: XCTestCase {
    /// Код ссылки на новом домене и www; прежний домен в 2.0 — чужой (владелец 12.10).
    func testUniversalLinksOnTheNewDomainOnly() {
        for host in ["inly.chat", "www.inly.chat"] {
            XCTAssertEqual(InviteLinkParser.code(from: URL(string: "https://\(host)/c/7K2M9QXA")!), "7K2M9QXA", host)
        }
        XCTAssertNil(InviteLinkParser.code(from: URL(string: "https://old.example/c/7K2M9QXA")!))
    }

    /// Запасная схема приложения.
    func testAppScheme() {
        XCTAssertEqual(InviteLinkParser.code(from: URL(string: "inly://c/7k2m9qxa")!), "7K2M9QXA")
        // `inly://translator` — старые пуши (алиас вкладки «Общение»), не приглашение.
        XCTAssertNil(InviteLinkParser.code(from: URL(string: "inly://translator")!), "a push link is not an invitation")
    }

    /// Чужие хосты, http, другие пути, неверная длина — не код.
    func testRejectsForeignLinks() {
        for link in ["https://example.com/c/7K2M9QXA", "http://inly.chat/c/7K2M9QXA", "https://inly.chat/privacy",
                     "https://inly.chat/c/7K2M9QX", "https://inly.chat/c/7K2M9QXA/extra", "https://inly.chat/c/7K2M9QXU"] {
            XCTAssertNil(InviteLinkParser.code(from: URL(string: link)!), link)
        }
    }

    /// Ручной ввод: регистр, дефис, пробелы, O → 0, I/L → 1; ссылка целиком в поле — тоже код.
    func testManualInput() {
        XCTAssertEqual(InviteLinkParser.code(fromText: " 7k2m-9qxa "), "7K2M9QXA")
        XCTAssertEqual(InviteLinkParser.code(fromText: "OIL2-ABCD"), "0112ABCD")
        XCTAssertEqual(InviteLinkParser.code(fromText: "https://inly.chat/c/7K2M9QXA"), "7K2M9QXA")
        XCTAssertNil(InviteLinkParser.code(fromText: "hello"))
        XCTAssertNil(InviteLinkParser.code(fromText: ""))
    }

    /// Вид для глаз.
    func testDisplay() {
        XCTAssertEqual(InviteLinkParser.display("7K2M9QXA"), "7K2M-9QXA")
        XCTAssertEqual(InviteLinkParser.display("ABC"), "ABC")
    }

    /// С2 · QR: камера отдаёт строку — ссылку, запасную схему или код руками; всё это один код (H-0043).
    func test_С2_QrStringGivesTheInviteCode() {
        XCTAssertEqual(InviteLinkParser.code(fromText: "https://inly.chat/c/7K2M9QXA"), "7K2M9QXA")
        XCTAssertEqual(InviteLinkParser.code(fromText: "inly://c/7k2m9qxa"), "7K2M9QXA")
        XCTAssertEqual(InviteLinkParser.code(fromText: " 7K2M-9QXA "), "7K2M9QXA")
        XCTAssertNil(InviteLinkParser.code(fromText: "WIFI:S:Inly;T:WPA;P:secret;;"), "чужой QR — не код")
        XCTAssertNil(InviteLinkParser.code(fromText: "https://inly.chat/u/anna"), "визитка — не приглашение")
    }

    /// С3 · Личная визитка `/u/<id>` (ADR-041): id контакта из ссылки, приглашением не считается (H-0043).
    func test_С3_ContactCardGivesTheContactID() throws {
        // Ссылка визитки из «Контактов» телефона.
        let card = try XCTUnwrap(URL(string: "https://inly.chat/u/5f0c1d2e-3a4b-4c5d-8e6f-7a8b9c0d1e2f"))
        XCTAssertNil(InviteLinkParser.code(from: card), "визитка не гасит приглашение")
        XCTAssertEqual(PhoneContactsStore.contactID(from: card), "5f0c1d2e-3a4b-4c5d-8e6f-7a8b9c0d1e2f")
        XCTAssertEqual(PhoneContactsStore.contactID(from: try XCTUnwrap(URL(string: "inly://u/c1"))), "c1")
        XCTAssertEqual(PhoneContactsStore.url(contactID: "c1"), "https://inly.chat/u/c1")
        XCTAssertNil(PhoneContactsStore.contactID(from: try XCTUnwrap(URL(string: "https://example.com/u/c1"))))
        XCTAssertNil(PhoneContactsStore.contactID(from: try XCTUnwrap(URL(string: "https://inly.chat/c/7K2M9QXA"))),
                     "приглашение не путается с визиткой")
    }

    /// Ссылка группы `/g/<код>` (C-0051, H-0078): Universal Link и запасная схема дают код группы, `/c/` — нет.
    func testGroupLinkGivesTheGroupCode() {
        XCTAssertEqual(InviteLinkParser.groupCode(from: URL(string: "https://inly.chat/g/7K2M9QXA")!), "7K2M9QXA")
        XCTAssertEqual(InviteLinkParser.groupCode(from: URL(string: "inly://g/7k2m9qxa")!), "7K2M9QXA")
        XCTAssertNil(InviteLinkParser.groupCode(from: URL(string: "https://inly.chat/c/7K2M9QXA")!), "приглашение — не группа")
        XCTAssertNil(InviteLinkParser.groupCode(from: URL(string: "inly://c/7K2M9QXA")!), "приглашение — не группа")
        XCTAssertNil(InviteLinkParser.groupCode(from: URL(string: "https://example.com/g/7K2M9QXA")!), "чужой хост")
        XCTAssertNil(InviteLinkParser.code(from: URL(string: "https://inly.chat/g/7K2M9QXA")!), "группа — не приглашение")
    }
}
