/*
 * FakePushBackend.kt
 * Inly Android · Services · Тесты · Пуши
 *
 * Что делает: сервер пушей в памяти: записывает профили, отвечает тем, что задал тест.
 * Зачем: сервис пушей проверяется без сети: тест видит, что и сколько раз ушло бы на сервер.
 * Связи: подменяет PushBackend в StoredPushServiceTest.
 */

package chat.inly.messenger.services.push

import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.backend.dto.PushRegisterRequest

/** Сервер пушей теста. */
internal class FakePushBackend : PushBackend {
    /** Профили по порядку отправки. */
    val profiles: MutableList<PushRegisterRequest> = mutableListOf()

    /** Ответ на профиль. */
    var registerResult: BackendResult<Unit> = BackendResult.Success(Unit)

    /** Записывает профиль. */
    override suspend fun registerPush(profile: PushRegisterRequest): BackendResult<Unit> {
        profiles += profile
        return registerResult
    }
}
