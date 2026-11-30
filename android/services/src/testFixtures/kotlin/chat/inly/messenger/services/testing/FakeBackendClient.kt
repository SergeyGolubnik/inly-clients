/*
 * FakeBackendClient.kt
 * Inly Android · Services · Общие фейки для тестов
 *
 * Что делает: отвечает на запросы клиента сервера заданным итогом и считает обращения.
 * Зачем: «Удалить мои данные» проверяется без сети и без транспорта.
 * Связи: подменяет BackendClient; боевая реализация — HttpBackendClient.
 */

package chat.inly.messenger.services.testing

import chat.inly.messenger.services.backend.BackendClient
import chat.inly.messenger.services.backend.BackendResult

/**
 * Клиент сервера в памяти.
 *
 * @property deleteResult итог «Удалить мои данные»; по умолчанию — удалено.
 */
public class FakeBackendClient(
    public var deleteResult: BackendResult<Unit> = BackendResult.Success(Unit),
) : BackendClient {
    /** Сколько раз просили удалить данные. */
    public var deleteCalls: Int = 0
        private set

    /** Отдаёт заданный итог. */
    override suspend fun deleteDevice(): BackendResult<Unit> {
        deleteCalls += 1
        return deleteResult
    }
}
