/*
 * LocationSource.kt
 * Inly Android · Services · Геопозиция
 *
 * Что делает: источник точек телефона: разрешение, включена ли геопозиция в системе и поток точек.
 * Зачем: правила трансляции проверяются тестом без Android; десктоп источника не имеет (C-0118, ADR-105).
 * Связи: реализация — AndroidLocationSource; пользуются LiveLocationController и экран «Геопозиция».
 */

package chat.inly.messenger.services.location

import kotlinx.coroutines.flow.Flow

/** Что разрешил человек. */
public enum class LocationAccess {
    /** Ничего. */
    NONE,

    /** Приблизительная геопозиция. */
    APPROXIMATE,

    /** Точная геопозиция. */
    PRECISE,
}

/**
 * Точка телефона.
 *
 * @property latitude широта.
 * @property longitude долгота.
 * @property accuracy радиус точности, метры.
 * @property at когда получена, секунды Unix.
 */
public data class LocationFix(val latitude: Double, val longitude: Double, val accuracy: Int?, val at: Long)

/** Источник точек. */
public interface LocationSource {
    /** Разрешение сейчас. */
    public fun access(): LocationAccess

    /** Геопозиция включена в системе. */
    public fun isEnabled(): Boolean

    /** Точки не чаще [intervalMillis]; поток живёт, пока его слушают. Без разрешения — пустой. */
    public fun fixes(intervalMillis: Long): Flow<LocationFix>
}
