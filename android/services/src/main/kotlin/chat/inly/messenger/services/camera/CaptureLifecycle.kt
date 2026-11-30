/*
 * CaptureLifecycle.kt
 * Inly Android · Services · Камера
 *
 * Что делает: даёт CameraX жизненный цикл одного снимка: камера открывается на время снимка и закрывается сразу
 * после него.
 * Зачем: жизненный цикл процесса останавливается, когда экран погас, а ассистент «смотрит» и с выключенным экраном
 * (сервис разговора с типом `camera`); свой цикл не зависит от экрана и не держит камеру между снимками.
 * Связи: создаёт PhoneCameraSource на каждый снимок; менять состояние — только на главном потоке.
 */

package chat.inly.messenger.services.camera

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry

/** Жизненный цикл одного снимка. */
internal class CaptureLifecycle : LifecycleOwner {
    /** Состояние цикла. */
    private val registry = LifecycleRegistry(this)

    /** Цикл для CameraX. */
    override val lifecycle: Lifecycle
        get() = registry

    /** Камера может работать. */
    fun open() {
        registry.currentState = Lifecycle.State.RESUMED
    }

    /** Снимок сделан или отменён: CameraX закрывает камеру. */
    fun close() {
        registry.currentState = Lifecycle.State.DESTROYED
    }
}
