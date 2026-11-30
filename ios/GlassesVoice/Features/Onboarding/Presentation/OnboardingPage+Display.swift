//
//  OnboardingPage+Display.swift
//  Inly · Онбординг · Отображение
//
//  Что делает: заголовок, текст (через L10n) и сцена иллюстрации кита для каждой страницы онбординга.
//  Зачем: вью страницы не выбирает тексты и рисунки сама (ADR-0009); в картинках текста нет — один рисунок на все
//  языки. Заметки на последней странице больше нет (C-0025: без баланса).
//  Связи: OnboardingPage, OnboardingPageView, L10n, InlyOnboardingScene.
//

import Foundation

/// Тексты и рисунок страницы онбординга.
extension OnboardingPage {
    /// Заголовок страницы.
    var title: String {
        switch self {
        case .people: return L10n.Onboarding.peopleTitle
        case .invite: return L10n.Onboarding.inviteTitle
        case .privacy: return L10n.Onboarding.privacyTitle
        case .video: return L10n.Onboarding.videoTitle
        }
    }

    /// Текст страницы.
    var text: String {
        switch self {
        case .people: return L10n.Onboarding.peopleText
        case .invite: return L10n.Onboarding.inviteText
        case .privacy: return L10n.Onboarding.privacyText
        case .video: return L10n.Onboarding.videoText
        }
    }

    /// Сцена иллюстрации кита для страницы.
    var scene: InlyOnboardingScene.Scene {
        switch self {
        case .people: return .people
        case .invite: return .invite
        case .privacy: return .privacy
        case .video: return .video
        }
    }
}
