//
//  OnboardingViewModel.swift
//  Inly · Онбординг · ViewModel
//
//  Что делает: состояние онбординга — текущая страница, последняя ли она, подписи кнопок; команды «Далее/Начать»
//  и «Пропустить»; размер рисунка по высоте страницы.
//  Зачем: логика, которая раньше жила в OnboardingScreen (ADR-0009). Завершение запоминает OnboardingService; из
//  настроек инструкция открыта листом — его закрывает замыкание `onDone`.
//  Связи: OnboardingScreen (`@State`), OnboardingService, OnboardingPage, L10n, InlySize, InlyMotion;
//  тесты OnboardingViewModelTests.
//

import Observation
import SwiftUI

/// Состояние и команды онбординга.
@MainActor
@Observable
final class OnboardingViewModel {
    /// Страницы по порядку.
    let pages = OnboardingPage.allCases
    /// Номер текущей страницы (связан с листалкой).
    var index: Int

    /// Сервис онбординга (отметка «показан», флаг полноэкранного показа).
    @ObservationIgnored private let onboarding: OnboardingService
    /// Закрытие листа, когда инструкция открыта из настроек.
    @ObservationIgnored private let onDone: (() -> Void)?

    /// Модель без побочных эффектов; `initialPage` — страница, с которой начать (превью).
    init(onboarding: OnboardingService, initialPage: OnboardingPage = .people, onDone: (() -> Void)? = nil) {
        self.onboarding = onboarding
        self.onDone = onDone
        index = OnboardingPage.allCases.firstIndex(of: initialPage) ?? 0
    }

    /// Текущая страница — последняя.
    var isLast: Bool { index >= pages.count - 1 }

    /// Подпись главной кнопки: «Далее» или «Начать» на последней странице.
    var primaryTitle: String { isLast ? L10n.Onboarding.actionStart : L10n.Common.actionNext }

    /// Подпись кнопки «Пропустить».
    var skipTitle: String { L10n.Onboarding.actionSkip }

    /// «Далее»: следующая страница (с анимацией перелистывания) или завершение на последней.
    func next() {
        if isLast {
            finish(skipped: false)
        } else {
            withAnimation(InlyMotion.pageTurn) { index += 1 }
        }
    }

    /// «Пропустить»: запомнить и закрыть. При первом показе (`offersRestore`) сначала последняя страница:
    /// восстановление и перенос есть только там, позже к ним не вернуться (ERR-0383).
    func skip(offersRestore: Bool = false) {
        if offersRestore, !isLast {
            withAnimation(InlyMotion.pageTurn) { index = pages.count - 1 }
        } else {
            finish(skipped: true)
        }
    }

    /// Завершает онбординг с отметкой кнопки, которой воспользовались.
    private func finish(skipped: Bool) {
        onboarding.finish(skipped: skipped)
        onDone?()
    }

    /// Сторона рисунка: 300 pt, когда на странице есть место; меньше на коротких экранах (4.7") и при крупных
    /// размерах шрифта для доступности, где место нужно тексту (аудит 19.09).
    static func illustrationSide(pageHeight: CGFloat, isAccessibilitySize: Bool) -> CGFloat {
        // Верхний предел стороны рисунка.
        let cap = isAccessibilitySize ? InlySize.illustrationAccessibilityCap : InlySize.illustrationCanvas
        return min(cap, max(InlySize.illustrationMin, pageHeight * InlySize.illustrationHeightFactor))
    }
}
