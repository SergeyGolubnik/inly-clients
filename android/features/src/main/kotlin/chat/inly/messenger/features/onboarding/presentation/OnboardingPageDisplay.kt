/*
 * OnboardingPageDisplay.kt
 * Inly Android · Онбординг · Отображение
 *
 * Что делает: даёт каждой странице онбординга заголовок, текст и сцену иллюстрации кита.
 * Зачем: страница не выбирает тексты и рисунки сама (.tech/conventions.md §2); в рисунках текста нет — одна сцена
 * на все языки; заметки под текстом больше нет (B «Контур»).
 * Связи: OnboardingPage, OnboardingPageView; строки — :core, сцены — InlyOnboardingSceneKind.
 */

package chat.inly.messenger.features.onboarding.presentation

import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.designsystem.components.content.InlyOnboardingSceneKind
import chat.inly.messenger.features.onboarding.model.OnboardingPage

/** Заголовок страницы. */
internal fun OnboardingPage.title(): UiText = UiText.Res(
    when (this) {
        OnboardingPage.PEOPLE -> R.string.onboarding_people_title
        OnboardingPage.INVITE -> R.string.onboarding_invite_title
        OnboardingPage.PRIVACY -> R.string.onboarding_privacy_title
        OnboardingPage.VIDEO -> R.string.onboarding_video_title
    },
)

/** Текст страницы. */
internal fun OnboardingPage.text(): UiText = UiText.Res(
    when (this) {
        OnboardingPage.PEOPLE -> R.string.onboarding_people_text
        OnboardingPage.INVITE -> R.string.onboarding_invite_text
        OnboardingPage.PRIVACY -> R.string.onboarding_privacy_text
        OnboardingPage.VIDEO -> R.string.onboarding_video_text
    },
)

/** Сцена иллюстрации кита для страницы. */
internal fun OnboardingPage.scene(): InlyOnboardingSceneKind = when (this) {
    OnboardingPage.PEOPLE -> InlyOnboardingSceneKind.PEOPLE
    OnboardingPage.INVITE -> InlyOnboardingSceneKind.INVITE
    OnboardingPage.PRIVACY -> InlyOnboardingSceneKind.PRIVACY
    OnboardingPage.VIDEO -> InlyOnboardingSceneKind.VIDEO
}
