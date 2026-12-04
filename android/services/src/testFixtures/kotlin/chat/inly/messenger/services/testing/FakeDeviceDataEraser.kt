/*
 * FakeDeviceDataEraser.kt
 * Inly Android · Services · Общие фейки для тестов
 *
 * Что делает: «Удалить мои данные» в памяти: заданный итог и счёт обращений.
 * Зачем: Настройки проверяются без сервера и без диска.
 * Связи: подменяет DeviceDataEraser; боевая реализация — StoredDeviceDataEraser.
 */

package chat.inly.messenger.services.testing

import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.backend.DeviceDataEraser

/**
 * Удаление данных в памяти.
 *
 * @property result итог стирания; по умолчанию — удалено.
 */
public class FakeDeviceDataEraser(
    public var result: BackendResult<Unit> = BackendResult.Success(Unit),
) : DeviceDataEraser {
    /** Сколько раз стирали. */
    public var eraseCalls: Int = 0
        private set

    /** Сколько раз стирали только телефон. */
    public var eraseLocalCalls: Int = 0
        private set

    /** Считает стирание телефона. */
    override suspend fun eraseLocal() {
        eraseLocalCalls += 1
    }

    /** Отдаёт заданный итог. */
    override suspend fun erase(): BackendResult<Unit> {
        eraseCalls += 1
        return result
    }
}
