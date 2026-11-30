/*
 * FakePushBackend.kt
 * Inly Android · Services · Тесты · Пуши
 *
 * Что делает: сервер пушей в памяти: записывает профили и касания, отвечает тем, что задал тест.
 * Зачем: сервис пушей и касания проверяются без сети: тест видит, что и сколько раз ушло бы на сервер.
 * Связи: подменяет PushBackend в StoredPushServiceTest и BackendPushTapsTest.
 */

package chat.inly.messenger.services.push

import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.backend.dto.PushRegisterRequest

/** Сервер пушей теста. */
internal class FakePushBackend : PushBackend {
    /** Профили по порядку отправки. */
    val profiles: MutableList<PushRegisterRequest> = mutableListOf()

    /** Идентификаторы отправок, касания которых отмечены. */
    val opened: MutableList<String> = mutableListOf()

    /** Ответ на профиль. */
    var registerResult: BackendResult<Unit> = BackendResult.Success(Unit)

    /** Записывает профиль. */
    override suspend fun registerPush(profile: PushRegisterRequest): BackendResult<Unit> {
        profiles += profile
        return registerResult
    }

    /** Записывает касание; открытие засчитано. */
    override suspend fun pushOpened(sendId: String): BackendResult<Boolean> {
        opened += sendId
        return BackendResult.Success(true)
    }
}
