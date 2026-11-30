/*
 * AvatarFiles.kt
 * Inly Android · Services · Общение · Фото профиля
 *
 * Что делает: описывает файлы фото на телефоне: своё и по одному на контакта (последняя версия).
 * Зачем: фото контакта скачивается один раз на версию; своё восстанавливается без сети. Файлы лежат в папке
 * приложения, из резервных копий исключены (dataExtractionRules) и стираются с «Удалить мои данные».
 * Связи: реализует FileAvatarFiles; пользуется BackendAvatarService.
 */

package chat.inly.messenger.services.communication

/** Файлы фото профиля. */
internal interface AvatarFiles {
    /** Своё фото; `null` — файла нет. */
    suspend fun readMine(): ByteArray?

    /** Сохраняет своё фото. */
    suspend fun writeMine(jpeg: ByteArray)

    /** Удаляет своё фото. */
    suspend fun deleteMine()

    /** Фото контакта [id] версии [version]; `null` — нет файла этой версии. */
    suspend fun readContact(id: String, version: Int): ByteArray?

    /** Сохраняет фото контакта [id] версии [version], предыдущие версии удаляются. */
    suspend fun writeContact(id: String, version: Int, jpeg: ByteArray)

    /** Удаляет все фото. */
    suspend fun clear()
}
