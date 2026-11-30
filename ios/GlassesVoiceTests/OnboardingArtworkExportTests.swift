//
//  OnboardingArtworkExportTests.swift
//  Inly · Генератор креативов (онбординг)
//
//  Что делает: рендерит четыре сцены онбординга кита (InlyOnboardingScene, поле 300 × 300 pt) в векторные PDF через
//  ImageRenderer и пишет их в Shared/Resources/DesignSystem.xcassets/Onboarding/Onboarding<Сцена>.imageset/ вместе
//  с Contents.json (preserves-vector-representation): `<Сцена>.pdf` — светлая тема «Контура», `<Сцена>-Dark.pdf` —
//  тёмная. Фигуры сцены берут цвета токенов из ассетов, у которых две темы; один PDF на обе темы дал бы бледные
//  фигуры на фоне своей темы (PDF не перекрашивается).
//  Зачем: требование владельца «все креативы — в Assets.xcassets» (24.09); код сцены — единственный источник
//  рисунка. Экран пока рисует кодовые сцены: картинка из PDF отличается от них сглаживанием краёв на 0,08–0,25 %
//  пикселей экрана (порог обхода 0,05 %, фаза 4.1) — переход решает владелец. Запускается только вручную, с переменной
//  окружения SOVA_EXPORT_ARTWORK=1 (`TEST_RUNNER_SOVA_EXPORT_ARTWORK=1 xcodebuild test … -only-testing:
//  GlassesVoiceTests/OnboardingArtworkExportTests`); в обычном прогоне пропускается.
//  Связи: InlyOnboardingScene, InlySize.illustrationCanvas, DesignSystem.xcassets, OnboardingPage+Display.
//

#if DEBUG
import SwiftUI
import XCTest
@testable import GlassesVoice

/// Экспорт сцен онбординга в векторные PDF ассетов.
@MainActor
final class OnboardingArtworkExportTests: XCTestCase {
    /// Переменная окружения, включающая экспорт.
    private static let switchName = "SOVA_EXPORT_ARTWORK"

    /// Имя картинки сцены в ассетах (`OnboardingPeople` → `ImageResource.onboardingPeople`).
    static func assetName(_ scene: InlyOnboardingScene.Scene) -> String {
        // Имя case сцены.
        let raw = String(describing: scene)
        return "Onboarding" + raw.prefix(1).uppercased() + raw.dropFirst()
    }

    /// Рендерит все сцены в PDF и пишет imageset-ы.
    func testExportOnboardingArtwork() throws {
        try XCTSkipUnless(ProcessInfo.processInfo.environment[Self.switchName] == "1",
                          "artwork export runs only with \(Self.switchName)=1")
        // Корень репозитория (папка над GlassesVoiceTests).
        let root = URL(fileURLWithPath: #filePath).deletingLastPathComponent().deletingLastPathComponent()
        // Папка сцен онбординга в каталоге кита.
        let folder = root.appending(path: "Shared/Resources/DesignSystem.xcassets/Onboarding")
        try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
        try Self.write(json: #"{"info":{"author":"xcode","version":1},"properties":{"provides-namespace":false}}"#,
                       to: folder.appending(path: "Contents.json"))
        for scene in InlyOnboardingScene.Scene.allCases {
            // Имя картинки.
            let name = Self.assetName(scene)
            // Папка imageset.
            let imageset = folder.appending(path: "\(name).imageset")
            try FileManager.default.createDirectory(at: imageset, withIntermediateDirectories: true)
            try Self.renderPDF(scene, scheme: .light, to: imageset.appending(path: "\(name).pdf"))
            try Self.renderPDF(scene, scheme: .dark, to: imageset.appending(path: "\(name)-Dark.pdf"))
            try Self.write(json: """
            {"images":[{"filename":"\(name).pdf","idiom":"universal"},\
            {"appearances":[{"appearance":"luminosity","value":"dark"}],"filename":"\(name)-Dark.pdf","idiom":"universal"}],\
            "info":{"author":"xcode","version":1},\
            "properties":{"preserves-vector-representation":true}}
            """, to: imageset.appending(path: "Contents.json"))
        }
    }

    /// Рендерит сцену в одностраничный PDF размером поля рисунка в теме `scheme`.
    private static func renderPDF(_ scene: InlyOnboardingScene.Scene, scheme: ColorScheme, to url: URL) throws {
        // Сторона поля рисунка.
        let side = InlySize.illustrationCanvas
        // Сцена (цвет свечения берётся из неё).
        let artwork = InlyOnboardingScene(scene: scene)
        // Рендерер сцены без свечения в заданной теме.
        let renderer = ImageRenderer(content: InlyOnboardingScene(scene: scene, showsGlow: false)
            .frame(width: side, height: side)
            .environment(\.colorScheme, scheme))
        renderer.proposedSize = ProposedViewSize(width: side, height: side)
        // Удалось ли открыть PDF.
        var written = false
        renderer.render { size, draw in
            // Страница PDF.
            var box = CGRect(origin: .zero, size: size)
            guard let context = CGContext(url as CFURL, mediaBox: &box, nil) else { return }
            context.beginPDFPage(nil)
            drawGlow(glowColor(artwork.glow, scheme: scheme), in: context, size: size)
            draw(context)
            context.endPDFPage()
            context.closePDF()
            written = true
        }
        XCTAssertTrue(written, "PDF not written: \(url.path)")
    }

    /// Цвет свечения в sRGB без прозрачности (компоненты цвета из ассета в теме `scheme`).
    private static func glowColor(_ color: Color, scheme: ColorScheme) -> CGColor {
        // Окружение с темой рендера: у токенов кита разные варианты на светлую и тёмную тему.
        var environment = EnvironmentValues()
        environment.colorScheme = scheme
        // Цвет, разрешённый в этом окружении.
        let resolved = color.resolve(in: environment)
        return CGColor(srgbRed: CGFloat(resolved.red), green: CGFloat(resolved.green), blue: CGFloat(resolved.blue),
                       alpha: 1)
    }

    /// Число колец, которыми собрано свечение (шаг 4 pt): при более мелком шаге прибавка каждого круга меньше
    /// половины уровня 8-битного цвета и теряется при наложении (растр PDF в приложении — 8 бит на канал).
    private static let glowSteps = 35

    /// Радиальное свечение как в сцене: цвет от прозрачности `glowCenter` (внутри `glowRadii.start`) к `glowEdge`
    /// (на `glowRadii.end`). Градиент с прозрачностью PDF от Core Graphics хранит непрозрачным, поэтому свечение —
    /// стопка вложенных кругов постоянной прозрачности от внешнего к внутреннему: прозрачность каждого подобрана
    /// так, чтобы наложение дало линейный спад, как у RadialGradient (у вложенных кругов нет швов между кольцами).
    private static func drawGlow(_ color: CGColor, in context: CGContext, size: CGSize) {
        // Центр поля.
        let center = CGPoint(x: size.width / 2, y: size.height / 2)
        // Радиусы начала и края свечения.
        let inner = InlyOnboardingScene.glowRadii.start, outer = InlyOnboardingScene.glowRadii.end
        // Шаг радиуса.
        let step = (outer - inner) / CGFloat(glowSteps)
        // Итоговая прозрачность под предыдущими (внешними) кругами.
        var covered: CGFloat = 0
        context.saveGState()
        for index in 0...glowSteps {
            // Радиус круга (от края к центру).
            let radius = outer - step * CGFloat(index)
            // Середина кольца между этим кругом и следующим (последний круг — сплошная середина).
            let middle = index == glowSteps ? inner : radius - step / 2
            // Нужная итоговая прозрачность в этом кольце.
            let target = CGFloat(InlyOpacity.glowCenter)
                + CGFloat(InlyOpacity.glowEdge - InlyOpacity.glowCenter) * (middle - inner) / (outer - inner)
            // Прозрачность круга, дающая `target` поверх уже наложенных.
            let alpha = covered >= 1 ? 0 : max(0, 1 - (1 - target) / (1 - covered))
            covered = target
            guard alpha > 0 else { continue }
            context.setFillColor(color.copy(alpha: alpha) ?? color)
            context.fillEllipse(in: CGRect(x: center.x - radius, y: center.y - radius,
                                           width: radius * 2, height: radius * 2))
        }
        context.restoreGState()
    }

    /// Пишет JSON каталога ассетов.
    private static func write(json: String, to url: URL) throws {
        try Data(json.utf8).write(to: url)
    }
}
#endif
