//
//  CallIncomingPushTests.swift
//  Inly · Тесты звонков
//
//  Что делает: тело VoIP-пуша входящего (backend/lib/call-push.mjs) — звонок, мусор; правило CallKit: флаг сборки,
//  ответ сервера, Китай.
//  Зачем: план «Общение», фаза 5: пуш без имён — имя из своей метки; CallKit выключается без правки кода (вопрос 16).
//  Связи: CallIncomingPush, CallKitPolicy, StorageKeys.
//

import XCTest
@testable import GlassesVoice

/// Тесты пуша входящего и правила CallKit.
@MainActor
final class CallIncomingPushTests: XCTestCase {
    /// Тело пуша сервера разбирается; id — в нижнем регистре и он же UUID системы.
    func testParsesTheServerPayload() throws {
        let push = try XCTUnwrap(CallIncomingPush.parse(["aps": [:], "inly": ["kind": "call", "call_id": "AAAAAAAA-BBBB-4CCC-8DDD-EEEEEEEEEEEE",
                                                                        "contact_id": "c1", "caller": "contact", "lang": "ru"]]))
        XCTAssertEqual(push, CallIncomingPush(callID: "aaaaaaaa-bbbb-4ccc-8ddd-eeeeeeeeeeee", contactID: "c1"))
        XCTAssertEqual(push.uuid, UUID(uuidString: "AAAAAAAA-BBBB-4CCC-8DDD-EEEEEEEEEEEE"))
    }

    /// Не звонок, нет id, id не UUID — не звонок.
    func testRejectsForeignPayloads() {
        XCTAssertNil(CallIncomingPush.parse(["inly": ["kind": "message", "call_id": "aaaaaaaa-bbbb-4ccc-8ddd-eeeeeeeeeeee"]]))
        XCTAssertNil(CallIncomingPush.parse(["inly": ["kind": "call"]]))
        XCTAssertNil(CallIncomingPush.parse(["inly": ["kind": "call", "call_id": "../etc"]]))
        XCTAssertNil(CallIncomingPush.parse(["aps": [:]]))
    }

    /// CallKit: сборка с флагом (тесты собираются с ним), сервер разрешил, магазин не китайский.
    func testPolicyNeedsTheServerAndNotChina() throws {
        // Имя набора UserDefaults теста.
        let suiteName = "CallIncomingPushTests.\(UUID().uuidString)"
        // Набор UserDefaults теста.
        let defaults = try XCTUnwrap(UserDefaults(suiteName: suiteName))
        addTeardownBlock { defaults.removePersistentDomain(forName: suiteName) }
        let policy = CallKitPolicy(defaults: defaults)
        XCTAssertTrue(CallKitPolicy.isBuilt, "Features.xcconfig: CALLKIT_ENABLED = YES")
        XCTAssertFalse(policy.isEnabled, "до ответа сервера — без CallKit")
        XCTAssertTrue(policy.acceptsVoIP)
        policy.remember(serverAllows: true)
        XCTAssertTrue(policy.isEnabled)
        policy.remember(storefront: "CHN")
        XCTAssertFalse(policy.isEnabled)
        XCTAssertFalse(policy.acceptsVoIP, "в Китае и VoIP-пуши не принимаются")
        policy.remember(storefront: "DEU")
        XCTAssertTrue(policy.isEnabled)
    }
}
