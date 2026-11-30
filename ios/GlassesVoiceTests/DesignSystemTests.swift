//
//  DesignSystemTests.swift
//  Inly · Тесты · Кит «Sova»
//
//  Что делает: проверяет, что каждый фирменный цвет кита есть в DesignSystem.xcassets с ожидаемыми sRGB-компонентами
//  (и альфой), что токены `InlyColor` берут цвет из ассетов, что экран запуска красится цветом фона, и что каталог
//  `InlyKitGallery` рендерится.
//  Зачем: цвета перенесены из кода в ассеты (фаза 3) — экраны должны выглядеть попиксельно так же; опечатка в имени
//  набора или компоненте ловится тестом, а не глазами.
//  Связи: Shared/Resources/DesignSystem.xcassets, `InlyColor`, `InlyKitGallery`, Configuration/iOS/Info.plist.
//

import SwiftUI
import UIKit
import XCTest
@testable import GlassesVoice

/// Тесты кита «Sova».
@MainActor
final class DesignSystemTests: XCTestCase {
    /// Ожидаемый цвет ассета: имя набора, sRGB-компоненты и альфа (значения из кода до переноса, 24.09).
    private struct Expected {
        /// Имя цветового набора в ассетах.
        let name: String
        /// Красный 0…1.
        let red: CGFloat
        /// Зелёный 0…1.
        let green: CGFloat
        /// Синий 0…1.
        let blue: CGFloat
        /// Альфа 0…1.
        let alpha: CGFloat
        /// Токен кита, который должен давать этот цвет.
        let token: Color
    }

    /// Все цвета кита из ассетов.
    private let expected: [Expected] = [
        Expected(name: "BrandAccent", red: 0.475, green: 0.796, blue: 0.651, alpha: 1, token: InlyColor.accent),
        Expected(name: "ScreenBackground", red: 0.047, green: 0.078, blue: 0.067, alpha: 1, token: InlyColor.screenBackground),
        Expected(name: "OnAccent", red: 0.027, green: 0.137, blue: 0.102, alpha: 1, token: InlyColor.onAccent),
        Expected(name: "LanguageUser", red: 0.949, green: 0.541, blue: 0.439, alpha: 1, token: InlyColor.languageUser),
        Expected(name: "LanguageOther", red: 0.875, green: 0.690, blue: 0.251, alpha: 1, token: InlyColor.languageOther),
        Expected(name: "SurfaceCard", red: 0.075, green: 0.122, blue: 0.102, alpha: 1, token: InlyColor.surfaceCard),
        Expected(name: "SurfaceCardStroke", red: 0.141, green: 0.2, blue: 0.173, alpha: 1, token: InlyColor.surfaceCardStroke),
        Expected(name: "SurfaceCardCompact", red: 0.075, green: 0.122, blue: 0.102, alpha: 1, token: InlyColor.surfaceCardCompact),
        Expected(name: "ProgressTrack", red: 1, green: 1, blue: 1, alpha: 0.08, token: InlyColor.progressTrack),
        Expected(name: "LevelMeterInactive", red: 1, green: 1, blue: 1, alpha: 0.15, token: InlyColor.levelMeterInactive),
        Expected(name: "Wordmark", red: 0.91, green: 0.941, blue: 0.922, alpha: 1, token: InlyColor.wordmark),
        Expected(name: "SelectionStroke", red: 0.91, green: 0.941, blue: 0.922, alpha: 1, token: InlyColor.selectionStroke),
        Expected(name: "IllustrationDevice", red: 1, green: 1, blue: 1, alpha: 0.92, token: InlyColor.illustrationDevice),
    ]

    /// Допуск сравнения компонентов (ассет хранит три знака после запятой).
    private let accuracy: CGFloat = 0.0005

    /// sRGB-компоненты цвета (в тёмной теме — приложение только тёмное).
    private func components(_ color: UIColor) -> (CGFloat, CGFloat, CGFloat, CGFloat) {
        // Цвет, разрешённый для тёмной темы.
        let resolved = color.resolvedColor(with: UITraitCollection(userInterfaceStyle: .dark))
        var red: CGFloat = 0, green: CGFloat = 0, blue: CGFloat = 0, alpha: CGFloat = 0
        resolved.getRed(&red, green: &green, blue: &blue, alpha: &alpha)
        return (red, green, blue, alpha)
    }

    /// Каждый набор есть в ассетах приложения и совпадает с прежними значениями из кода.
    func testEveryKitColorIsInAssetsWithExpectedComponents() throws {
        for item in expected {
            let color = try XCTUnwrap(UIColor(named: item.name, in: .main, compatibleWith: nil), "нет набора \(item.name)")
            let (red, green, blue, alpha) = components(color)
            XCTAssertEqual(red, item.red, accuracy: accuracy, "\(item.name).red")
            XCTAssertEqual(green, item.green, accuracy: accuracy, "\(item.name).green")
            XCTAssertEqual(blue, item.blue, accuracy: accuracy, "\(item.name).blue")
            XCTAssertEqual(alpha, item.alpha, accuracy: accuracy, "\(item.name).alpha")
        }
    }

    /// Токен `InlyColor` даёт ровно цвет своего набора (а не заглушку при опечатке).
    func testTokensResolveToTheirAssets() throws {
        for item in expected {
            let asset = try XCTUnwrap(UIColor(named: item.name, in: .main, compatibleWith: nil))
            let (ar, ag, ab, aa) = components(asset)
            let (tr, tg, tb, ta) = components(UIColor(item.token))
            XCTAssertEqual(tr, ar, accuracy: accuracy, "\(item.name): токен ≠ ассет (red)")
            XCTAssertEqual(tg, ag, accuracy: accuracy, "\(item.name): токен ≠ ассет (green)")
            XCTAssertEqual(tb, ab, accuracy: accuracy, "\(item.name): токен ≠ ассет (blue)")
            XCTAssertEqual(ta, aa, accuracy: accuracy, "\(item.name): токен ≠ ассет (alpha)")
        }
    }

    /// Знак Inly: растр для CallKit получается (не пустой) и набор есть в бандле — экран запуска берёт его по имени.
    func testInlyMarkRasterAndLaunchAsset() throws {
        let mark = try XCTUnwrap(InlyMark.image(side: 40), "знак Inly не отрисовался")
        XCTAssertEqual(mark.size.width, 40)
        let data = try XCTUnwrap(mark.pngData())
        XCTAssertGreaterThan(data.count, 100, "пустой растр значка звонка")
        let launch = try XCTUnwrap(Bundle.main.object(forInfoDictionaryKey: "UILaunchScreen") as? [String: Any])
        XCTAssertEqual(launch["UIImageName"] as? String, "InlyMark")
        XCTAssertNotNil(UIImage(named: "InlyMark"), "нет набора InlyMark в DesignSystem.xcassets")
    }

    /// Экран запуска — цвет фона из ассетов; тема — как в системе (ADR-0036, 16.10): ключа `UIUserInterfaceStyle` нет,
    /// у фона светлый и тёмный варианты (без вспышки чужого цвета при запуске).
    func testLaunchScreenUsesScreenBackground() throws {
        let launch = try XCTUnwrap(Bundle.main.object(forInfoDictionaryKey: "UILaunchScreen") as? [String: Any])
        XCTAssertEqual(launch["UIColorName"] as? String, "ScreenBackground")
        XCTAssertNil(Bundle.main.object(forInfoDictionaryKey: "UIUserInterfaceStyle"))
        let background = try XCTUnwrap(UIColor(named: "ScreenBackground", in: .main, compatibleWith: nil))
        // Фон в светлой и в тёмной теме.
        let light = background.resolvedColor(with: UITraitCollection(userInterfaceStyle: .light))
        let dark = background.resolvedColor(with: UITraitCollection(userInterfaceStyle: .dark))
        XCTAssertNotEqual(light, dark)
    }

    /// Фиксированные кегли при стандартном размере текста равны прежним значениям из кода.
    func testFixedTextStylesKeepCurrentSizes() {
        XCTAssertEqual(InlyTextStyle.heroDisplay.baseSize, 42)
        XCTAssertEqual(InlyTextStyle.amountDisplay.baseSize, 34)
        XCTAssertEqual(InlyTextStyle.pageTitle.baseSize, 28)
        XCTAssertEqual(InlyTextStyle.phaseSymbol.baseSize, 34)
        XCTAssertNil(InlyTextStyle.headline.baseSize)
    }

    /// Каталог кита рендерится без падения и не пустой.
    func testGalleryRenders() throws {
        let renderer = ImageRenderer(content: InlyKitGallery(scrollable: false).frame(width: 390))
        renderer.scale = 1
        let image = try XCTUnwrap(renderer.uiImage, "каталог не отрисовался")
        XCTAssertGreaterThan(image.size.width, 0)
        XCTAssertGreaterThan(image.size.height, 1000, "каталог подозрительно короткий")
    }
}
