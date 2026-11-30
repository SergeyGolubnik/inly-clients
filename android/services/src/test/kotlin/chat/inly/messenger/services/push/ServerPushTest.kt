/*
 * ServerPushTest.kt
 * Inly Android · Services · Тесты · Пуши
 *
 * Что делает: проверяет разбор пуша сервера из данных FCM и касания из его полей: текст, идентификатор отправки только
 * UUID (в нижнем регистре), известное место, пустые поля — `null`.
 * Зачем: идентификатор отправки уходит на сервер — чужая строка туда попасть не должна; неизвестное место (пуш новой
 * версии сервера) просто открывает приложение.
 * Связи: проверяет ServerPush, PushTap, PushLink; поля — контракт GlassesVoice `backend/API.md`.
 */

package chat.inly.messenger.services.push

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Тесты разбора пуша сервера. */
class ServerPushTest {
    /** Пуш сервера: текст и касание из полей `sova_*`. */
    @Test
    fun fcmDataBecomesPush() {
        // Дано: данные пуша, как их шлёт сервер.
        val data = mapOf(
            ServerPush.TITLE to "Новое в Inly",
            ServerPush.BODY to "Откройте чаты.",
            ServerPush.SEND to SEND.uppercase(),
            // Старый пуш: значение `translator` осталось алиасом вкладки «Чаты».
            ServerPush.LINK to PushLink.TRANSLATOR.wire,
            ServerPush.CAMPAIGN to "d0_welcome",
        )

        // Когда: данные разобраны.
        val push = ServerPush.fromData(data)

        // Тогда: текст как есть, идентификатор в нижнем регистре, место и кампания.
        assertEquals(
            ServerPush(
                title = "Новое в Inly",
                body = "Откройте чаты.",
                tap = PushTap(sendId = SEND, campaign = "d0_welcome", link = PushLink.TRANSLATOR),
            ),
            push,
        )
    }

    /** Без заголовка или текста — не пуш сервера Inly. */
    @Test
    fun dataWithoutTextIsNotPush() {
        // Когда и тогда: нет текста, нет заголовка.
        assertNull(ServerPush.fromData(mapOf(ServerPush.TITLE to "Inly")))
        assertNull(ServerPush.fromData(mapOf(ServerPush.TITLE to " ", ServerPush.BODY to "Текст")))
    }

    /** Не UUID, пустая кампания и неизвестное место — `null`. */
    @Test
    fun foreignFieldsAreDropped() {
        // Когда: касание из чужих значений.
        val tap = PushTap.of(send = "../v1/delete", campaign = "", link = "wallet")

        // Тогда: ничего из них не осталось.
        assertEquals(PushTap(sendId = null, campaign = null, link = null), tap)
    }

    /** Каждое место пуша узнаётся по своему значению — тем же, что на сервере (LINKS). */
    @Test
    fun everyLinkRoundTrips() {
        // Когда и тогда: значение каждого места возвращает его же.
        PushLink.entries.forEach { link -> assertEquals(link, PushLink.fromWire(link.wire)) }
        assertEquals(
            listOf(
                "communication",
                "messages",
                "conversation",
                "translator",
                "balance",
                "capabilities",
                "settings",
                "memory",
            ),
            PushLink.entries.map { it.wire },
        )
    }

    /** Значения тестов. */
    private companion object {
        /** Идентификатор отправки (UUID сервера). */
        const val SEND = "6f1c2b3a-4d5e-4f60-8a9b-0c1d2e3f4a5b"
    }
}
