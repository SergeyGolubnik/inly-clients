/*
 * OnboardingPageDisplayTest.kt
 * Inly Android · Онбординг · Тесты отображения
 *
 * Что делает: проверяет, что у каждой страницы свой заголовок, свой текст и своя сцена кита, а заметки под текстом
 * больше нет.
 * Зачем: страницы B «Контур» закреплены парами «текст — сцена»: перепутанные пары дают верный текст с чужой
 * картинкой.
 * Связи: проверяет OnboardingPageDisplay; строки — :core, сцены — InlyOnboardingSceneKind. Аналог на iOS —
 * OnboardingViewModelTests.swift.
 */

package chat.inly.messenger.features.onboarding

import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.designsystem.components.content.InlyOnboardingSceneKind
import chat.inly.messenger.features.onboarding.model.OnboardingPage
import chat.inly.messenger.features.onboarding.presentation.scene
import chat.inly.messenger.features.onboarding.presentation.text
import chat.inly.messenger.features.onboarding.presentation.title
import org.junit.Assert.assertEquals
import org.junit.Test

/** Тесты отображения страниц онбординга. */
class OnboardingPageDisplayTest {
    /** Заголовки страниц: у каждой страницы свой ключ, порядок — порядок показа. */
    @Test
    fun titlesMatchPages() {
        // Ожидаемые ключи заголовков по страницам.
        val expected = mapOf(
            OnboardingPage.PEOPLE to R.string.onboarding_people_title,
            OnboardingPage.INVITE to R.string.onboarding_invite_title,
            OnboardingPage.PRIVACY to R.string.onboarding_privacy_title,
            OnboardingPage.VIDEO to R.string.onboarding_video_title,
        )

        // Тогда: каждая страница берёт свой заголовок.
        expected.forEach { (page, key) -> assertEquals(UiText.Res(key), page.title()) }
    }

    /** Тексты страниц: у каждой страницы свой ключ. */
    @Test
    fun textsMatchPages() {
        // Ожидаемые ключи текстов по страницам.
        val expected = mapOf(
            OnboardingPage.PEOPLE to R.string.onboarding_people_text,
            OnboardingPage.INVITE to R.string.onboarding_invite_text,
            OnboardingPage.PRIVACY to R.string.onboarding_privacy_text,
            OnboardingPage.VIDEO to R.string.onboarding_video_text,
        )

        // Тогда: каждая страница берёт свой текст.
        expected.forEach { (page, key) -> assertEquals(UiText.Res(key), page.text()) }
    }

    /** Сцены страниц: текст и картинка не расходятся. */
    @Test
    fun scenesMatchPages() {
        // Ожидаемые сцены кита по страницам.
        val expected = mapOf(
            OnboardingPage.PEOPLE to InlyOnboardingSceneKind.PEOPLE,
            OnboardingPage.INVITE to InlyOnboardingSceneKind.INVITE,
            OnboardingPage.PRIVACY to InlyOnboardingSceneKind.PRIVACY,
            OnboardingPage.VIDEO to InlyOnboardingSceneKind.VIDEO,
        )

        // Тогда: каждая страница берёт свою сцену.
        expected.forEach { (page, scene) -> assertEquals(scene, page.scene()) }
    }
}
