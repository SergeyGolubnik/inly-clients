/*
 * ChatsUiTest.kt
 * Inly Android · App · Тесты на устройстве · UI
 *
 * Что делает: на эмуляторе со stub добавляет контакт ссылкой `inly://c/<код>`, открывает меню строки в «Чатах»
 * (долгое нажатие) и проходит «Без звука» → «Включить звук» и «Удалить» с подтверждением.
 * Зачем: закрывает пробел блока J — меню «Без звука»/«Удалить» не снималось на эмуляторе, в stub не было контактов.
 * Связи: InlyRobot; ChatsListSection, IncomingLinkScreen, StubCommunicationRoutes (любой код — контакт Anna).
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

/** Список «Чаты». */
@RunWith(AndroidJUnit4::class)
class ChatsUiTest {
    /** Пульт. */
    private val robot = InlyRobot()

    /** Снимок экрана при падении. */
    @get:Rule
    val shot = FailureShot(robot)

    /** Запуск, контакт Anna по ссылке-приглашению и вкладка «Чаты». */
    @Before
    fun setUp() {
        robot.launch(LaunchOption.SKIP_ONBOARDING)
        robot.ensureContact(
            CONTACT,
            robot.text(R.string.chat_list_title),
            robot.text(R.string.incoming_contact_add),
            robot.text(R.string.contact_name_save),
        )
    }

    /** «Без звука» включается и выключается из меню строки. */
    @Test
    fun muteTogglesFromRowMenu() {
        // Когда: долгое нажатие на строку и «Без звука».
        robot.longPressRow(CONTACT)
        robot.tap(robot.text(R.string.chat_list_mute))

        // Тогда: в меню строки теперь «Включить звук».
        robot.longPressRow(CONTACT)
        assertNotNull(robot.await(robot.text(R.string.chat_list_unmute)))
        robot.tap(robot.text(R.string.chat_list_unmute))
        robot.longPressRow(CONTACT)
        assertNotNull("Звук не включился", robot.await(robot.text(R.string.chat_list_mute)))
    }

    /** «Удалить» спрашивает подтверждение и убирает строку. */
    @Test
    fun deleteAsksAndRemovesRow() {
        // Когда: «Удалить» из меню.
        robot.longPressRow(CONTACT)
        robot.tap(robot.text(R.string.chat_list_delete))

        // Тогда: вопрос с именем; «Отмена» оставляет строку, подтверждение — убирает.
        assertNotNull(robot.await(robot.text(R.string.chat_list_deleteTitle, CONTACT)))
        robot.tap(robot.text(R.string.common_action_cancel))
        assertNotNull("Строка пропала после отмены", robot.awaitRow(CONTACT))
        robot.longPressRow(CONTACT)
        robot.tap(robot.text(R.string.chat_list_delete))
        robot.tap(robot.text(R.string.chat_list_deleteConfirm))
        assertTrue("Строка осталась после удаления", robot.awaitRowGone(CONTACT))
    }

    /** «В архив» убирает строку из списка в раздел «Архив»; из раздела «Из архива» возвращает её. */
    @Test
    fun archiveMovesRowToArchiveSectionAndBack() {
        // Когда: «В архив» из меню строки.
        robot.longPressRow(CONTACT)
        robot.tap(robot.text(R.string.chat_list_archive))

        // Тогда: строки в списке нет, есть раздел «Архив».
        assertTrue("Строка осталась в списке", robot.awaitRowGone(CONTACT))
        // Заголовок раздела с числом чатов: «Архив · 1».
        val archive = By.textStartsWith(robot.text(R.string.chat_list_archiveTitle))
        assertNotNull("Нет раздела «Архив»", robot.await(archive))

        // Когда: раздел раскрыт и «Из архива».
        robot.retrying { checkNotNull(robot.await(archive)).click() }
        assertNotNull("Строки нет в архиве", robot.awaitRow(CONTACT))
        robot.longPressRow(CONTACT)
        robot.tap(robot.text(R.string.chat_list_unarchive))

        // Тогда: строка снова в списке.
        assertNotNull("Строка не вернулась", robot.awaitRow(CONTACT))
    }

    /** Константы теста. */
    private companion object {
        /** Имя контакта stub. */
        const val CONTACT = "Anna"
    }
}
