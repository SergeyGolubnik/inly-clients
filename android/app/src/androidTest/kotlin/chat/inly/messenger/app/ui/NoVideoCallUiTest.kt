/*
 * NoVideoCallUiTest.kt
 * Inly Android · App · Тесты на устройстве · UI
 *
 * Что делает: на эмуляторе со stub «телефон без видео» (код приглашения `12121212`): лист набора вместо кнопки
 * «Видеозвонок» объясняет, что видео недоступно; обычный звонок идёт со звуком — кнопки «Видео» на экране звонка нет.
 * Зачем: блок G паритета — «видео недоступно» там, где его нет (по аналогии ADR-0026 iOS); звонок не должен ломаться.
 * Связи: InlyRobot; CallSetupScreen, CallScreen, StubVideoSwitch, StubCommunicationRoutes.
 */

package chat.inly.messenger.app.ui

import android.Manifest
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import androidx.test.uiautomator.By
import chat.inly.messenger.core.R
import chat.inly.messenger.core.contracts.LaunchOption
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Звонок на «телефоне без видео». */
@RunWith(AndroidJUnit4::class)
class NoVideoCallUiTest {
    /** Пульт. */
    private val robot = InlyRobot()

    /** Снимок экрана при падении. */
    @get:Rule
    val shot = FailureShot(robot)

    /** Микрофон разрешён заранее: системный запрос не мешает пульту. */
    @get:Rule
    val permission: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.RECORD_AUDIO)

    /** Запуск, контакт Anna по коду «без видео», вход в чат с ней. */
    @Before
    fun setUp() {
        robot.launch(LaunchOption.SKIP_ONBOARDING)
        robot.ensureContact(
            CONTACT,
            robot.text(R.string.chat_list_title),
            robot.text(R.string.incoming_contact_add),
            robot.text(R.string.contact_name_save),
            link = NO_VIDEO_LINK,
        )
        robot.retrying { checkNotNull(robot.awaitRow(CONTACT)).click() }
    }

    /** Лист набора объясняет «видео недоступно»; обычный звонок идёт, «Видео» на панели нет. */
    @Test
    fun setupExplainsAndAudioCallRunsWithoutVideoButton() {
        // Когда: «Позвонить» в шапке чата.
        robot.retrying { checkNotNull(robot.await(By.desc(robot.text(R.string.communication_chat_callLabel)))).click() }
        // Тогда: пояснение вместо кнопки «Видеозвонок».
        assertNotNull("Нет пояснения", robot.await(robot.text(R.string.call_video_unavailableAndroid)))
        assertNull(robot.find(robot.text(R.string.call_setup_videoCall)))
        // Когда: обычный звонок.
        robot.tap(robot.text(R.string.call_setup_call))
        // Тогда: звонок идёт, а кнопки «Видео» нет.
        // Кнопка «Завершить».
        val end = By.desc(robot.text(R.string.call_control_end))
        assertNotNull("Нет кнопки «Завершить»", robot.await(end, CALL_WAIT_MS))
        assertNull(robot.device.findObject(By.desc(robot.text(R.string.call_control_video))))
        robot.retrying { checkNotNull(robot.await(By.desc(robot.text(R.string.call_control_end)))).click() }
        assertNotNull("Нет итога звонка", robot.await(robot.text(R.string.call_ended_title), CALL_WAIT_MS))
    }

    /** Константы теста. */
    private companion object {
        /** Имя контакта stub. */
        const val CONTACT = "Anna"

        /** Ссылка-приглашение «телефона без видео» (код `12121212`). */
        const val NO_VIDEO_LINK = "inly://c/12121212"

        /** Ожидание соединения, мс. */
        const val CALL_WAIT_MS = 20_000L
    }
}
