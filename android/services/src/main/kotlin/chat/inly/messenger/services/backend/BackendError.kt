/*
 * BackendError.kt
 * Inly Android · Services · Сервер Inly
 *
 * Что делает: описывает, чем может закончиться неудачный запрос к серверу Inly: нет сети, отказ сервера, непонятный
 * ответ.
 * Зачем: исключения ввода-вывода ловятся в клиенте и превращаются в эти значения (.tech/conventions.md §3); какой
 * текст показать — решают Display-файлы экранов по коду ошибки.
 * Связи: возвращает BackendClient внутри BackendResult.Failure; код отказа — BackendErrorCode.
 */

package chat.inly.messenger.services.backend

/** Ошибка запроса к серверу Inly. */
public sealed interface BackendError {
    /** Запрос не дошёл до сервера или ответ не пришёл: нет сети, таймаут, неверный адрес. */
    public data object Network : BackendError

    /** Сервер ответил успехом, но тело ответа не разобрать. */
    public data object Malformed : BackendError

    /**
     * Сервер отказал.
     *
     * @property status HTTP-статус ответа.
     * @property code машиночитаемый код отказа; `null` — кода нет или он неизвестен этой версии приложения.
     * @property message русский текст сервера — для журнала, пользователю не показывается.
     * @property retryAfterSeconds через сколько секунд повторить (`retry_after_s`: «Сейчас много звонков»); `null` —
     * не прислано.
     * @property mismatch у `devices_mismatch` группы — у кого не хватает конвертов и чьи лишние; `null` — не прислано.
     */
    public data class Http(
        val status: Int,
        val code: BackendErrorCode?,
        val message: String,
        val retryAfterSeconds: Int? = null,
        val mismatch: DevicesMismatch? = null,
    ) : BackendError
}

/**
 * Расхождение конвертов группы с составом, который ждёт сервер (`devices_mismatch`, protocol/groups.md).
 *
 * @property missing участники, которым не хватает хотя бы одного конверта.
 * @property extra лишние конверты: участник → номера устройств.
 */
public data class DevicesMismatch(val missing: Set<String>, val extra: Map<String, Set<Int>>) {
    /**
     * Кого сервер не считает адресатами вовсе: лишние все их конверты из [sent] (участник → номера устройств)
     * и ни одного недостающего. Сменивший устройство есть и в [missing], поэтому остаётся (ADR-109, ERR-0372).
     */
    public fun outsiders(sent: Map<String, Set<Int>>): Set<String> =
        sent.filter { (member, devices) -> member !in missing && extra[member].orEmpty().containsAll(devices) }.keys
}
