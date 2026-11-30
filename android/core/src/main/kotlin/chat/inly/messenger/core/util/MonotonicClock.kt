/*
 * MonotonicClock.kt
 * Inly Android · Core · Утилиты
 *
 * Что делает: отдаёт монотонное время Android.
 * Зачем: боевая реализация Clock для длительностей, таймаутов и замеров звука.
 * Связи: создаёт AppContainer; потребители получают её как Clock через конструктор.
 */

package chat.inly.messenger.core.util

import android.os.SystemClock

/** Боевые часы на `SystemClock.elapsedRealtimeNanos()`. */
public class MonotonicClock : Clock {
    /** Наносекунды с загрузки устройства; идут и во сне, назад не возвращаются. */
    override fun nowNanos(): Long = SystemClock.elapsedRealtimeNanos()
}
