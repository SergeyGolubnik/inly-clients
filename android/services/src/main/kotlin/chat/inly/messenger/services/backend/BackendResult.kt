/*
 * BackendResult.kt
 * Inly Android · Services · Сервер Inly
 *
 * Что делает: описывает итог запроса к серверу Inly: значение или ошибка.
 * Зачем: клиент не бросает исключений наружу — вызывающий код обязан разобрать оба исхода.
 * Связи: возвращает BackendClient; ошибка — BackendError.
 */

package chat.inly.messenger.services.backend

/** Итог запроса к серверу. */
public sealed interface BackendResult<out T> {
    /**
     * Запрос удался.
     *
     * @property value разобранный ответ.
     */
    public data class Success<T>(val value: T) : BackendResult<T>

    /**
     * Запрос не удался.
     *
     * @property error причина.
     */
    public data class Failure(val error: BackendError) : BackendResult<Nothing>
}

/** Преобразует значение удачного итога; ошибка проходит без изменений. */
internal inline fun <T, R> BackendResult<T>.map(transform: (T) -> R): BackendResult<R> = when (this) {
    is BackendResult.Success -> BackendResult.Success(transform(value))
    is BackendResult.Failure -> this
}
