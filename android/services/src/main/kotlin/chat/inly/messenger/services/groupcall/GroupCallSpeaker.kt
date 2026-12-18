/*
 * GroupCallSpeaker.kt
 * Inly Android · Services · Групповые звонки
 *
 * Что делает: наблюдает реальный маршрут комнаты и переключает громкую связь через владельца звука.
 * Зачем: Telecom может отклонить запрос, сменить устройство сам или передать звук сотовому вызову.
 * Связи: GroupCallManager, GroupCallRinger, AudioSwitchHandler (ADR-086).
 */

package chat.inly.messenger.services.groupcall

import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import chat.inly.messenger.services.audio.route.AudioEndpointKind
import com.twilio.audioswitch.AudioDevice
import io.livekit.android.audio.AudioSwitchHandler
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.Executor

/**
 * Один экземпляр на вход в комнату.
 *
 * @property audio источник подтверждённого маршрута Android.
 * @property sdk штатный AudioSwitch, если им управляет эта комната.
 * @property telecom запрос для конкретного соединения, null при отсутствии Telecom.
 */
internal class GroupCallSpeaker(
    private val audio: AudioManager,
    private val sdk: AudioSwitchHandler?,
    private val telecom: (AudioEndpointKind) -> Boolean?,
) {
    /** Не отправлять повторный запрос во время переключения. */
    private val switching = Mutex()

    /** Последний личный выход до включения динамика. */
    private var previous: AudioEndpointKind? = null

    /** Android 12+ сообщает и о смене маршрута вне Inly. На 10–11 читаем системный флаг. */
    fun changes(executor: Executor): Flow<Boolean> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        callbackFlow {
            // Перечитать текущий выход, даже если пришло отложенное событие предыдущего маршрута.
            val listener = AudioManager.OnCommunicationDeviceChangedListener { trySend(isSpeaker()) }
            audio.addOnCommunicationDeviceChangedListener(executor, listener)
            trySend(isSpeaker())
            awaitClose { audio.removeOnCommunicationDeviceChangedListener(listener) }
        }
    } else {
        flow {
            while (true) {
                emit(isSpeaker())
                delay(LEGACY_REFRESH_MS)
            }
        }.distinctUntilChanged()
    }

    /** Запрос не меняет ни режим, ни микрофон. Подтверждение приходит от Android, включая старые версии. */
    suspend fun toggle(): Boolean {
        if (!switching.tryLock()) return true
        try {
            // При удержании не направлять сотовый разговор на громкую связь.
            return audio.mode == AudioManager.MODE_IN_COMMUNICATION && requestAndConfirm()
        } catch (_: SecurityException) {
            return false
        } finally {
            switching.unlock()
        }
    }

    /** Возвращаем именно прежний выход, пока он доступен. */
    private suspend fun requestAndConfirm(): Boolean {
        // Отсутствие текущего устройства во время перехода режима не означает разговорный динамик.
        val current = output() ?: return false
        val target = speakerTarget(current, previous, available()) ?: return false
        if (current != AudioEndpointKind.BUILTIN_SPEAKER) previous = current
        return requestGroupRoute(telecom(target)) { selectInRoom(target) } && withTimeoutOrNull(CONFIRM_MS) {
            while (output() != target) delay(POLL_MS)
            true
        } == true
    }

    /** Используем только уже запущенный AudioSwitch этой комнаты. */
    private fun selectInRoom(target: AudioEndpointKind): Boolean {
        // При NoAudioHandler чужим режимом не управляем.
        val handler = sdk ?: return false
        val device = handler.availableAudioDevices.firstOrNull {
            when (it) {
                is AudioDevice.Speakerphone -> AudioEndpointKind.BUILTIN_SPEAKER
                is AudioDevice.Earpiece -> AudioEndpointKind.BUILTIN_EARPIECE
                is AudioDevice.BluetoothHeadset -> AudioEndpointKind.BLUETOOTH_SCO
                is AudioDevice.WiredHeadset -> AudioEndpointKind.WIRED_HEADSET
            } == target
        } ?: return false
        handler.selectDevice(device)
        return true
    }

    /** Включена ли громкая связь в системе. */
    private fun isSpeaker(): Boolean = output() == AudioEndpointKind.BUILTIN_SPEAKER

    /** На Android 10–11 доступны только флаги динамика и SCO. */
    @Suppress("DEPRECATION")
    private fun output(): AudioEndpointKind? = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> audio.communicationDevice?.route()
        audio.isSpeakerphoneOn -> AudioEndpointKind.BUILTIN_SPEAKER
        audio.isBluetoothScoOn -> AudioEndpointKind.BLUETOOTH_SCO
        AudioEndpointKind.WIRED_HEADSET in available() -> AudioEndpointKind.WIRED_HEADSET
        else -> AudioEndpointKind.BUILTIN_EARPIECE
    }

    /** Выходы, доступные сейчас для связи. */
    private fun available(): List<AudioEndpointKind> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            audio.availableCommunicationDevices.map { it.route() }
        } else {
            audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).map { it.route() }
        }

    /** Telecom группирует устройства по маршрутам, без разделения USB и аналоговых гарнитур. */
    private fun AudioDeviceInfo.route(): AudioEndpointKind = when (type) {
        AudioDeviceInfo.TYPE_BLE_HEADSET -> AudioEndpointKind.BLUETOOTH_SCO
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_USB_HEADSET -> AudioEndpointKind.WIRED_HEADSET
        else -> AudioEndpointKind.fromDeviceType(type)
    }

    /** Bluetooth SCO может устанавливаться несколько секунд. */
    private companion object {
        /** Предел ожидания маршрута. */
        const val CONFIRM_MS = 6_000L

        /** Шаг проверки после запроса. */
        const val POLL_MS = 50L

        /** Обновление на Android 10–11 без системного слушателя. */
        const val LEGACY_REFRESH_MS = 500L
    }
}

/**
 * Даже после принятого запроса Telecom у исходящего звонка режимом может владеть AudioSwitch (ERR-0214).
 * Согласуем выбор с ним. При удержании или отказе Connection не пытаемся обойти Telecom.
 */
internal fun requestGroupRoute(accepted: Boolean?, selectInRoom: () -> Boolean): Boolean = when (accepted) {
    false -> false
    null -> selectInRoom()
    true -> {
        selectInRoom()
        true
    }
}

/** При отключении гарнитуры выбираем доступный личный выход. У планшета его может не быть. */
internal fun speakerTarget(
    current: AudioEndpointKind,
    previous: AudioEndpointKind?,
    available: List<AudioEndpointKind>,
): AudioEndpointKind? {
    if (current != AudioEndpointKind.BUILTIN_SPEAKER) {
        return AudioEndpointKind.BUILTIN_SPEAKER.takeIf { it in available }
    }
    // Не выбирать A2DP, микрофон или неизвестное устройство как разговорный выход.
    val personal = listOf(
        AudioEndpointKind.WIRED_HEADSET,
        AudioEndpointKind.BLUETOOTH_SCO,
        AudioEndpointKind.BUILTIN_EARPIECE,
    )
    return previous?.takeIf { it in personal && it in available } ?: personal.firstOrNull { it in available }
}
