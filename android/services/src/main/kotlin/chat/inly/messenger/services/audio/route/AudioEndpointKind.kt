/*
 * AudioEndpointKind.kt
 * Inly Android · Services · Маршруты звука
 *
 * Что делает: называет виды звуковых устройств, которые различает приложение.
 * Зачем: остальной код не знает числовых типов Android и проверяется без телефона.
 * Связи: поле AudioEndpoint; по видам выбирает устройства AudioRouteSelector.
 */

package chat.inly.messenger.services.audio.route

import android.media.AudioDeviceInfo

/** Вид звуковой точки. */
public enum class AudioEndpointKind {
    /** Громкий динамик телефона. */
    BUILTIN_SPEAKER,

    /** Разговорный динамик у уха. */
    BUILTIN_EARPIECE,

    /** Встроенный микрофон телефона. */
    BUILTIN_MICROPHONE,

    /** Bluetooth-гарнитура в режиме разговора (HFP/SCO): звук в обе стороны. */
    BLUETOOTH_SCO,

    /** Bluetooth в режиме музыки (A2DP): только вывод, микрофона нет. */
    BLUETOOTH_A2DP,

    /** Гарнитура Bluetooth LE Audio: звук в обе стороны. */
    BLE_HEADSET,

    /** Проводная гарнитура с микрофоном. */
    WIRED_HEADSET,

    /** Проводные наушники без микрофона. */
    WIRED_HEADPHONES,

    /** USB-гарнитура. */
    USB_HEADSET,

    /** Всё остальное: телевизор, машина, слуховой аппарат. */
    OTHER,
    ;

    /** Перевод типов Android в виды точек. */
    public companion object {
        /** Переводит `AudioDeviceInfo.getType()` в вид точки; незнакомый тип — [OTHER]. */
        public fun fromDeviceType(type: Int): AudioEndpointKind = when (type) {
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> BUILTIN_SPEAKER
            AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> BUILTIN_EARPIECE
            AudioDeviceInfo.TYPE_BUILTIN_MIC -> BUILTIN_MICROPHONE
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> BLUETOOTH_SCO
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> BLUETOOTH_A2DP
            AudioDeviceInfo.TYPE_BLE_HEADSET -> BLE_HEADSET
            AudioDeviceInfo.TYPE_WIRED_HEADSET -> WIRED_HEADSET
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> WIRED_HEADPHONES
            AudioDeviceInfo.TYPE_USB_HEADSET -> USB_HEADSET
            else -> OTHER
        }
    }
}
