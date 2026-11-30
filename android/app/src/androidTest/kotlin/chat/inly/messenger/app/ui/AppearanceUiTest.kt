/*
 * AppearanceUiTest.kt
 * Inly Android · App · Тесты на устройстве · UI
 *
 * Что делает: в «Настройках» переключает тему «Светлая» → «Тёмная» → «Системная» и по яркости экрана проверяет,
 * что тема действительно сменилась; затем обходит вкладки в светлой теме без падений.
 * Зачем: блок C паритета (тема, пересчитанная палитра); «светлая тема» — отдельный раздел чек-листа K, а контраст
 * по всем экранам проверяют глазами владельца и скриншоты (`scripts/ui-tests.sh` кладёт снимки падений).
 * Связи: InlyRobot; SettingsAppearanceSection, StoredAppearanceSettings.
 */

package chat.inly.messenger.app.ui

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import chat.inly.messenger.core.R
import chat.inly.messenger.core.contracts.LaunchOption
import chat.inly.messenger.core.contracts.TestTags
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Тема оформления. */
@RunWith(AndroidJUnit4::class)
class AppearanceUiTest {
    /** Пульт. */
    private val robot = InlyRobot()

    /** Снимок экрана при падении. */
    @get:Rule
    val shot = FailureShot(robot)

    /** Запуск и вкладка «Настройки». */
    @Before
    fun setUp() {
        robot.launch(LaunchOption.SKIP_ONBOARDING)
        robot.openTab(robot.text(R.string.common_screen_settings))
    }

    /** Возвращает «Системную» тему, чтобы тест не влиял на следующие прогоны. */
    @After
    fun restoreSystemTheme() {
        runCatching {
            robot.openTab(robot.text(R.string.common_screen_settings))
            pick(SYSTEM)
        }
    }

    /** Светлая тема светлая, тёмная — тёмная; вкладки в светлой открываются. */
    @Test
    fun lightAndDarkThemesApply() {
        // Когда: выбираем «Светлая».
        pick(LIGHT)
        // Тогда: экран светлый, все вкладки в светлой теме открываются.
        assertTrue(
            "Светлая тема тёмная: ${robot.luminance()}",
            robot.awaitTrue(APPLY_WAIT_MS) { robot.luminance() > LIGHT_MIN },
        )
        listOf(
            R.string.chat_list_title,
            R.string.common_screen_settings,
        ).forEach { tab ->
            robot.openTab(robot.text(tab))
            assertTrue(
                "Вкладка ${robot.text(tab)} в светлой теме тёмная",
                robot.awaitTrue(APPLY_WAIT_MS) { robot.luminance() > LIGHT_MIN },
            )
        }

        // Когда: возвращаемся в «Настройки» и выбираем «Тёмная».
        robot.openTab(robot.text(R.string.common_screen_settings))
        // Тёмная ли тема применилась.
        var dark = false
        repeat(PICK_ATTEMPTS) {
            if (!dark) {
                pick(DARK)
                dark = robot.awaitTrue(APPLY_WAIT_MS) { robot.luminance() < DARK_MAX }
            }
        }
        // Тогда: экран тёмный.
        assertTrue("Тёмная тема светлая: ${robot.luminance()}", dark)
    }

    /**
     * Листает «Настройки» к выбору темы и нажимает сегмент [index] (0 — «Системная», 1 — «Светлая», 2 — «Тёмная»):
     * сегменты равной ширины, а текст сегмента в дереве доступности не всегда отдельный узел.
     */
    private fun pick(index: Int) {
        robot.scrollToTop()
        // Выбор темы по тегу.
        val picker = By.res(TestTags.APPEARANCE_PICKER)
        checkNotNull(robot.scrollTo(picker)) { "Нет выбора темы" }
        // Выбор мог остановиться под панелью вкладок: подтягиваем его выше.
        val limit = robot.device.displayHeight * PICKER_MAX_FRACTION
        while ((robot.device.findObject(picker)?.visibleCenter?.y ?: 0) > limit) {
            robot.nudge()
        }
        robot.retrying {
            // Границы выбора темы на экране.
            val bounds = checkNotNull(robot.device.findObject(picker)).visibleBounds
            // Центр нужного сегмента по горизонтали.
            val x = bounds.left + bounds.width() * (2 * index + 1) / (2 * SEGMENTS)
            robot.device.click(x, bounds.centerY())
        }
        robot.device.waitForIdle()
    }

    /** Константы теста. */
    private companion object {
        /** Сегментов в выборе темы. */
        const val SEGMENTS = 3

        /** Сегмент «Системная». */
        const val SYSTEM = 0

        /** Сегмент «Светлая». */
        const val LIGHT = 1

        /** Сегмент «Тёмная». */
        const val DARK = 2

        /** Ниже этой доли высоты экрана выбор уже под панелью вкладок. */
        const val PICKER_MAX_FRACTION = 0.8

        /** Попыток выбрать тему: касание сразу после прокрутки изредка теряется (ERR-0034). */
        const val PICK_ATTEMPTS = 3

        /** Ожидание смены темы, мс. */
        const val APPLY_WAIT_MS = 2_500L

        /** Средняя яркость светлой темы не ниже. */
        const val LIGHT_MIN = 0.6

        /** Средняя яркость тёмной темы не выше. */
        const val DARK_MAX = 0.3
    }
}
