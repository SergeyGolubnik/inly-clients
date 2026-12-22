/*
 * GroupCallMediaTest.kt
 * Inly Android · Services · Групповые звонки
 *
 * Что делает: проверяет отсечение PCM и кадров камеры без монитора и реальных устройств.
 * Зачем: на границе срока нельзя ждать закрытия комнаты (ERR-0314).
 * Связи: GroupCallAudio, GroupCallVideoProcessor, GroupCallLease.
 */

package chat.inly.messenger.services.groupcall

import chat.inly.messenger.services.backend.BackendResult
import kotlinx.coroutines.runBlocking
import livekit.org.webrtc.JavaI420Buffer
import livekit.org.webrtc.VideoFrame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer

/** Обработчики захвата работают синхронно и не зависят от выполнения monitor. */
class GroupCallMediaTest {
    /** Позиция после записи может указывать в конец буфера. Важен и хвост нечётной длины. */
    @Test
    fun silenceOverwritesDirectBufferFromStart() {
        for (size in listOf(1, 7, 8, 160, 882, 960)) {
            // Реальный AudioRecord пишет в прямой буфер.
            val block = ByteBuffer.allocateDirect(size).put(ByteArray(size) { 42 })
            silence(block)
            assertEquals(size, block.position())
            assertEquals(size, block.limit())
            assertTrue((0 until size).all { block.get(it) == 0.toByte() })
        }
    }

    /** Повторный вход в тот же звонок не открывает старую дорожку. */
    @Test
    fun videoStopsExactlyAtDeadlineWithoutTimerAndDoesNotFollowRejoin() = runBlocking {
        // Один и тот же кадр приходит в старую и новую дорожки.
        val pixels = JavaI420Buffer.wrap(
            2,
            2,
            ByteBuffer.allocateDirect(4),
            2,
            ByteBuffer.allocateDirect(1),
            1,
            ByteBuffer.allocateDirect(1),
            1,
            null,
        )
        // Время кадра не может продлить разрешение.
        val frame = VideoFrame(pixels, 0, 0L)
        // Наблюдаемые вызовы на границе WebRTC.
        val sent = mutableListOf<Long>()
        // Старый источник сохраняет только первую попытку.
        val first = lease()
        // Никакой корутины для обработки кадра.
        val processor = GroupCallVideoProcessor(first::valid)
        processor.setSink { sent += now }
        processor.onFrameCaptured(frame)
        assertTrue(first.open())
        now = 2_999L
        processor.onFrameCaptured(frame)
        now = 3_000L
        processor.onFrameCaptured(frame)
        now = 3_970L
        // Новая комната создаёт собственное разрешение.
        val next = lease()
        assertTrue(next.open())
        processor.onFrameCaptured(frame)
        assertFalse(first.valid())
        assertFalse(first.open())
        assertEquals(listOf(2_999L), sent)
        next.revoke()
        assertFalse(next.valid())
        frame.release()
    }

    /** Синтетические монотонные часы. */
    private var now = 0L

    /** Одна успешная сверка без участия сети. */
    private fun lease(): GroupCallLease {
        // Совпадает полная identity.
        val info = GroupCallInfo(
            id = "call",
            groupId = "group",
            video = true,
            startedBy = "me",
            startedAt = 0L,
            ended = false,
            participants = listOf("me"),
            identities = listOf("me:1"),
        )
        return GroupCallLease(
            GroupCallKeyRing("group", "call", "me:1"),
            { now },
            { BackendResult.Success(info) },
            { 1L },
        ) { _, _ -> }
    }
}
