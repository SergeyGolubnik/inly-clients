/*
 * OnboardingViewModelTest.kt
 * Inly Android · Онбординг · Тесты ViewModel
 *
 * Что делает: проверяет онбординг: перелистывание, подпись главной кнопки, завершение «Начать» и «Пропустить»,
 * разовое событие «закончен».
 * Зачем: онбординг видит каждый новый пользователь; завершение обязано запомниться, иначе он покажется снова.
 * Связи: проверяет OnboardingViewModel с FakeOnboardingService (testFixtures :services). Аналог на iOS —
 * OnboardingViewModelTests.swift.
 */

package chat.inly.messenger.features.onboarding

import app.cash.turbine.test
import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.features.onboarding.model.OnboardingPage
import chat.inly.messenger.services.testing.FakeOnboardingService
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Тесты ViewModel онбординга. */
class OnboardingViewModelTest {
    /** Сервис онбординга в памяти: первый запуск. */
    private val onboarding = FakeOnboardingService()

    /** Старт — с первой страницы, страниц столько же, сколько в модели, кнопка — «Далее». */
    @Test
    fun startsAtFirstPage() {
        // Когда: онбординг открыт.
        val state = OnboardingViewModel(onboarding).uiState.value

        // Тогда: первая страница из всех страниц модели, кнопка «Далее», события нет.
        assertEquals(0, state.index)
        assertEquals(OnboardingPage.entries.toList(), state.pages.toList())
        assertEquals(UiText.Res(R.string.common_action_next), state.primaryTitle)
        assertFalse(state.isLast)
        assertFalse(state.isFinished)
    }

    /** «Далее» листает по одной странице; на последней кнопка — «Начать», и она завершает онбординг. */
    @Test
    fun nextWalksThroughPagesAndFinishesOnLast() = runTest {
        // Дано: онбординг на первой странице.
        val viewModel = OnboardingViewModel(onboarding)
        viewModel.uiState.test {
            assertEquals(0, awaitItem().index)

            // Когда: «Далее» нажата на каждой странице, кроме последней.
            for (expected in 1..OnboardingPage.entries.lastIndex) {
                viewModel.onNextClick()
                assertEquals(expected, awaitItem().index)
            }

            // Тогда: на последней странице кнопка — «Начать», сервис ещё не тронут.
            assertTrue(viewModel.uiState.value.isLast)
            assertEquals(UiText.Res(R.string.onboarding_action_start), viewModel.uiState.value.primaryTitle)
            assertEquals(0, onboarding.finishCount)

            // Когда: нажата «Начать».
            viewModel.onNextClick()

            // Тогда: онбординг запомнен и экран получил событие «закончен».
            assertTrue(awaitItem().isFinished)
            assertEquals(1, onboarding.finishCount)
            assertEquals(false, onboarding.lastSkipped)
            assertFalse(onboarding.state.value.isPresented)
        }
    }

    /** «Пропустить» завершает онбординг с любой страницы; экран гасит событие. */
    @Test
    fun skipFinishesFromAnyPage() {
        // Дано: онбординг открыт на второй странице.
        val viewModel = OnboardingViewModel(onboarding, initialPage = OnboardingPage.INVITE)

        // Когда: нажата «Пропустить».
        viewModel.onSkipClick()

        // Тогда: онбординг запомнен как пропущенный, событие выставлено и гасится экраном.
        assertEquals(1, onboarding.finishCount)
        assertEquals(true, onboarding.lastSkipped)
        assertTrue(viewModel.uiState.value.isFinished)
        viewModel.onFinishHandled()
        assertFalse(viewModel.uiState.value.isFinished)
    }

    /** Первый показ: «Пропустить» не обходит восстановление и перенос, второе нажатие завершает (ERR-0383). */
    @Test
    fun skipStopsAtRestoreFirst() {
        val viewModel = OnboardingViewModel(onboarding)
        viewModel.onSkipClick(offersRestore = true)
        assertTrue(viewModel.uiState.value.isLast)
        assertEquals(0, onboarding.finishCount)
        viewModel.onSkipClick(offersRestore = true)
        assertEquals(1, onboarding.finishCount)
    }

    /** Онбординг: четыре страницы в порядке iOS — свои рядом, без номера, переписка у вас, голос и видео. */
    @Test
    fun hasFourPagesInOrder() {
        // Когда: открыт онбординг.
        val state = OnboardingViewModel(onboarding).uiState.value

        // Тогда: четыре страницы, начинается со «Свои — рядом», заканчивается «Голос и видео».
        assertEquals(
            listOf(
                OnboardingPage.PEOPLE,
                OnboardingPage.INVITE,
                OnboardingPage.PRIVACY,
                OnboardingPage.VIDEO,
            ),
            state.pages,
        )
        assertEquals(0, state.index)
    }

    /** Жест выставляет страницу; номер вне диапазона прижимается к краю. */
    @Test
    fun swipeSetsPageWithinBounds() {
        // Дано: онбординг на первой странице.
        val viewModel = OnboardingViewModel(onboarding)

        // Когда: листалка сообщила третью страницу, затем невозможные номера.
        viewModel.onPageChange(2)
        assertEquals(2, viewModel.uiState.value.index)
        viewModel.onPageChange(OnboardingPage.entries.size + 1)
        assertEquals(OnboardingPage.entries.lastIndex, viewModel.uiState.value.index)
        viewModel.onPageChange(-1)

        // Тогда: номер остался в пределах страниц.
        assertEquals(0, viewModel.uiState.value.index)
    }

    /** Начальная страница — та, что передана (открытие инструкции из настроек и превью). */
    @Test
    fun initialPageIsRespected() {
        // Когда: онбординг открыт с последней страницы.
        val state = OnboardingViewModel(onboarding, initialPage = OnboardingPage.VIDEO).uiState.value

        // Тогда: она текущая и последняя.
        assertEquals(OnboardingPage.entries.lastIndex, state.index)
        assertTrue(state.isLast)
    }
}
