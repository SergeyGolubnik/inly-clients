/*
 * AudioDeviceMapping.kt
 * Inly Android · Services · Маршруты звука
 *
 * Что делает: переводит устройство Android в звуковую точку и находит устройство по точке.
 * Зачем: граница с Android в одном месте; дальше код работает со снимками AudioEndpoint.
 * Связи: используют AndroidAudioRouting и AndroidCommunicationDeviceController.
 */

package chat.inly.messenger.services.audio.route

import android.media.AudioDeviceInfo
import android.media.AudioManager

/** Снимок устройства Android в виде звуковой точки. */
internal fun AudioDeviceInfo.toEndpoint(): AudioEndpoint = AudioEndpoint(
    id = id,
    kind = AudioEndpointKind.fromDeviceType(type),
    name = productName?.toString().orEmpty(),
    address = address,
    isInput = isSource,
)

/** Устройство Android для звуковой точки; `null` — его успели отключить. */
internal fun AudioManager.deviceOf(endpoint: AudioEndpoint): AudioDeviceInfo? =
    getDevices(AudioManager.GET_DEVICES_INPUTS or AudioManager.GET_DEVICES_OUTPUTS)
        .firstOrNull { it.id == endpoint.id }
