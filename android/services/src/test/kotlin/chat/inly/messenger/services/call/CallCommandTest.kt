/*
 * CallCommandTest.kt
 * Inly Android · Services · Тесты · Звонки
 *
 * Что делает: проверяет JSON команд серверу через реле: ответ, отклонение, отбой, удержание, микрофон.
 * Зачем: команды сверяются с GlassesVoice `backend/API.md` «Реле» байт в байт: опечатка в `type` молча ломает отбой.
 * Связи: проверяет CallCommand.
 */

package chat.inly.messenger.services.call

import org.junit.Assert.assertEquals
import org.junit.Test

/** Тесты команд реле. */
class CallCommandTest {
    /** Команды из одного поля. */
    @Test
    fun simpleCommandsHaveOnlyType() {
        assertEquals("""{"type":"answer"}""", CallCommand.Answer.text)
        assertEquals("""{"type":"decline"}""", CallCommand.Decline.text)
        assertEquals("""{"type":"hangup"}""", CallCommand.Hangup.text)
    }

    /** Удержание — `hold` / `resume`, микрофон — `mute` с `on`. */
    @Test
    fun holdAndMuteCommands() {
        assertEquals("""{"type":"hold"}""", CallCommand.Hold(true).text)
        assertEquals("""{"type":"resume"}""", CallCommand.Hold(false).text)
        assertEquals("""{"type":"mute","on":true}""", CallCommand.Mute(true).text)
        assertEquals("""{"type":"mute","on":false}""", CallCommand.Mute(false).text)
    }
}
