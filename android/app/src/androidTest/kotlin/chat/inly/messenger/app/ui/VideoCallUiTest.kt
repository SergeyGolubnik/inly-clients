/*
 * VideoCallUiTest.kt
 * Inly Android · App · Тесты на устройстве · UI
 *
 * Что делает: на эмуляторе со stub звонит контакту Anna видеозвонком: лист набора с кнопкой «Видеозвонок» → экран
 * звонка с кнопкой «Видео», своей камерой в углу («Сменить камеру») и видео собеседника; «Видео» выключает и снова
 * включает свою камеру; завершение показывает «Звонок завершён».
 * Зачем: блок G паритета — видеозвонок, экран с видео и управление камерой проверяются без второго телефона,
 * камеры и боевого сервера (кадры камеры и собеседника — заглушки на настоящих экранах `SurfaceViewRenderer`).
 * Связи: InlyRobot; CallSetupScreen, CallScreen, StubVideoMedia, StubCallSignalTransport.
 */

package chat.inly.messenger.app.ui

import android.Manifest
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import chat.inly.messenger.core.R
import chat.inly.messenger.core.contracts.LaunchOption
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Видеозвонок контакту. */
@RunWith(AndroidJUnit4::class)
class VideoCallUiTest {
    /** Пульт. */
    private val robot = InlyRobot()

    /** Снимок экрана при падении. */
    @get:Rule
    val shot = FailureShot(robot)

    /** Микрофон и камера разрешены заранее: системные запросы не мешают пульту. */
    @get:Rule
    val permission: GrantPermissionRule =
        GrantPermissionRule.grant(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)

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

    /** «Видеозвонок» → видео собеседника и своя камера → «Видео» выключает и включает камеру → конец. */
    @Test
    fun videoCallShowsBothVideosAndCameraToggle() {
        // Когда: «Позвонить» в шапке чата, на листе набора — «Видеозвонок».
        robot.retrying { checkNotNull(robot.await(By.desc(robot.text(R.string.communication_chat_callLabel)))).click() }
        assertNotNull("Нет кнопки «Видеозвонок»", robot.await(robot.text(R.string.call_setup_videoCall)))
        robot.tap(robot.text(R.string.call_setup_videoCall))

        // Тогда: кнопка «Видео» на панели, своя камера с «Сменить камеру» и видео собеседника (две поверхности).
        assertNotNull("Нет кнопки «Видео»", robot.await(By.desc(robot.text(R.string.call_control_video)), CALL_WAIT_MS))
        // Кнопка «Сменить камеру» на своём превью.
        val flip = By.desc(robot.text(R.string.call_video_flipCamera))
        assertNotNull("Нет «Сменить камеру»", robot.await(flip, CALL_WAIT_MS))
        assertTrue(
            "Нет видео собеседника и своей камеры",
            robot.awaitTrue(CALL_WAIT_MS) { robot.device.findObjects(By.clazz(VIDEO_HOLDER)).size >= 2 },
        )

        // Когда: «Видео» выключает свою камеру.
        robot.retrying { checkNotNull(robot.await(By.desc(robot.text(R.string.call_control_video)))).click() }
        // Тогда: своей камеры в углу нет.
        assertTrue(
            "Своя камера осталась",
            robot.device.wait(Until.gone(By.desc(robot.text(R.string.call_video_flipCamera))), CALL_WAIT_MS),
        )

        // Когда: «Видео» снова включает камеру.
        robot.retrying { checkNotNull(robot.await(By.desc(robot.text(R.string.call_control_video)))).click() }
        assertNotNull("Камера не включилась", robot.await(flip, CALL_WAIT_MS))

        // Когда: завершаем звонок.
        robot.retrying { checkNotNull(robot.await(By.desc(robot.text(R.string.call_control_end)))).click() }
        // Тогда: экран итога.
        assertNotNull("Нет итога звонка", robot.await(robot.text(R.string.call_ended_title), CALL_WAIT_MS))
        assertNull(robot.device.findObject(By.desc(robot.text(R.string.call_video_flipCamera))))
    }

    /** Константы теста. */
    private companion object {
        /** Имя контакта stub. */
        const val CONTACT = "Anna"

        /** Контейнер видео: сам SurfaceView Compose в дерево экрана не отдаёт (ERR-0399). */
        const val VIDEO_HOLDER = "androidx.compose.ui.viewinterop.ViewFactoryHolder"

        /** Ожидание соединения и видео, мс. */
        const val CALL_WAIT_MS = 20_000L
    }
}
