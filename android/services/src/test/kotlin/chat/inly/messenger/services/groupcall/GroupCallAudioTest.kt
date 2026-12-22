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
import livekit.org.webrtc.PeerConnection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Проверяем реальные настройки SDK без создания комнаты и нативного WebRTC. */
class GroupCallAudioTest {
    /** Ускоряем проверку активной пары, сохраняя штатный выбор сети и проверку резервных пар. */
    @Test
    fun stablePairChecksKeepNetworkSelectionDefaults() {
        // Исходные параметры той же версии WebRTC.
        val defaults = PeerConnection.RTCConfiguration(emptyList())
        // Настройки общей PeerConnection при входе в группу.
        val config = checkNotNull(groupCallConnectionOptions(emptyList()).rtcConfig)
        assertEquals(900, config.stableWritableConnectionPingIntervalMs)
        assertEquals(defaults.iceBackupCandidatePairPingInterval, config.iceBackupCandidatePairPingInterval)
        assertEquals(defaults.networkPreference, config.networkPreference)
        assertEquals(defaults.enableIceGatheringOnAnyAddressPorts, config.enableIceGatheringOnAnyAddressPorts)
    }

    /** При смене сети ускоряем проверку приёма на паре ICE, сохраняя выданные комнате маршруты. */
    @Test
    fun receivingTimeoutPreservesRoomIceServers() {
        // Адреса обеих транспортных схем одного сервера.
        val urls = listOf("turn:relay.invalid:3478?transport=udp", "turns:relay.invalid:443?transport=tcp")
        // Настройки входа без настоящих данных доступа.
        val options = groupCallConnectionOptions(listOf(GroupCallJoin.Ice(urls, null, null)))
        // Проверяем конфигурацию, передаваемую в WebRTC через LiveKit.
        val config = checkNotNull(options.rtcConfig)
        assertEquals(800, config.iceConnectionReceivingTimeout)
        assertEquals(urls, config.iceServers.single().urls)
        assertEquals(options.iceServers, config.iceServers)
    }

    /** Повторный набор и Telecom используют разные аудионастройки, но один запрет на JNI-наблюдатель. */
    @Test
    fun repeatedRoomsSkipNativeNetworkMonitorOnly() {
        // Набор, повтор, ответ Telecom и вход при занятом звуке.
        val rooms = listOf(
            groupCallOverrides(false, AudioManager.MODE_NORMAL) { false },
            groupCallOverrides(false, AudioManager.MODE_NORMAL) { false },
            groupCallOverrides(true, AudioManager.MODE_NORMAL) { false },
            groupCallOverrides(false, AudioManager.MODE_IN_CALL) { false },
        )
        for (room in rooms) {
            // Шифрование и фильтр интерфейсов остаются штатными.
            val options = checkNotNull(room.peerConnectionFactoryOptions)
            assertTrue(options.disableNetworkMonitor)
            assertFalse(options.disableEncryption)
            assertEquals(0, options.networkIgnoreMask)
        }
    }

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
        // В обычной комнате обработчик записи не меняет AudioSwitch.
        val audio = checkNotNull(groupCallOverrides(false, AudioManager.MODE_NORMAL) { false }.audioOptions)
        assertNull(audio.audioHandler)
        assertFalse(audio.disableCommunicationModeWorkaround)
        assertTrue(audio.javaAudioDeviceModuleCustomizer != null)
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
        val audio = checkNotNull(groupCallOverrides(incoming, mode) { false }.audioOptions)
        assertTrue(audio.javaAudioDeviceModuleCustomizer != null)
        assertTrue(audio.audioHandler is NoAudioHandler)
        assertTrue(audio.disableCommunicationModeWorkaround)
    }
}
