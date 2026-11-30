/*
 * AudioEndpointKindTest.kt
 * Inly Android · Services · Тесты маршрутов звука
 *
 * Что делает: проверяет перевод типов устройств Android в виды звуковых точек.
 * Зачем: ошибка в таблице типов превращает гарнитуру в «другое устройство» и выключает её поддержку.
 * Связи: проверяет AudioEndpointKind.fromDeviceType.
 */

package chat.inly.messenger.services.audio.route

import android.media.AudioDeviceInfo
import org.junit.Assert.assertEquals
import org.junit.Test

/** Тесты таблицы типов устройств. */
class AudioEndpointKindTest {
    /** Каждый известный тип Android переводится в свой вид. */
    @Test
    fun knownTypesAreMapped() {
        // Таблица соответствия: тип устройства Android → вид точки в приложении.
        val expected = mapOf(
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER to AudioEndpointKind.BUILTIN_SPEAKER,
            AudioDeviceInfo.TYPE_BUILTIN_EARPIECE to AudioEndpointKind.BUILTIN_EARPIECE,
            AudioDeviceInfo.TYPE_BUILTIN_MIC to AudioEndpointKind.BUILTIN_MICROPHONE,
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO to AudioEndpointKind.BLUETOOTH_SCO,
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP to AudioEndpointKind.BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLE_HEADSET to AudioEndpointKind.BLE_HEADSET,
            AudioDeviceInfo.TYPE_WIRED_HEADSET to AudioEndpointKind.WIRED_HEADSET,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES to AudioEndpointKind.WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_USB_HEADSET to AudioEndpointKind.USB_HEADSET,
        )

        // Каждая строка таблицы проверяется отдельно.
        for ((type, kind) in expected) {
            assertEquals(kind, AudioEndpointKind.fromDeviceType(type))
        }
    }

    /** Незнакомый тип — «другое устройство», а не падение. */
    @Test
    fun unknownTypeIsOther() {
        // Настоящий, но не нужный приложению тип (HDMI) и число, которого среди типов нет.
        assertEquals(AudioEndpointKind.OTHER, AudioEndpointKind.fromDeviceType(AudioDeviceInfo.TYPE_HDMI))
        assertEquals(AudioEndpointKind.OTHER, AudioEndpointKind.fromDeviceType(Int.MIN_VALUE))
    }
}
