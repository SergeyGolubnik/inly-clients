/*
 * StubContactUiTest.kt
 * Inly Android · App · Тесты на устройстве · UI
 *
 * Что делает: запускает приложение с флагом `stubContact` и проверяет, что в «Чатах» контакт уже есть без приглашения,
 * а меню строки содержит «Без звука», «В архив» и «Удалить».
 * Зачем: меню чата снимается на эмуляторе без прохода по ссылке-приглашению (хвост блока J).
 * Связи: InlyRobot; StubCommunicationRoutes (seedContact), LaunchOption.STUB_CONTACT.
 */

package chat.inly.messenger.app.ui

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import chat.inly.messenger.core.R
import chat.inly.messenger.core.contracts.LaunchOption
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Контакт без приглашения. */
@RunWith(AndroidJUnit4::class)
class StubContactUiTest {
    /** Пульт. */
    private val robot = InlyRobot()

    /** Снимок экрана при падении. */
    @get:Rule
    val shot = FailureShot(robot)

    /** Запуск с контактом stub и вкладка «Чаты». */
    @Before
    fun setUp() {
        robot.launch(LaunchOption.SKIP_ONBOARDING, LaunchOption.STUB_CONTACT)
        robot.openTab(robot.text(R.string.chat_list_title))
    }

    /** Контакт виден сразу, в меню строки три пункта. */
    @Test
    fun contactIsThereAndMenuHasMuteArchiveDelete() {
        // Тогда: строка контакта есть без приглашения.
        assertNotNull("Нет контакта stub", robot.awaitRow(CONTACT))

        // Когда: долгое нажатие.
        robot.longPressRow(CONTACT)

        // Тогда: «Без звука», «В архив», «Удалить».
        assertNotNull(robot.await(robot.text(R.string.chat_list_mute)))
        assertNotNull(robot.await(robot.text(R.string.chat_list_archive)))
        assertNotNull(robot.await(robot.text(R.string.chat_list_delete)))
        robot.shot("stub-contact-menu")
    }

    /** Константы теста. */
    private companion object {
        /** Контакт stub без метки показывается как «Контакт Inly» (на языке эмулятора — по ресурсу). */
        val CONTACT: String = InstrumentationRegistry.getInstrumentation()
            .targetContext.getString(R.string.communication_contact_unnamed)
    }
}
