//
//  CallDefaultsTests.swift
//  Inly · Тесты «Общения»
//
//  Что делает: правило языка звонящего по умолчанию — последний выбор, иначе язык интерфейса.
//  Зачем: Ф10 (16.10) — лист набора и звонок голосом решают одинаково; правила вынесены из CallSetupViewModel;
//  перевода звонка и кошелька в Inly нет (ADR-025).
//  Связи: CallDefaults, CallSetupViewModelTests (лист на тех же правилах).
//

import XCTest
@testable import GlassesVoice

/// Правила звонка по умолчанию.
final class CallDefaultsTests: XCTestCase {
    /// Язык звонящего: последний выбор важнее интерфейса.
    func testLanguages() {
        XCTAssertEqual(CallDefaults.myLanguage(saved: nil, interface: "ru"), "ru")
        XCTAssertEqual(CallDefaults.myLanguage(saved: "de", interface: "ru"), "de")
    }
}
