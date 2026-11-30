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

import androidx.test.ext.junit.runners.AndroidJUnit4
import chat.inly.messenger.core.R
import chat.inly.messenger.core.contracts.LaunchOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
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
            robot.text(R.string.settings_calls_header),
            robot.text(R.string.settings_messages_header),
            robot.text(R.string.communication_section_contacts),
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

    /** Константы теста. */
    private companion object {
        /** Предел страниц прокрутки. */
        const val MAX_PAGES = 8
    }
}
