/*
 * AndroidAudioRouting.kt
 * Inly Android · Services · Маршруты звука
 *
 * Что делает: читает список звуковых устройств у системы и отдаёт его приложению.
 * Зачем: боевая реализация AudioRouting; вся логика выбора вынесена в AudioRouteSelector.
 * Связи: создаёт ServicesGraph; использует AudioManager, AudioDeviceMapping и AudioRouteSelector.
 */

package chat.inly.messenger.services.audio.route

import android.media.AudioManager

/**
 * Звуковые устройства телефона через `AudioManager`.
 *
 * @property audioManager системная служба звука.
 */
internal class AndroidAudioRouting(private val audioManager: AudioManager) : AudioRouting {
    /** Выходы из системного списка устройств. */
    override fun outputs(): List<AudioEndpoint> =
        audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).map { it.toEndpoint() }

    /** Входы из системного списка устройств. */
    override fun inputs(): List<AudioEndpoint> =
        audioManager.getDevices(AudioManager.GET_DEVICES_INPUTS).map { it.toEndpoint() }

    /** Гарнитура по правилам AudioRouteSelector. */
    override fun headset(): AudioHeadset? = AudioRouteSelector.headset(outputs(), inputs())

    /** Громкий динамик телефона. */
    override fun builtInSpeaker(): AudioEndpoint? = AudioRouteSelector.builtInSpeaker(outputs())

    /** Нижний встроенный микрофон. */
    override fun builtInMicrophone(): AudioEndpoint? = AudioRouteSelector.builtInMicrophone(inputs())
}
