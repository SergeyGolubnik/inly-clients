/*
 * FailureShot.kt
 * Inly Android · App · Тесты на устройстве · UI-пульт
 *
 * Что делает: правило JUnit — при падении теста снимает экран эмулятора в `/sdcard/Download/sova-ui/<тест>.png`.
 * Зачем: после падения приложение закрывается, и по тексту ошибки не видно, что было на экране;
 * `scripts/ui-tests.sh` забирает снимки в `build/ui-shots/`.
 * Связи: InlyRobot.shot; подключается в UI-тестах как `@get:Rule`.
 */

package chat.inly.messenger.app.ui

import org.junit.rules.TestWatcher
import org.junit.runner.Description

/**
 * Снимок экрана при падении теста.
 *
 * @property robot пульт теста.
 */
class FailureShot(private val robot: InlyRobot) : TestWatcher() {
    /** Снимает экран под именем теста. */
    override fun failed(e: Throwable?, description: Description) {
        robot.shot("${description.testClass.simpleName}-${description.methodName}")
    }
}
