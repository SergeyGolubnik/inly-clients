/*
 * AndroidAudioDeviceMonitor.kt
 * Inly Android · Services · Звук
 *
 * Что делает: превращает уведомления Android о подключении и отключении звуковых устройств в поток.
 * Зачем: колбэк системы живёт ровно столько, сколько поток собирают: подписка снимается сама, когда разговор
 * закончился (.tech/kotlin.md: колбэки Android → `callbackFlow` с `awaitClose`).
 * Связи: реализует AudioDeviceMonitor; пользуется LiveAudioPipeline.
 */

package chat.inly.messenger.services.audio

import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate

/**
 * Наблюдение за устройствами через `AudioManager`.
 *
 * @property audioManager системная служба звука.
 */
internal class AndroidAudioDeviceMonitor(private val audioManager: AudioManager) : AudioDeviceMonitor {
    /**
     * Уведомления «набор устройств изменился». Сразу после подписки система сообщает обо всех уже подключённых
     * устройствах — это тоже уведомление; получатель сам решает, изменилось ли что-то для него.
     */
    override fun changes(): Flow<Unit> = callbackFlow {
        // Колбэк системы: и подключение, и отключение — повод перечитать устройства.
        val callback = object : AudioDeviceCallback() {
            /** Устройства подключены. */
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
                trySend(Unit)
            }

            /** Устройства отключены. */
            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
                trySend(Unit)
            }
        }
        audioManager.registerAudioDeviceCallback(callback, Handler(Looper.getMainLooper()))
        awaitClose { audioManager.unregisterAudioDeviceCallback(callback) }
    }.conflate()
}
