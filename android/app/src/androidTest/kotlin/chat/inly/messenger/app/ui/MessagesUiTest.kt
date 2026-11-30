/*
 * MessagesUiTest.kt
 * Inly Android · App · Тесты на устройстве · UI
 *
 * Что делает: на эмуляторе со stub открывает чат с контактом Anna, отправляет сообщение и ждёт ответ собеседника
 * stub (испанская фраза для проверки перевода получателем); строка в «Чатах» получает последнее сообщение.
 * Зачем: блок H паритета (сообщения) проверялся руками; здесь — повторяемый путь «контакт → чат → отправка → ответ».
 * Связи: InlyRobot; ChatScreen, StubPeerReplies, StubMessagingRoutes.
 */

package chat.inly.messenger.app.ui

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import chat.inly.messenger.core.R
import chat.inly.messenger.core.contracts.LaunchOption
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Переписка с контактом. */
@RunWith(AndroidJUnit4::class)
class MessagesUiTest {
    /** Пульт. */
    private val robot = InlyRobot()

    /** Снимок экрана при падении. */
    @get:Rule
    val shot = FailureShot(robot)

    /** Запуск, контакт Anna, вход в чат с ней. */
    @Before
    fun setUp() {
        robot.launch(LaunchOption.SKIP_ONBOARDING)
        robot.ensureContact(
            CONTACT,
            robot.text(R.string.chat_list_title),
            robot.text(R.string.incoming_contact_add),
            robot.text(R.string.contact_name_save),
        )
        robot.retrying { checkNotNull(robot.awaitRow(CONTACT)).click() }
        assertNotNull("Поле ввода не открылось", robot.await(By.clazz("android.widget.EditText")))
    }

    /** Отправленное сообщение видно в ленте, собеседник stub отвечает. */
    @Test
    fun sentMessageGetsAReply() {
        // Когда: пишем и отправляем.
        robot.retrying { checkNotNull(robot.await(By.clazz("android.widget.EditText"))).text = TEXT }
        robot.retrying { checkNotNull(robot.await(By.desc(robot.text(R.string.chat_composer_send)))).click() }

        // Тогда: своё сообщение в ленте; затем приходит ответ собеседника stub («¡Hola! Recibí: …»).
        assertNotNull("Сообщения нет в ленте", robot.await(TEXT))
        assertNotNull("Нет ответа собеседника", robot.await(By.textContains(REPLY_PART), REPLY_WAIT_MS))
    }

    /** Константы теста. */
    private companion object {
        /** Имя контакта stub. */
        const val CONTACT = "Anna"

        /** Текст сообщения. */
        const val TEXT = "Hello Anna"

        /** Фрагмент ответа stub. */
        const val REPLY_PART = "Recib"

        /** Ожидание ответа stub, мс. */
        const val REPLY_WAIT_MS = 15_000L
    }
}
