/*
 * SimpleModeUiTest.kt
 * Inly Android · App · Тесты на устройстве · Простой режим
 *
 * Что делает: выбирает контакт с длинным именем, проверяет подписи и размеры кнопок, открывает чат и звонит.
 * Зачем: проверить обычный маршрут с системным масштабом шрифта, включая 200 %, без реального адресата.
 * Связи: InlyRobot, сервер-заглушка, CallUiTest. Запуск на чистом эмуляторе отдельно для каждой темы.
 */

package chat.inly.messenger.app.ui

import android.Manifest
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiObject2
import chat.inly.messenger.app.InlyApplication
import chat.inly.messenger.app.di.AppMode
import chat.inly.messenger.core.R
import chat.inly.messenger.core.contracts.LaunchOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Крупные карточки, F34. */
@RunWith(AndroidJUnit4::class)
class SimpleModeUiTest {
    /** Пульт приложения. */
    private val robot = InlyRobot()

    /** Сохранить экран при сбое. */
    @get:Rule
    val failure = FailureShot(robot)

    /** Штатное разрешение получено заранее, в тесте вызов принимает заглушка. */
    @get:Rule
    val permission: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.RECORD_AUDIO)

    /** Вход из настроек, выбор избранного, выход с сохранением выбора, чат и звонок в одно касание. */
    @Test
    fun favoriteSurvivesToggleAndCallsInOneTap() {
        robot.launch(LaunchOption.SKIP_ONBOARDING, LaunchOption.STUB_CONTACT)
        robot.openTab(robot.text(R.string.chat_list_title))
        // Переименовываем только созданный заглушкой контакт.
        val container = (robot.context.applicationContext as InlyApplication).container
        assertEquals(AppMode.STUBBED_BACKEND, container.mode)
        // Локальное имя проверяет перенос и подписи для конкретного адресата.
        val services = container.services
        assertTrue(robot.awaitTrue { services.communication.state.value.contacts.size == 1 })
        services.communicationPrefs.setLabel(services.communication.state.value.contacts.single().id, NAME)
        toggleMode()
        tapText(R.string.simple_edit)
        tap(By.text(NAME))
        robot.shot("simple-choice")
        tapText(R.string.common_action_done)
        action(R.string.simple_chat_label)
        robot.shot("simple-favorite")
        toggleMode()
        assertNotNull(robot.await(By.descStartsWith(NAME)))
        toggleMode()
        openChatAndReturn()
        callInOneTap()
    }

    /** Строка настройки доступна и при выходе. */
    private fun toggleMode() {
        robot.openTab(robot.text(R.string.common_screen_settings))
        // Строка — в «Оформлении», ниже первой страницы (C-0124).
        robot.scrollToTop()
        var pages = 0
        while (robot.find(robot.text(R.string.simple_mode)) == null && pages < MAX_PAGES) {
            robot.scrollPage(half = true)
            pages++
        }
        robot.tap(robot.text(R.string.simple_mode))
        robot.shot("simple-settings")
        robot.openTab(robot.text(R.string.chat_list_title))
    }

    /** В чате видна быстрая фраза, при открытии ничего не отправляем. */
    private fun openChatAndReturn() {
        action(R.string.simple_chat_label).click()
        assertNotNull(robot.await(robot.text(R.string.chat_arrival_home)))
        robot.shot("simple-chat")
        robot.device.pressBack()
        robot.device.waitForIdle()
    }

    /** Отдельное нажатие минует выбор типа звонка. Ход самого вызова проверяет CallUiTest. */
    private fun callInOneTap() {
        action(R.string.simple_call_label).click()
        // Без второго касания должна появиться кнопка завершения.
        val end = By.desc(robot.text(R.string.call_control_end))
        assertNotNull(robot.await(end, CALL_WAIT_MS))
        robot.shot("simple-call")
        robot.retrying { checkNotNull(robot.await(end)).click() }
        assertNotNull(robot.await(robot.text(R.string.call_ended_title), CALL_WAIT_MS))
    }

    /** TalkBack различает действия по адресату. Проверяем размер самой кнопки, а не только текста. */
    private fun action(label: Int): UiObject2 {
        // Минимальная сторона кнопки в физических пикселях экрана.
        val minimum = MIN_TARGET_DP * robot.context.resources.displayMetrics.density
        // UiAutomator видит и узкую полоску над панелью вкладок. Перед замером открываем всю кнопку.
        val selector = By.desc(robot.text(label, NAME))
        var button = buttonFor(selector)
        if (button.visibleBounds.height() < minimum) {
            robot.nudge()
            button = buttonFor(selector)
        }
        assertTrue(button.isEnabled)
        assertTrue("$selector: ${button.visibleBounds}", button.visibleBounds.height() >= minimum)
        assertTrue("$selector: ${button.visibleBounds}", button.visibleBounds.width() >= minimum)
        return button
    }

    /** Подпись может находиться на самой кнопке или у её дочернего элемента. */
    private fun buttonFor(selector: BySelector): UiObject2 =
        generateSequence(find(selector)) { it.parent }.first { it.isClickable }

    /** Обычное действие по тексту. */
    private fun tapText(id: Int) = tap(robot.textSelector(robot.text(id)))

    /** Пережидаем смену экрана между нажатиями. */
    private fun tap(selector: BySelector) {
        robot.retrying { find(selector).click() }
        robot.device.waitForIdle()
    }

    /** При крупном шрифте следующая кнопка может оказаться ниже сгиба экрана. */
    private fun find(selector: BySelector): UiObject2 {
        robot.device.waitForIdle()
        return checkNotNull(robot.await(selector, RENDER_MS) ?: robot.scrollTo(selector)) { "Нет элемента $selector" }
    }

    /** Параметры проверки. */
    private companion object {
        /** Без настоящих контактов. */
        const val NAME = "Anna Maria Schneider-Hoffmann"

        /** Минимальный размер цели касания Android. */
        const val MIN_TARGET_DP = 48

        /** Ожидание первой отрисовки перед прокруткой, мс. */
        const val RENDER_MS = 1_500L

        /** Предел полстраниц прокрутки настроек. */
        const val MAX_PAGES = 16

        /** Ожидание экрана звонка, мс. */
        const val CALL_WAIT_MS = 20_000L
    }
}
