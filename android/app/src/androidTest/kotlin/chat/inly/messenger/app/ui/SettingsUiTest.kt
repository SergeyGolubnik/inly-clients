/*
 * SettingsUiTest.kt
 * Inly Android · App · Тесты на устройстве · UI
 *
 * Что делает: проверяет порядок разделов «Настроек»: Профиль → Звонки → Сообщения → Контакты → … →
 * Конфиденциальность → Мои данные; открывает подэкран «Данные и хранилище».
 * Зачем: паритет с iOS — разделы «Профиль/Звонки/Сообщения/Контакты» идут первыми (баланса и ассистента в Inly
 * нет, ADR-025); порядок сломать легко (разделы собираются в SettingsContent), а экран его не подпирает ничем.
 * Связи: InlyRobot; SettingsContent, SettingsCommunicationSection.
 */

package chat.inly.messenger.app.ui

import android.graphics.Point
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import chat.inly.messenger.core.R
import chat.inly.messenger.core.contracts.LaunchOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Экран «Настройки». */
@RunWith(AndroidJUnit4::class)
class SettingsUiTest {
    /** Пульт. */
    private val robot = InlyRobot()

    /** Снимок экрана при падении. */
    @get:Rule
    val shot = FailureShot(robot)

    /** Запуск и вкладка «Настройки» — сами, без опоры на стартовую. */
    @Before
    fun setUp() {
        robot.launch(LaunchOption.SKIP_ONBOARDING)
        robot.openTab(robot.text(R.string.common_screen_settings))
    }

    /** Заголовки разделов идут сверху вниз в порядке iOS. */
    @Test
    fun sectionsGoInIosOrder() {
        // Дано: ожидаемый порядок заголовков разделов (подписи из ресурсов).
        val expected = listOf(
            robot.text(R.string.settings_profile_header),
            robot.text(R.string.settings_notifications_header),
            robot.text(R.string.settings_calls_header),
            robot.text(R.string.settings_messages_header),
            robot.text(R.string.communication_section_contacts),
            robot.text(R.string.settings_appearance_header),
            robot.text(R.string.settings_lock_header),
            robot.text(R.string.settings_help_header),
            robot.text(R.string.settings_data_header),
        )

        // Когда: листаем экран сверху вниз и записываем, в каком порядке заголовки впервые показались.
        robot.scrollToTop()
        // Заголовки в порядке первого появления на экране.
        val seen = mutableListOf<String>()
        // Есть ли ещё куда листать.
        var more = true
        while (more) {
            // Заголовки текущей страницы сверху вниз.
            val onScreen = expected
                .filter { it !in seen }
                .mapNotNull { title -> robot.centerY(title)?.let { title to it } }
                .sortedBy { it.second }
            seen += onScreen.map { it.first }
            more = seen.size < expected.size && robot.scrollPage(half = true)
        }

        // Тогда: порядок — как у iOS.
        assertEquals(expected, seen)
    }

    /** «Данные и хранилище» открывается из раздела «Сообщения» и закрывается назад. */
    @Test
    fun storageScreenOpens() {
        // Когда: листаем к строке и нажимаем.
        val title = robot.text(R.string.settings_storage_title)
        var pages = 0
        while (robot.find(title) == null && pages < MAX_PAGES) {
            robot.scrollPage()
            pages++
        }
        robot.tap(title)

        // Тогда: подэкран открыт — есть блок «Автозагрузка»; «Назад» возвращает к Настройкам.
        assertNotNull(robot.await(robot.text(R.string.settings_storage_autoDownload)))
        robot.device.pressBack()
        assertNotNull(robot.await(title))
    }

    /** Клавиатура поля имени закрывается прокруткой и касанием пустого места (ERR-0392). */
    @Test
    fun keyboardClosesByScrollAndTap() {
        robot.device.executeShellCommand("settings put secure show_ime_with_hard_keyboard 1")
        robot.scrollToTop()

        // Прокрутка пальцем.
        openKeyboard()
        robot.scrollPage(half = true)
        assertTrue("прокрутка убрала клавиатуру", keyboardBecomes(shown = false))

        // Касание подсказки под полем: там ни кнопки, ни поля.
        robot.scrollToTop()
        openKeyboard()
        checkNotNull(robot.device.findObject(By.text(robot.text(R.string.invite_name_footnote)))).let {
            robot.device.click(it.visibleCenter.x, it.visibleCenter.y)
        }
        assertTrue("касание убрало клавиатуру", keyboardBecomes(shown = false))
    }

    /** Середина поля имени на прокрученном доверху экране. */
    private var field: Point? = null

    /** Касается поля имени: первое касание может лишь остановить ещё идущую прокрутку. */
    private fun openKeyboard() {
        repeat(TAPS) {
            robot.scrollToTop()
            // Прокрутка у края ещё пружинит и съедает касание.
            SystemClock.sleep(SETTLE_MS)
            // Дерево UiAutomator после прокрутки бывает устаревшим, а поле наверху всегда на одном месте.
            val found = Until.findObject(By.clazz("android.widget.EditText"))
            field = field ?: robot.device.wait(found, WAIT_MS)?.visibleCenter
            field?.let { robot.device.executeShellCommand("input tap ${it.x} ${it.y}") }
            if (keyboardBecomes(shown = true)) return
        }
        throw AssertionError("клавиатура не открылась")
    }

    /** Ждёт, пока клавиатура станет [shown]. */
    private fun keyboardBecomes(shown: Boolean): Boolean {
        repeat(POLLS) {
            val state = robot.device.executeShellCommand("dumpsys input_method")
            if (state.contains("mInputShown=true") == shown) return true
            SystemClock.sleep(POLL_MS)
        }
        return false
    }

    /** Константы теста. */
    private companion object {
        /** Предел страниц прокрутки. */
        const val MAX_PAGES = 8

        /** Ожидание поля, мс. */
        const val WAIT_MS = 5_000L

        /** Опросы клавиатуры. */
        const val POLLS = 15
        const val POLL_MS = 200L
        const val TAPS = 3
        const val SETTLE_MS = 1_000L
    }
}
