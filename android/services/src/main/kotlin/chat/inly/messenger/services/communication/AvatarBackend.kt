/*
 * AvatarBackend.kt
 * Inly Android · Services · Общение · Фото профиля
 *
 * Что делает: описывает маршруты фото профиля на сервере: версия, своё фото, загрузка, удаление, фото контакта.
 * Зачем: BackendAvatarService работает с интерфейсом, а тесты — с фейком; HTTP и токен — в HttpBackendClient.
 * Связи: реализует HttpAvatarBackend; контракт — GlassesVoice `backend/API.md`, «Фото профиля». Аналог на iOS —
 * AvatarBackendProviding.
 */

package chat.inly.messenger.services.communication

import chat.inly.messenger.services.backend.BackendResult

/** Фото профиля на сервере. */
internal interface AvatarBackend {
    /** Версия своего фото на сервере; `null` — фото нет. */
    suspend fun profileAvatarVersion(): BackendResult<Int?>

    /** Своё фото JPEG; `null` — на сервере его нет (после переустановки). */
    suspend fun myAvatar(): BackendResult<ByteArray?>

    /** Загружает своё фото [jpeg]; возвращает новую версию. */
    suspend fun uploadAvatar(jpeg: ByteArray): BackendResult<Int?>

    /** Убирает своё фото. */
    suspend fun deleteAvatar(): BackendResult<Unit>

    /** Фото контакта [id] JPEG; `null` — фото нет. */
    suspend fun contactAvatar(id: String): BackendResult<ByteArray?>
}
