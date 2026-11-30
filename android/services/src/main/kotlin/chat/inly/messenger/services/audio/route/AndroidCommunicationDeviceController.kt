/*
 * AndroidCommunicationDeviceController.kt
 * Inly Android · Services · Маршруты звука
 *
 * Что делает: включает режим связи и устройство связи: на Android 12+ — setCommunicationDevice, раньше — SCO.
 * Зачем: боевая реализация CommunicationDeviceController.
 * Связи: создаёт ServicesGraph; использует AudioManager. Ветка для Android 10–11 на телефоне не проверялась —
 * проверка входит в docs/DeviceChecklist.md, «Разговор» (Фаза 3).
 */

package chat.inly.messenger.services.audio.route

import android.content.Context
import android.content.IntentFilter
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import androidx.annotation.RequiresApi
import chat.inly.messenger.core.logging.AppLog
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Устройство связи через `AudioManager`.
 *
 * @property context контекст приложения; нужен только старым Android, чтобы узнать состояние SCO.
 * @property audioManager системная служба звука.
 */
internal class AndroidCommunicationDeviceController(
    private val context: Context,
    private val audioManager: AudioManager,
) : CommunicationDeviceController {
    /**
     * Сначала режим связи, потом устройство, потом ожидание.
     *
     * Порядок — урок iOS: смена режима после выбора устройства сбрасывает маршрут.
     */
    override suspend fun select(endpoint: AudioEndpoint): Boolean {
        // Устройство Android для этой точки; если его уже отключили, включать нечего.
        val device = audioManager.deviceOf(endpoint) ?: return false
        audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
        // Включился ли маршрут: при звонке через Telecom — его соединением, иначе способ зависит от версии Android.
        val viaTelecom = TelecomAudioRoute.request?.invoke(endpoint.kind) == true
        val linked = if (viaTelecom) {
            awaitTelecom(device)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            selectModern(device)
        } else {
            selectLegacy(endpoint)
        }
        if (!linked) {
            AppLog.note("устройство связи не включилось: ${endpoint.kind}")
        }
        return linked
    }

    /** Снимает устройство связи и возвращает обычный режим звука. */
    override fun clear() {
        // Сначала снимается устройство связи, потом возвращается обычный режим — обратный порядок к select.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            audioManager.clearCommunicationDevice()
        } else {
            clearLegacy()
        }
        audioManager.mode = AudioManager.MODE_NORMAL
    }

    /** Telecom переключает маршрут сам: ждём, пока система назовёт устройство текущим (до Android 12 — верим сразу). */
    private suspend fun awaitTelecom(device: AudioDeviceInfo): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val linked = withTimeoutOrNull(LINK_TIMEOUT_MILLIS) {
            while (audioManager.communicationDevice?.type != device.type) {
                delay(LINK_POLL_MILLIS)
            }
            true
        }
        return linked ?: false
    }

    /** Android 12+: просит устройство связи и ждёт, пока система назовёт его текущим. */
    @RequiresApi(Build.VERSION_CODES.S)
    private suspend fun selectModern(device: AudioDeviceInfo): Boolean {
        // Приняла ли система просьбу; сам маршрут включается позже.
        val accepted = try {
            audioManager.setCommunicationDevice(device)
        } catch (expected: IllegalArgumentException) {
            // Устройство не годится для связи: система отвечает исключением, для нас это обычный отказ.
            false
        }
        if (!accepted) return false
        // Ожидание: система называет устройство текущим, только когда связь действительно установлена.
        val linked = withTimeoutOrNull(LINK_TIMEOUT_MILLIS) {
            while (audioManager.communicationDevice?.id != device.id) {
                delay(LINK_POLL_MILLIS)
            }
            true
        }
        return linked ?: false
    }

    /** Android 10–11: Bluetooth включается через SCO, динамик — через громкую связь. */
    @Suppress("DEPRECATION") // до Android 12 другого способа выбрать маршрут связи нет
    private suspend fun selectLegacy(endpoint: AudioEndpoint): Boolean {
        // Не Bluetooth: динамик включается громкой связью, остальное система выбирает сама.
        if (endpoint.kind != AudioEndpointKind.BLUETOOTH_SCO) {
            audioManager.isSpeakerphoneOn = endpoint.kind == AudioEndpointKind.BUILTIN_SPEAKER
            return true
        }
        audioManager.startBluetoothSco()
        audioManager.isBluetoothScoOn = true
        // Ожидание: соединение SCO поднимается не сразу.
        val linked = withTimeoutOrNull(LINK_TIMEOUT_MILLIS) {
            while (!isLegacyScoConnected()) {
                delay(LINK_POLL_MILLIS)
            }
            true
        }
        return linked ?: false
    }

    /** Android 10–11: выключает SCO и громкую связь. */
    @Suppress("DEPRECATION") // пара к selectLegacy
    private fun clearLegacy() {
        audioManager.stopBluetoothSco()
        audioManager.isBluetoothScoOn = false
        audioManager.isSpeakerphoneOn = false
    }

    /** Android 10–11: соединение SCO установлено — по последнему липкому оповещению системы. */
    @Suppress("DEPRECATION") // пара к selectLegacy
    private fun isLegacyScoConnected(): Boolean {
        // Последнее липкое оповещение о состоянии SCO: читается без регистрации приёмника.
        val sticky = context.registerReceiver(null, IntentFilter(AudioManager.ACTION_SCO_AUDIO_STATE_UPDATED))
        // Состояние соединения из оповещения; оповещения ещё не было — считаем, что связи нет.
        val state = sticky?.getIntExtra(AudioManager.EXTRA_SCO_AUDIO_STATE, AudioManager.SCO_AUDIO_STATE_DISCONNECTED)
        return state == AudioManager.SCO_AUDIO_STATE_CONNECTED
    }

    /** Времена ожидания маршрута. */
    private companion object {
        /** Сколько ждать включения маршрута: соединение SCO поднимается до нескольких секунд. */
        const val LINK_TIMEOUT_MILLIS = 6_000L

        /** Как часто спрашивать систему, включился ли маршрут. */
        const val LINK_POLL_MILLIS = 50L
    }
}
