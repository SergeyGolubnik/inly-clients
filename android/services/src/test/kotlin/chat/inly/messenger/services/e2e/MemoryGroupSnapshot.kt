/*
 * MemoryGroupSnapshot.kt
 * Inly Android · Services · Тесты
 *
 * Что делает: хранит снимок каталога тестовой группы между перезапусками.
 * Зачем: проверять офлайн-доступ независимо от диска и сервера.
 * Связи: GroupSealedTest, GroupDirectory.
 */

package chat.inly.messenger.services.e2e

import chat.inly.messenger.services.groups.GroupSnapshotFile

/** Снимок тестового каталога в памяти. */
internal class MemoryGroupSnapshot : GroupSnapshotFile {
    /** Последняя запись каталога. */
    private var text: String? = null

    /** Прочитать состояние после перезапуска. */
    override fun read(): String? = text

    /** Обновить снимок каталога. */
    override fun write(text: String) {
        this.text = text
    }
}
