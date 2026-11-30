/*
 * ListingShotsRun.kt
 * Inly Android · App · Тесты на устройстве · Снимки для Google Play
 *
 * Что делает: на эмуляторе со stub доводит приложение до нужного экрана (список «Чатов», лист набора звонка) и
 * сохраняет снимок в `/sdcard/Download/sova-shots/<shotName>.png`.
 * Зачем: кадры страницы Google Play снимает `scripts/play/screenshots.sh`: язык и тему задаёт он, а путь по
 * экранам — пульт `InlyRobot`, как в UI-тестах (координаты касаний не зависят от размера экрана эмулятора).
 * Связи: InlyRobot; имя класса не оканчивается на `UiTest`, поэтому `scripts/ui-tests.sh` его не гоняет; имя снимка
 * приходит аргументом `-e shotName`; stub-контакт Anna — как в CallUiTest. Экранов ассистента, разговора и
 * переводчика в Inly нет (ADR-025), поэтому кадров для них тоже нет.
 */

package chat.inly.messenger.app.ui

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import chat.inly.messenger.core.R
import chat.inly.messenger.core.contracts.LaunchOption
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Снимки экранов для карточки Google Play; каждый метод — один кадр в отдельном запуске процесса. */
@RunWith(AndroidJUnit4::class)
class ListingShotsRun {
    /** Пульт приложения. */
    private val robot = InlyRobot()

    /** Снимок при падении — для разбора. */
    @get:Rule
    val failureShot = FailureShot(robot)

    /** Список «Чатов»: контакт Anna. */
    @Test
    fun chats() {
        robot.launch(LaunchOption.SKIP_ONBOARDING)
        addAnna()
        robot.openTab(robot.text(R.string.chat_list_title))
        assertNotNull("Нет контакта", robot.awaitRow(CONTACT))
        capture()
    }

    /** Лист набора звонка: языки, «Переводить» (экран звонка в stub показывает служебные субтитры). */
    @Test
    fun callSetup() {
        robot.launch(LaunchOption.SKIP_ONBOARDING)
        addAnna()
        robot.retrying { checkNotNull(robot.awaitRow(CONTACT)).click() }
        robot.retrying { checkNotNull(robot.await(By.desc(robot.text(R.string.communication_chat_callLabel)))).click() }
        assertNotNull("Нет листа набора", robot.await(robot.text(R.string.call_setup_call)))
        capture()
    }

    /** Добавляет контакт Anna, если его ещё нет. */
    private fun addAnna() {
        robot.ensureContact(
            CONTACT,
            robot.text(R.string.chat_list_title),
            robot.text(R.string.incoming_contact_add),
            robot.text(R.string.contact_name_save),
        )
    }

    /** Ждёт покоя экрана и сохраняет снимок под именем из аргумента `shotName`. */
    private fun capture() {
        // Имя снимка из аргументов `am instrument -e shotName`.
        val name = checkNotNull(InstrumentationRegistry.getArguments().getString("shotName")) { "Нет -e shotName" }
        Thread.sleep(SETTLE_MS)
        robot.device.executeShellCommand("mkdir -p $SHOTS_DIR")
        robot.device.executeShellCommand("screencap -p $SHOTS_DIR/$name.png")
    }

    /** Константы снимков. */
    private companion object {
        /** Папка снимков на устройстве. */
        const val SHOTS_DIR = "/sdcard/Download/sova-shots"

        /** Контакт stub, которого создаёт любая ссылка-приглашение. */
        const val CONTACT = "Anna"

        /** Пауза перед снимком (анимации, подсветка), мс. */
        const val SETTLE_MS = 1_500L
    }
}
