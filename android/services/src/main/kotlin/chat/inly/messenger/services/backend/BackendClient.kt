/*
 * BackendClient.kt
 * Inly Android · Services · Сервер Inly
 *
 * Что делает: описывает клиент сервера Inly — запросы от имени этого устройства.
 * Зачем: сервисы и движки работают с интерфейсом, а тесты — с фейком; регистрация устройства скрыта внутри:
 * любой запрос сам получает токен устройства, если его ещё нет.
 * Связи: реализация — HttpBackendClient; пользуются WalletService и, с Фазы 3, движки разговора и перевода.
 * Контракт сервера — GlassesVoice `backend/API.md`. Журнал, пуши и удаление данных добавляются в своих фазах.
 */

package chat.inly.messenger.services.backend

/** Клиент сервера Inly. */
public interface BackendClient {
    /** «Удалить мои данные»: сервер стирает данные устройства; успех — `Success(Unit)`. */
    public suspend fun deleteDevice(): BackendResult<Unit>
}
