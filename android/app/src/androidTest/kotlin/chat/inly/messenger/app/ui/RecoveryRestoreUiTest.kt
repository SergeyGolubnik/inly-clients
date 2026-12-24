/*
 * RecoveryRestoreUiTest.kt
 * Inly Android · UI-тесты · Восстановление по фразе
 *
 * Что делает: проверяет, что на экране восстановления одно поле и вся фраза остаётся в нём при наборе подряд.
 * Зачем: проверяющий Google застрял на прежней форме из 12 полей (ERR-0391, ERR-0394); одно поле заполняет и робот.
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
import org.junit.Assert.assertNotNull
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

    /** Первый запуск с экранной клавиатурой. */
    @Before
    fun setUp() {
        robot.device.executeShellCommand("settings put secure show_ime_with_hard_keyboard 1")
        robot.launch(LaunchOption.FIRST_LAUNCH)
    }

    /** Двенадцать слов подряд остаются в единственном поле; «Готово» проверяет фразу. */
    @Test
    fun wholePhraseGoesIntoOneField() {
        // Дано: форма восстановления с одним полем.
        robot.retrying { checkNotNull(robot.await(By.res(TestTags.ONBOARDING_SKIP))).click() }
        robot.tap(robot.text(R.string.onboarding_restore))
        checkNotNull(robot.device.wait(Until.findObject(By.clazz(FIELD)), WAIT_MS)).click()
        assertEquals(1, robot.device.findObjects(By.clazz(FIELD)).size)

        // Когда: фраза набрана подряд и нажато «Готово».
        robot.device.executeShellCommand("input text ${PHRASE.replace(" ", "%s")}")
        val text = { robot.retrying { robot.device.findObject(By.clazz(FIELD))?.text } }
        robot.awaitTrue { text() == PHRASE }
        assertEquals("ни одна буква не потерялась", PHRASE, text())
        robot.device.executeShellCommand("input keyevent KEYCODE_ENTER")

        // Тогда: неверная сумма названа — на сервер такая фраза не уходит.
        assertNotNull(robot.await(robot.text(R.string.recovery_restore_badChecksum)))
    }

    private companion object {
        /** Поле ввода в дереве UiAutomator. */
        const val FIELD = "android.widget.EditText"

        /** Ожидание формы, мс. */
        const val WAIT_MS = 5_000L

        /** Слова словаря с неверной контрольной суммой. */
        const val PHRASE = "abandon ability able about above absent absorb abstract absurd abuse access accident"
    }
}
