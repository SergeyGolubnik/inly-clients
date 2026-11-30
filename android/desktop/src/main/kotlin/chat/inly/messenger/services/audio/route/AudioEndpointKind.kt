// Двойник Android-файла services/audio/route/AudioEndpointKind.kt для десктопа (C-0027 Ф4): те же значения,
// без разбора типов android.media.AudioDeviceInfo. Список значений менять вместе с Android-файлом.
package chat.inly.messenger.services.audio.route

/** Вид устройства звука. */
public enum class AudioEndpointKind {
    BUILTIN_SPEAKER,
    BUILTIN_EARPIECE,
    BUILTIN_MICROPHONE,
    BLUETOOTH_SCO,
    BLUETOOTH_A2DP,
    BLE_HEADSET,
    WIRED_HEADSET,
    WIRED_HEADPHONES,
    USB_HEADSET,
    OTHER,
}
