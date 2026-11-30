/*
 * CallUiTest.kt
 * Inly Android · App · Тесты на устройстве · UI
 *
 * Что делает: на эмуляторе со stub звонит контакту Anna из чата: лист набора → «Позвонить» → экран звонка,
 * «Без микрофона/Звук/Завершить»; завершение показывает «Звонок завершён».
 * Зачем: блок E паритета (звонок по реле) проверялся руками; здесь — путь без боевого сервера, микрофона и платных
 * токенов (реле и пуши — заглушки).
 * Связи: InlyRobot; CallSetupScreen, CallScreen, StubCallSignalTransport.
 */

package chat.inly.messenger.app.ui

import android.Manifest
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import androidx.test.uiautomator.By
import chat.inly.messenger.core.R
import chat.inly.messenger.core.contracts.LaunchOption
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Исходящий звонок. */
@RunWith(AndroidJUnit4::class)
class CallUiTest {
    /** Пульт. */
    private val robot = InlyRobot()

    /** Снимок экрана при падении. */
    @get:Rule
    val shot = FailureShot(robot)

    /** Микрофон разрешён заранее: системный запрос не мешает пульту. */
    @get:Rule
    val permission: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.RECORD_AUDIO)

    /** Запуск, контакт Anna, вход в чат с ней. */
    @Before
    fun setUp() {
        robot.launch(LaunchOption.SKIP_ONBOARDING)
        robot.ensureContact(
            CONTACT,
            robot.text(R.string.chat_list_title),
            robot.text(R.string.incoming_contact_add),
            robot.text(R.string.contact_name_save),
        )
        robot.retrying { checkNotNull(robot.awaitRow(CONTACT)).click() }
    }

    /** Звонок идёт, «Завершить» заканчивает его. */
    @Test
    fun outgoingCallRunsAndEnds() {
        // Когда: «Позвонить» в шапке чата, затем на листе набора.
        robot.retrying { checkNotNull(robot.await(By.desc(robot.text(R.string.communication_chat_callLabel)))).click() }
        robot.tap(robot.text(R.string.call_setup_call))

        // Тогда: экран звонка с кнопками.
        val end = By.desc(robot.text(R.string.call_control_end))
        assertNotNull("Нет кнопки «Завершить»", robot.await(end, CALL_WAIT_MS))

        // Когда: завершаем звонок.
        robot.retrying { checkNotNull(robot.await(By.desc(robot.text(R.string.call_control_end)))).click() }

        // Тогда: экран итога.
        assertNotNull("Нет итога звонка", robot.await(robot.text(R.string.call_ended_title), CALL_WAIT_MS))
    }

    /** Константы теста. */
    private companion object {
        /** Имя контакта stub. */
        const val CONTACT = "Anna"

        /** Ожидание соединения, мс. */
        const val CALL_WAIT_MS = 20_000L
    }
}
