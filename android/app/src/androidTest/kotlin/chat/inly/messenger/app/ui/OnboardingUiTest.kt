/*
 * OnboardingUiTest.kt
 * Inly Android · App · Тесты на устройстве · UI
 *
 * Что делает: на первом запуске со stub листает онбординг главной кнопкой до конца (четыре страницы: свои рядом,
 * без номера, переписка у вас, голос и видео).
 * Зачем: онбординг — четыре страницы, как у iOS; число страниц и кнопки закреплены тестом.
 * Связи: InlyRobot; OnboardingScreen, TestTags.ONBOARDING_NEXT/SKIP.
 */

package chat.inly.messenger.app.ui

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import chat.inly.messenger.core.contracts.LaunchOption
import chat.inly.messenger.core.contracts.TestTags
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Онбординг. */
@RunWith(AndroidJUnit4::class)
class OnboardingUiTest {
    /** Пульт. */
    private val robot = InlyRobot()

    /** Снимок экрана при падении. */
    @get:Rule
    val shot = FailureShot(robot)

    /** Главная кнопка нажимается четыре раза (три «Далее» и «Начать»), после чего открывается запрос уведомлений. */
    @Test
    fun hasFourPages() {
        // Когда: запуск как у новой установки и нажатия «Далее», пока кнопка есть.
        robot.launch(LaunchOption.FIRST_LAUNCH)
        // Сколько раз нажата главная кнопка.
        var taps = 0
        while (taps < MAX_TAPS && robot.await(By.res(TestTags.PUSH_CONSENT_ALLOW), PAGE_WAIT_MS) == null) {
            robot.retrying { checkNotNull(robot.await(By.res(TestTags.ONBOARDING_NEXT), PAGE_WAIT_MS)).click() }
            taps++
            robot.device.waitForIdle()
        }

        // Тогда: четыре нажатия — три перехода и закрывающее на последней странице (та же кнопка),
        // затем — запрос уведомлений.
        assertEquals(FOUR_PAGES, taps)
    }

    /** Константы теста. */
    private companion object {
        /** Страниц онбординга. */
        const val FOUR_PAGES = 4

        /** Предел нажатий. */
        const val MAX_TAPS = 10

        /** Ожидание кнопки на странице, мс. */
        const val PAGE_WAIT_MS = 1_500L
    }
}
