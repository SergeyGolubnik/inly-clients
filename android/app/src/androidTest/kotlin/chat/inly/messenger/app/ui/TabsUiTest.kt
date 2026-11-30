/*
 * TabsUiTest.kt
 * Inly Android · App · Тесты на устройстве · UI
 *
 * Что делает: проверяет на эмуляторе со stub, что обе вкладки нижней панели («Чаты» и «Настройки») открываются и
 * показывают свой экран, а каждый тест сам выбирает вкладку и не полагается на стартовую.
 * Зачем: ADR-0045 iOS — месяцами падавшие незамеченными тесты из-за смены порядка вкладок; здесь порядок и
 * состав вкладок закреплены тестом: экранов ассистента, переводчика и баланса в Inly нет (ADR-025).
 * Связи: InlyRobot; AppTab, MainTabScaffold.
 */

package chat.inly.messenger.app.ui

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import chat.inly.messenger.core.R
import chat.inly.messenger.core.contracts.LaunchOption
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Вкладки приложения. */
@RunWith(AndroidJUnit4::class)
class TabsUiTest {
    /** Пульт. */
    private val robot = InlyRobot()

    /** Снимок экрана при падении. */
    @get:Rule
    val shot = FailureShot(robot)

    /** Чистый запуск без онбординга. */
    @Before
    fun setUp() {
        robot.launch(LaunchOption.SKIP_ONBOARDING)
    }

    /** Обе вкладки есть в панели и в том порядке, что у iOS: Чаты · Настройки. */
    @Test
    fun tabBarHasTwoTabsInOrder() {
        // Дано: названия вкладок из ресурсов.
        val titles = listOf(
            robot.text(R.string.chat_list_title),
            robot.text(R.string.common_screen_settings),
        )

        // Когда: ищем каждое название внизу экрана.
        val xs = titles.map { title ->
            // Подпись вкладки в панели — самая нижняя на экране.
            val bar = robot.device.findObjects(By.text(title)).maxByOrNull { it.visibleCenter.y }
            checkNotNull(bar) { "Нет вкладки «$title»" }.visibleCenter.x
        }

        // Тогда: слева направо — в заданном порядке.
        assertTrue("Порядок вкладок нарушен: $xs", xs == xs.sorted())
    }

    /** Каждая вкладка открывается и показывает свой экран. */
    @Test
    fun everyTabOpensItsScreen() {
        // Когда и тогда: «Чаты» открываются и показывают кнопку «Новый чат».
        robot.openTab(robot.text(R.string.chat_list_title))
        assertNotNull("Нет кнопки «Новый чат»", robot.await(By.desc(robot.text(R.string.chat_list_newChat))))

        // Когда и тогда: «Настройки» — название видно и в панели, и в шапке экрана.
        val settings = robot.text(R.string.common_screen_settings)
        robot.openTab(settings)
        // Название вкладки нашлось дважды: в панели и в шапке.
        val shown = robot.awaitTrue { robot.device.findObjects(By.text(settings)).size >= 2 }
        assertTrue("Вкладка $settings не открылась", shown)
    }
}
