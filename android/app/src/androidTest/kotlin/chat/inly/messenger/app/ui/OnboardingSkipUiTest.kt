/*
 * OnboardingSkipUiTest.kt
 * Inly Android · App · Тесты на устройстве · UI
 *
 * Что делает: на первом запуске со stub нажимает «Пропустить» на первой странице онбординга.
 * Зачем: отдельный класс — онбординг запоминается в процессе, а флаги запуска читаются раз на процесс
 * (см. InlyRobot.launch): второй тест в том же классе уже не увидел бы онбординг.
 * Связи: InlyRobot; OnboardingScreen, TestTags.ONBOARDING_SKIP.
 */

package chat.inly.messenger.app.ui

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import chat.inly.messenger.core.R
import chat.inly.messenger.core.contracts.LaunchOption
import chat.inly.messenger.core.contracts.TestTags
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Онбординг: пропуск. */
@RunWith(AndroidJUnit4::class)
class OnboardingSkipUiTest {
    /** Пульт. */
    private val robot = InlyRobot()

    /** Снимок экрана при падении. */
    @get:Rule
    val shot = FailureShot(robot)

    /** Первое «Пропустить» ведёт к восстановлению и переносу (ERR-0383), второе закрывает онбординг. */
    @Test
    fun skipClosesOnboarding() {
        // Когда: «Пропустить» на первой странице.
        robot.launch(LaunchOption.FIRST_LAUNCH)
        // «Пропустить» первой страницы; сразу после запуска дерево экрана ещё меняется.
        robot.retrying {
            checkNotNull(robot.await(By.res(TestTags.ONBOARDING_SKIP))) { "Нет «Пропустить»" }.click()
        }
        assertNotNull(robot.await(robot.textSelector(robot.text(R.string.onboarding_restore))))
        robot.retrying {
            checkNotNull(robot.await(By.res(TestTags.ONBOARDING_SKIP))) { "Нет «Пропустить»" }.click()
        }

        // Тогда: онбординга нет — дальше согласие или вкладки; кнопки «Пропустить» на экране нет.
        robot.device.waitForIdle()
        assertNotNull(robot.await(By.pkg(robot.context.packageName)))
        assertTrue("«Пропустить» исчезло", robot.awaitGone(robot.text(R.string.onboarding_action_skip)))
    }
}
