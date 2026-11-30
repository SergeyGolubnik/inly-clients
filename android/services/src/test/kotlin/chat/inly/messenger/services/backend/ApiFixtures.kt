/*
 * ApiFixtures.kt
 * Inly Android · Services · Тесты · Контракт сервера
 *
 * Что делает: читает примеры JSON контракта сервера из ресурсов тестов (`api-fixtures/<имя>.json`).
 * Зачем: примеры приходят из GlassesVoice `backend/API.md` скриптом `scripts/api-fixtures-sync.py`, а не пишутся
 * руками в тестах: DTO проверяются на том, что сервер действительно присылает.
 * Связи: используют BackendDtoTest и HttpBackendClientTest.
 */

package chat.inly.messenger.services.backend

/** Примеры JSON контракта сервера. */
internal object ApiFixtures {
    /** Текст примера [name]; отсутствие файла — ошибка теста с подсказкой, как его получить. */
    fun read(name: String): String {
        // Поток ресурса теста; его нет, если фикстуры не перенесены скриптом.
        val stream = checkNotNull(javaClass.getResourceAsStream("/api-fixtures/$name.json")) {
            "нет фикстуры `$name`: запустите python3 scripts/api-fixtures-sync.py"
        }
        return stream.bufferedReader().use { it.readText() }
    }
}
