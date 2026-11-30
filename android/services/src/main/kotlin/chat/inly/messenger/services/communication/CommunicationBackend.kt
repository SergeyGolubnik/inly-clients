/*
 * CommunicationBackend.kt
 * Inly Android · Services · Общение · Сервер
 *
 * Что делает: описывает маршруты сервера «Общения», которые нужны блоку D: приглашения и ссылки, контакты и блоки.
 * Фото профиля — отдельный интерфейс AvatarBackend.
 * Зачем: CommunicationService работает с интерфейсом, а тесты — с фейком; HTTP, токен устройства и повтор после 401
 * остаются в HttpBackendClient.
 * Связи: реализует HttpCommunicationBackend; пользуется BackendCommunicationService; контракт — GlassesVoice
 * `backend/API.md`, «Приглашения и ссылки», «Контакты и блоки». Аналог на iOS — CommunicationBackendProviding.
 */

package chat.inly.messenger.services.communication

import chat.inly.messenger.models.communication.ActiveInvite
import chat.inly.messenger.models.communication.BlockRecord
import chat.inly.messenger.models.communication.Contact
import chat.inly.messenger.models.communication.InviteTicket
import chat.inly.messenger.models.communication.LinkInfo
import chat.inly.messenger.models.communication.RedeemResult
import chat.inly.messenger.services.backend.BackendResult

/** Приглашения, контакты и блоки на сервере. */
@Suppress("TooManyFunctions") // приглашения, контакты, блоки и фото — один сервер «Общения»
internal interface CommunicationBackend {
    /** Новый код контакта: [language] — свой язык, [label] — имя пригласившего. */
    suspend fun createInvite(language: String, label: String?): BackendResult<InviteTicket>

    /** Действующие приглашения устройства: не отозваны, не истекли, не погашены; новые сверху. */
    suspend fun listInvites(): BackendResult<List<ActiveInvite>>

    /** Отзывает свой код [code]. */
    suspend fun revokeInvite(code: String): BackendResult<Unit>

    /** Гасит чужой код [code]: контакт появляется у обоих. */
    suspend fun redeem(code: String): BackendResult<RedeemResult>

    /** Состояние ссылки [code] для этого устройства; вид новее приложения — отказ `Malformed`. */
    suspend fun link(code: String): BackendResult<LinkInfo>

    /** Контакты устройства. */
    suspend fun contacts(): BackendResult<List<Contact>>

    /** Меняет «Без звука» ([muted]) у контакта [id]; `null` — не менять. */
    suspend fun updateContact(id: String, muted: Boolean?): BackendResult<Unit>

    /** Удаляет свою строку контакта [id]. */
    suspend fun deleteContact(id: String): BackendResult<Unit>

    /** Блокирует ([blocked] = `true`) или разблокирует контакт [id]. */
    suspend fun setBlocked(id: String, blocked: Boolean): BackendResult<Unit>

    /** Блоки устройства: контакты и гости. */
    suspend fun blocks(): BackendResult<List<BlockRecord>>

    /** Снимает блок [blockId]. */
    suspend fun unblock(blockId: String): BackendResult<Unit>
}
