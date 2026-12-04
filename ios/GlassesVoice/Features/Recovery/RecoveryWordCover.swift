//
//  RecoveryWordCover.swift
//  Inly · Резервная фраза · Слова на экране
//
//  Что делает: закрывает слова фразы заглушкой, пока идёт запись экрана (`UIScreen.capturedDidChangeNotification`)
//  или приложение не активно на экране (как заставка блокировки C-0047).
//  Зачем: 12 слов возвращают учётную запись — ни запись экрана, ни снимок в переключателе приложений не должны их
//  показать (C-0050, Ф4b).
//  Связи: RecoveryCreateScreen (на шагах «слова» и «проверка»), L10n.Recovery.createCover*. Аналог на Android —
//  FLAG_SECURE в RecoverySettingsScreen.kt.
//

import SwiftUI
import UIKit

/// Заглушка вместо слов фразы.
struct RecoveryWordCover: View {
    /// Слова сейчас на экране: без них заглушка не нужна.
    var isActive = true
    /// Фаза сцены: в фоне и в переключателе приложений слова скрыты.
    @Environment(\.scenePhase) private var scenePhase
    /// Идёт запись экрана или система снимает его.
    @State private var isCaptured = false

    /// Фон экрана, замок и подпись, пока слова нужно скрыть.
    var body: some View {
        ZStack {
            if isActive, isCaptured || scenePhase != .active {
                InlyColor.screenBackground.ignoresSafeArea()
                VStack(spacing: InlySpacing.l) {
                    Image(systemName: InlySymbol.lock)
                        .inlyFont(.heroDisplay)
                        .foregroundStyle(InlyColor.accent)
                    Text(isCaptured ? L10n.Recovery.createCoverCaptured : L10n.Recovery.createCoverInactive)
                        .inlyFont(.headline)
                        .multilineTextAlignment(.center)
                        .padding(.horizontal, InlySpacing.screen)
                }
            }
        }
        .onReceive(NotificationCenter.default.publisher(for: UIScreen.capturedDidChangeNotification)) { _ in
            isCaptured = Self.isScreenCaptured
        }
        .onAppear { isCaptured = Self.isScreenCaptured }
    }

    /// Записывается ли экран прямо сейчас.
    private static var isScreenCaptured: Bool {
        UIApplication.shared.connectedScenes
            .compactMap { $0 as? UIWindowScene }
            .first { $0.activationState == .foregroundActive }?
            .screen.isCaptured ?? false
    }
}

#if DEBUG
#Preview("Слова фразы скрыты") {
    ZStack {
        Text(verbatim: "abandon ability able about above absent").inlyPreviewCanvas()
        RecoveryWordCover(isActive: true)
    }
}
#endif
