/*
 * BackendClient.kt
 * Inly Android · Services · Сервер Inly
 *
 * Что делает: описывает клиент сервера Inly — запросы от имени этого устройства.
 * Зачем: удалить можно только существующую учётную запись, регистрироваться для этого нельзя.
 * Связи: HttpBackendClient, StoredDeviceDataEraser, POST /v1/delete.
 */

package chat.inly.messenger.services.backend

/** Клиент сервера Inly. */
public interface BackendClient {
    /** «Удалить мои данные»: сервер стирает данные устройства; успех — `Success(Unit)`. */
    public suspend fun deleteDevice(): BackendResult<Unit>
}
