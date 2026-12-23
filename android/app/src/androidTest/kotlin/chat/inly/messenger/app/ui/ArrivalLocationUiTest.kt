/*
 * ArrivalLocationUiTest.kt
 * Inly Android · UI-тесты
 *
 * Что делает: в чате с контактом-заглушкой отправляет отметку и точку, запускает и останавливает трансляцию (F36, F37).
 * Зачем: проверяет весь путь на экране и снимает карточки, лист и карту.
 * Связи: InlyRobot; точку даёт `adb emu geo fix`, язык, тему и размер шрифта меняет запускающий.
 */

package chat.inly.messenger.app.ui

import android.Manifest
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import chat.inly.messenger.app.InlyApplication
import chat.inly.messenger.core.R
import chat.inly.messenger.core.contracts.LaunchOption
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Отметки и геопозиция. */
@RunWith(AndroidJUnit4::class)
class ArrivalLocationUiTest {
    /** Пульт приложения. */
    private val robot = InlyRobot()

    /** Сохранить экран при сбое. */
    @get:Rule
    val failure = FailureShot(robot)

    /** Разрешения получены заранее. */
    @get:Rule
    val permission: GrantPermissionRule = GrantPermissionRule.grant(
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION,
        Manifest.permission.POST_NOTIFICATIONS,
    )

    /** Отметка в два касания, точка, трансляция, карта и остановка. */
    @Test
    fun cardsAndSharing() {
        robot.launch(LaunchOption.SKIP_ONBOARDING, LaunchOption.STUB_CONTACT)
        robot.openTab(robot.text(R.string.chat_list_title))
        val services = (robot.context.applicationContext as InlyApplication).container.services
        assertTrue(robot.awaitTrue { services.communication.state.value.contacts.size == 1 })
        services.communicationPrefs.setLabel(services.communication.state.value.contacts.single().id, NAME)
        // Строка без сообщений читается одним именем; первый запуск рисует её не сразу.
        assertNotNull(robot.await(By.descStartsWith(NAME), LOCATION_MS))
        tap(By.descStartsWith(NAME))

        tap(By.desc(robot.text(R.string.chat_menu_more)))
        tap(R.string.chat_arrival_home)
        assertNotNull(robot.await(robot.text(R.string.chat_arrival_hint)))
        robot.shot("cards-1-phrases")
        tap(R.string.chat_arrival_home)
        settle("cards-2-arrival")

        openSheet()
        assertNotNull(robot.await(robot.text(R.string.chat_location_send), LOCATION_MS))
        settle("cards-3-sheet")
        tap(R.string.chat_location_send)
        settle("cards-4-point")

        openSheet()
        assertNotNull(robot.await(robot.text(R.string.chat_location_send), LOCATION_MS))
        tap(R.string.chat_location_start, robot.text(R.string.chat_location_minutes15))
        assertNotNull(robot.await(robot.text(R.string.chat_location_stop)))
        settle("cards-5-live")
        staysAliveInBackground()
        tap(R.string.chat_location_show)
        assertNotNull(robot.await(robot.text(R.string.chat_location_openMaps)))
        settle("cards-6-map")
        robot.device.pressBack()
        tap(R.string.chat_location_stop)
        assertTrue(robot.awaitTrue { robot.find(robot.text(R.string.chat_location_ended)) != null })
        settle("cards-7-ended")
    }

    /** Приложение свёрнуто: передачу держит видимая служба с типом location, без фонового разрешения. */
    private fun staysAliveInBackground() {
        val name = robot.context.packageName
        robot.device.pressHome()
        Thread.sleep(SETTLE_MS)
        val services = robot.device.executeShellCommand("dumpsys activity services $name")
        assertTrue(services.lines().any { "isForeground=true" in it && "types=00000008" in it })
        robot.device.executeShellCommand("am start -n $name/$name.app.MainActivity")
        assertNotNull(robot.await(robot.text(R.string.chat_location_stop)))
    }

    /** Скрепка → «Геопозиция». */
    private fun openSheet() {
        tap(By.desc(robot.text(R.string.chat_attach_menu)))
        tap(R.string.chat_location_title)
    }

    /** Плитки карты и анимации успевают закончиться. */
    private fun settle(name: String) {
        Thread.sleep(SETTLE_MS)
        robot.shot(name)
    }

    /** Кнопка с текстом ресурса; ниже сгиба — прокрутить. */
    private fun tap(id: Int, vararg args: Any) = tap(robot.textSelector(robot.text(id, *args)))

    /** Нажатие по [selector]. */
    private fun tap(selector: BySelector) {
        robot.retrying {
            checkNotNull(robot.await(selector) ?: robot.scrollTo(selector)) { "Нет элемента $selector" }.click()
        }
        robot.device.waitForIdle()
    }

    /** Параметры проверки. */
    private companion object {
        /** Имя контакта-заглушки. */
        const val NAME = "Anna"

        /** Поиск точки, мс. */
        const val LOCATION_MS = 20_000L

        /** Пауза перед снимком, мс. */
        const val SETTLE_MS = 2_500L
    }
}
