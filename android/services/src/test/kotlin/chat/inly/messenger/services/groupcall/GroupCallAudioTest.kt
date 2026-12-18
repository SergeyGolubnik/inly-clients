/*
 * GroupCallAudioTest.kt
 * Inly Android · Services · Групповые звонки
 *
 * Что делает: проверяет выбор обработчика LiveKit при входе в комнату.
 * Зачем: не сохранять режим звона Telecom для последующего восстановления (ERR-0204).
 * Связи: GroupCallAudio, GroupCallRinger.
 */

package chat.inly.messenger.services.groupcall

import android.media.AudioManager
import chat.inly.messenger.services.audio.route.AudioEndpointKind.BLUETOOTH_SCO
import chat.inly.messenger.services.audio.route.AudioEndpointKind.BUILTIN_EARPIECE
import chat.inly.messenger.services.audio.route.AudioEndpointKind.BUILTIN_SPEAKER
import chat.inly.messenger.services.audio.route.AudioEndpointKind.WIRED_HEADSET
import io.livekit.android.audio.NoAudioHandler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Проверяем реальные настройки SDK без создания комнаты и нативного WebRTC. */
class GroupCallAudioTest {
    /** Ответ из шторки или с плашки, включая гонку с созданием соединения и переходом в ACTIVE. */
    @Test
    fun incomingNeverCachesTelecomMode() {
        for (mode in listOf(AudioManager.MODE_NORMAL, AudioManager.MODE_RINGTONE, AudioManager.MODE_IN_COMMUNICATION)) {
            assertSystemAudio(incoming = true, mode)
        }
    }

    /** Занятый режим может принадлежать другому звонку даже при отказе нашего Telecom. */
    @Test
    fun otherCallKeepsItsAudio() {
        // Звон, сотовый вызов или стороннее VoIP-приложение.
        val busy = listOf(AudioManager.MODE_RINGTONE, AudioManager.MODE_IN_CALL, AudioManager.MODE_IN_COMMUNICATION)
        for (mode in busy) {
            assertSystemAudio(incoming = false, mode)
        }
    }

    /** Исходящий, поздний вход и устройство без Telecom сохраняют штатную маршрутизацию LiveKit. */
    @Test
    fun idleModeWithoutIncomingUsesSdkDefaults() {
        assertNull(groupCallAudio(incomingTelecom = false, AudioManager.MODE_NORMAL).audioOptions)
    }

    /** Возвращаем именно прежний выход, даже когда доступны сразу проводная и Bluetooth-гарнитура. */
    @Test
    fun speakerRestoresPreviousOutput() {
        // Устройство, с которого переключались, важнее порядка перечисления.
        val all = listOf(BUILTIN_SPEAKER, BUILTIN_EARPIECE, WIRED_HEADSET, BLUETOOTH_SCO)
        for (original in all.drop(1)) {
            assertEquals(BUILTIN_SPEAKER, speakerTarget(original, null, all))
            assertEquals(original, speakerTarget(BUILTIN_SPEAKER, original, all))
        }
    }

    /** Прежнее устройство отключено, на планшете может не быть разговорного динамика. */
    @Test
    fun disconnectedHeadsetDoesNotProducePhantomRoute() {
        assertEquals(BUILTIN_EARPIECE, speakerTarget(BUILTIN_SPEAKER, BLUETOOTH_SCO, listOf(BUILTIN_EARPIECE)))
        assertEquals(WIRED_HEADSET, speakerTarget(BUILTIN_SPEAKER, null, listOf(WIRED_HEADSET)))
        assertNull(speakerTarget(BUILTIN_SPEAKER, WIRED_HEADSET, listOf(BUILTIN_SPEAKER)))
        assertNull(speakerTarget(BUILTIN_EARPIECE, null, emptyList()))
    }

    /** Отказ не обходим. Принятый запрос синхронизируем с AudioSwitch, если он запущен. */
    @Test
    fun telecomAndRoomAgreeOnOutput() {
        assertFalse(requestGroupRoute(false) { error("held") })
        assertFalse(requestGroupRoute(null) { false })
        assertTrue(requestGroupRoute(null) { true })
        assertTrue(requestGroupRoute(true) { false })
        // Исходящий звонок может иметь одновременно активное Connection и собственный маршрут LiveKit.
        var requests = 0
        assertTrue(requestGroupRoute(true) { requests++ == 0 })
        assertEquals(1, requests)
    }

    /** В режиме Telecom не запускаются AudioSwitch и поддерживающее режим воспроизведение SDK. */
    private fun assertSystemAudio(incoming: Boolean, mode: Int) {
        // Оба параметра должны относиться к создаваемой комнате.
        val audio = checkNotNull(groupCallAudio(incoming, mode).audioOptions)
        assertTrue(audio.audioHandler is NoAudioHandler)
        assertTrue(audio.disableCommunicationModeWorkaround)
    }
}
