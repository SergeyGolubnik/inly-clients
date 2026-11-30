/*
 * CallTuning.kt
 * Inly Android · Services · Звонки
 *
 * Что делает: числа звонка в одном месте — протокол сокета сигналинга, паузы переподключения, опросы сервера, субтитры.
 * Зачем: значения подобраны на iPhone (план «Общение» §4.2, §4.4, §4.8) и проверены приёмкой; править их нужно здесь,
 * а не по коду.
 * Связи: читают CallSignalClient, CallEngineMedia, LiveCallEngine.
 * Аналог на iOS — CallTuning.swift.
 */

package chat.inly.messenger.services.call

/** Числа звонка. */
internal object CallTuning {
    /** Полсекунды, мс. */
    private const val HALF_SECOND = 500L

    /** Секунда, мс. */
    private const val SECOND = 1_000L

    /** Две секунды, мс. */
    private const val TWO_SECONDS = 2_000L

    /** Четыре секунды, мс. */
    private const val FOUR_SECONDS = 4_000L

    /** Подпротокол реле (первый в `Sec-WebSocket-Protocol`, вторым идёт токен устройства). */
    const val RELAY_PROTOCOL = "inly-call-v1"

    /** Паузы перед попытками переподключения к реле, мс: 0,5 / 1 / 2 / 4, дальше — по 4 с. */
    val RECONNECT_DELAYS_MILLIS: List<Long> = listOf(HALF_SECOND, SECOND, TWO_SECONDS, FOUR_SECONDS)

    /** Сколько пытаться переподключиться, мс — как `CALL_RECONNECT_GRACE_S` на сервере. */
    const val RECONNECT_GRACE_MILLIS = 30_000L

    /** Проверка связи сокета, секунды: без неё обрыв без закрытия виден только через минуты. */
    const val PING_INTERVAL_SECONDS = 20L

    /** Срок подключения к реле, секунды. */
    const val CONNECT_TIMEOUT_SECONDS = 15L

    /** Опрос сервера, пока входящий звонит или связь восстанавливается, мс (ERR-0203 iOS). */
    const val POLL_MILLIS = 2_000L

    /** Субтитры: пауза в кусках, после которой строка закрывается, мс. */
    const val SUBTITLE_FINAL_AFTER_MILLIS = 1_500

    /** Субтитры: пауза в кусках, после которой кусок считается новым сегментом (пробел на стыке слов), мс. */
    const val SUBTITLE_SEGMENT_GAP_MILLIS = 600

    /** Субтитров в списке экрана не больше. */
    const val SUBTITLES_KEPT = 50
}
