/*
 * AudioRouting.kt
 * Inly Android · Services · Маршруты звука
 *
 * Что делает: показывает приложению звуковые устройства телефона: динамик, микрофон, гарнитуру.
 * Зачем: одно место, где решено, что считать гарнитурой; часы и браслеты ею не считаются (владелец, 19.09:
 * разговор не должен уходить на часы).
 * Связи: реализация — AndroidAudioRouting; правила выбора — AudioRouteSelector; аналог на iOS — AudioRouting.
 */

package chat.inly.messenger.services.audio.route

/** Звуковые устройства телефона глазами приложения. */
public interface AudioRouting {
    /** Все выходы, подключённые сейчас. */
    public fun outputs(): List<AudioEndpoint>

    /** Все входы, подключённые сейчас. */
    public fun inputs(): List<AudioEndpoint>

    /** Подключённая гарнитура с микрофоном; `null` — её нет. Очки Meta выбираются первыми (владелец, 18.09). */
    public fun headset(): AudioHeadset?

    /** Громкий динамик телефона. */
    public fun builtInSpeaker(): AudioEndpoint?

    /** Встроенный микрофон телефона; если их несколько — нижний, он ближе к говорящему. */
    public fun builtInMicrophone(): AudioEndpoint?
}
