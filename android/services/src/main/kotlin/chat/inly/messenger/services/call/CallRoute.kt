/*
 * CallRoute.kt
 * Inly Android · Services · Звонки
 *
 * Что делает: перечисляет, куда играет звонок: телефон у уха, громкий динамик, гарнитура.
 * Зачем: меню «Звук» в звонке (ERR-0208 iOS) — три пункта; выбор отражает настоящий маршрут, а не просьбу.
 * Связи: часть CallState и CallControl.SelectRoute; соответствует предпочтениям AudioInputPreference.
 */

package chat.inly.messenger.services.call

/** Маршрут звука звонка. */
public enum class CallRoute {
    /** Разговорный динамик у уха («Телефон»). */
    EARPIECE,

    /** Громкий динамик телефона. */
    SPEAKER,

    /** Гарнитура с микрофоном: проводная, Bluetooth, очки. */
    HEADSET,
}
