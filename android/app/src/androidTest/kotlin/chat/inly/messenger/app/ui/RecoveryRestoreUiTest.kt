/*
 * RecoveryRestoreUiTest.kt
 * Inly Android · UI-тесты · Восстановление по фразе
 *
 * Что делает: набирает 12 слов подряд через пробел в форме восстановления и проверяет, что каждое попало в своё поле.
 * Зачем: проверяющий Google застрял на этой форме (ERR-0391): «Далее» уходило на подсказку или на экран под формой
 * (ERR-0394), а подъём поля над клавиатурой снимал фокус (ERR-0395).
 * Связи: InlyRobot; RecoveryRestoreScreen, InlyKeyboardDismiss.
 */

package chat.inly.messenger.app.ui

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import chat.inly.messenger.core.R
import chat.inly.messenger.core.contracts.LaunchOption
import chat.inly.messenger.core.contracts.TestTags
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Форма «Восстановить по фразе». */
@RunWith(AndroidJUnit4::class)
class RecoveryRestoreUiTest {
    /** Пульт. */
    private val robot = InlyRobot()

    /** Снимок экрана при падении. */
    @get:Rule
    val shot = FailureShot(robot)

    /** Первый запуск с экранной клавиатурой: она закрывает нижние поля. */
    @Before
    fun setUp() {
        robot.device.executeShellCommand("settings put secure show_ime_with_hard_keyboard 1")
        robot.launch(LaunchOption.FIRST_LAUNCH)
    }

    /** Двенадцать слов подряд: поля ниже экрана и под клавиатурой тоже заполняются. */
    @Test
    fun wordsTypedInARowFillEveryField() {
        // Дано: форма восстановления, курсор в первом поле.
        robot.retrying { checkNotNull(robot.await(By.res(TestTags.ONBOARDING_SKIP))).click() }
        robot.tap(robot.text(R.string.onboarding_restore))
        checkNotNull(robot.device.wait(Until.findObject(By.clazz(FIELD)), WAIT_MS)).click()

        // Когда: слова набраны через пробел.
        WORDS.forEach { robot.device.executeShellCommand("input text $it%s") }

        // Тогда: снизу вверх видны все слова по порядку, без склеек и потерь.
        val seen = linkedSetOf<String>()
        robot.scrollToTop()
        do {
            seen += fieldTexts()
        } while (robot.scrollPage(half = true))
        seen += fieldTexts()
        assertEquals(WORDS, seen.filter { it in WORDS })
    }

    /** Тексты полей на экране; узлы после прокрутки пересобираются, поэтому с повтором. */
    private fun fieldTexts(): List<String> = robot.retrying {
        robot.device.findObjects(By.clazz(FIELD)).mapNotNull { it.text }
    }

    private companion object {
        /** Поле ввода в дереве UiAutomator. */
        const val FIELD = "android.widget.EditText"

        /** Ожидание формы, мс. */
        const val WAIT_MS = 5_000L

        /** Разные слова словаря: повтор скрыл бы потерю. */
        val WORDS = listOf(
            "abandon", "ability", "able", "about", "above", "absent",
            "absorb", "abstract", "absurd", "abuse", "access", "accident",
        )
    }
}
