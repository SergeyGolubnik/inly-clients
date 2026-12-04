/*
 * PreviewEraser.kt
 * Inly Android · Перенос на новый телефон · Превью · Стирание в памяти
 *
 * Что делает: «Удалить мои данные» в памяти для превью экрана старого телефона: ничего не удаляет.
 * Зачем: превью не трогают диск и сервер, а в :features нельзя брать фейки тестов (R6).
 * Связи: подставляется в превью TransferSendScreen вместо StoredDeviceDataEraser.
 */

package chat.inly.messenger.features.transfer.preview

import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.backend.DeviceDataEraser

/** Стирание данных в памяти для превью: ничего не удаляет. */
internal object PreviewEraser : DeviceDataEraser {
    /** «Удалить мои данные» в превью всегда удаётся. */
    override suspend fun erase(): BackendResult<Unit> = BackendResult.Success(Unit)

    /** Данные телефона в превью не стираются. */
    override suspend fun eraseLocal(): Unit = Unit
}
