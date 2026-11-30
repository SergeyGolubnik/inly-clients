/*
 * MemoryAvatarFiles.kt
 * Inly Android · Services · Тесты · Общение
 *
 * Что делает: хранит файлы фото в памяти для тестов фото профиля.
 * Зачем: тест BackendAvatarService проверяет, что именно легло на диск, без настоящих файлов.
 * Связи: реализует AvatarFiles; используют тесты фото.
 */

package chat.inly.messenger.services.communication

/** Файлы фото в памяти. */
internal class MemoryAvatarFiles : AvatarFiles {
    /** Своё фото. */
    var mine: ByteArray? = null

    /** Фото контактов: id → (версия, байты). */
    val contacts = mutableMapOf<String, Pair<Int, ByteArray>>()

    /** Своё фото. */
    override suspend fun readMine(): ByteArray? = mine

    /** Запись своего фото. */
    override suspend fun writeMine(jpeg: ByteArray) {
        mine = jpeg
    }

    /** Удаление своего фото. */
    override suspend fun deleteMine() {
        mine = null
    }

    /** Фото контакта, если версия совпала. */
    override suspend fun readContact(id: String, version: Int): ByteArray? =
        contacts[id]?.takeIf { it.first == version }?.second

    /** Запись фото контакта вместо прежней версии. */
    override suspend fun writeContact(id: String, version: Int, jpeg: ByteArray) {
        contacts[id] = version to jpeg
    }

    /** Удаление всего. */
    override suspend fun clear() {
        mine = null
        contacts.clear()
    }
}
