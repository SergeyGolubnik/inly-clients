/*
 * FakeCommunicationBackend.kt
 * Inly Android · Services · Тесты · Общение
 *
 * Что делает: подменяет маршруты сервера «Общения» для тестов сервиса и фото: хранит контакты и фото в
 * памяти, записывает вызовы и отдаёт отказ, когда тест его задал.
 * Зачем: тесты BackendCommunicationService и BackendAvatarService не ходят в сеть и проверяют, что именно сервис
 * попросил у сервера.
 * Связи: реализует CommunicationBackend и AvatarBackend; используют BackendCommunicationServiceTest и
 * BackendAvatarServiceTest.
 */

package chat.inly.messenger.services.communication

import chat.inly.messenger.models.communication.ActiveInvite
import chat.inly.messenger.models.communication.BlockRecord
import chat.inly.messenger.models.communication.Contact
import chat.inly.messenger.models.communication.InviteTicket
import chat.inly.messenger.models.communication.LinkInfo
import chat.inly.messenger.models.communication.LinkKind
import chat.inly.messenger.models.communication.RedeemResult
import chat.inly.messenger.services.backend.BackendError
import chat.inly.messenger.services.backend.BackendResult

/** Сервер «Общения» в памяти. */
internal class FakeCommunicationBackend : CommunicationBackend, AvatarBackend {
    /** Вызовы по порядку: «метод аргумент». */
    val calls = mutableListOf<String>()

    /** Контакты сервера. */
    var contacts: List<Contact> = emptyList()

    /** Блоки сервера. */
    var blocks: List<BlockRecord> = emptyList()

    /** Следующий отказ: пока задан, любой вызов возвращает его. */
    var failure: BackendError? = null

    /** Версия своего фото на сервере; `null` — нет. */
    var avatarVersion: Int? = null

    /** Своё фото на сервере. */
    var myAvatarBytes: ByteArray? = null

    /** Фото контактов на сервере по id. */
    var contactAvatars: Map<String, ByteArray> = emptyMap()

    /** Последнее приглашение: свой язык и имя. */
    var lastInvite: Pair<String, String?>? = null

    /** Действующие приглашения сервера. */
    var invites: List<ActiveInvite> = emptyList()

    /** Контакт, который появится после погашения. */
    var redeemed: Contact = Contact(id = "new-contact")

    /** Новый код. */
    override suspend fun createInvite(language: String, label: String?): BackendResult<InviteTicket> =
        answer("createInvite") {
            lastInvite = language to label
            InviteTicket(code = "7K2M9QXA", displayCode = "7K2M-9QXA", url = "https://inly.chat/c/7K2M9QXA")
        }

    /** Отзыв кода. */
    override suspend fun revokeInvite(code: String): BackendResult<Unit> = answer("revokeInvite $code") {
        invites = invites.filterNot { it.code == code }
    }

    /** Действующие приглашения. */
    override suspend fun listInvites(): BackendResult<List<ActiveInvite>> = answer("listInvites") { invites }

    /** Погашение: контакт попадает в список сервера. */
    override suspend fun redeem(code: String): BackendResult<RedeemResult> = answer("redeem $code") {
        contacts = contacts + redeemed
        RedeemResult(redeemed, fromLabel = "Аня")
    }

    /** Ссылка-приглашение. */
    override suspend fun link(code: String): BackendResult<LinkInfo> =
        answer("link $code") { LinkInfo(code = code, kind = LinkKind.CONTACT, state = "open") }

    /** Контакты. */
    override suspend fun contacts(): BackendResult<List<Contact>> = answer("contacts") { contacts }

    /** Правка контакта. */
    override suspend fun updateContact(id: String, muted: Boolean?): BackendResult<Unit> =
        answer("updateContact $id") { }

    /** Удаление контакта. */
    override suspend fun deleteContact(id: String): BackendResult<Unit> = answer("deleteContact $id") {
        contacts = contacts.filterNot { it.id == id }
    }

    /** Блок контакта. */
    override suspend fun setBlocked(id: String, blocked: Boolean): BackendResult<Unit> =
        answer("setBlocked $id $blocked") {
            contacts = contacts.map { if (it.id == id) it.copy(blocked = blocked) else it }
        }

    /** Блоки. */
    override suspend fun blocks(): BackendResult<List<BlockRecord>> = answer("blocks") { blocks }

    /** Снятие блока. */
    override suspend fun unblock(blockId: String): BackendResult<Unit> = answer("unblock $blockId") { }

    /** Версия своего фото. */
    override suspend fun profileAvatarVersion(): BackendResult<Int?> = answer("profileAvatarVersion") { avatarVersion }

    /** Своё фото. */
    override suspend fun myAvatar(): BackendResult<ByteArray?> = answer("myAvatar") { myAvatarBytes }

    /** Загрузка фото. */
    override suspend fun uploadAvatar(jpeg: ByteArray): BackendResult<Int?> = answer("uploadAvatar") {
        myAvatarBytes = jpeg
        (avatarVersion ?: 0) + 1
    }

    /** Удаление фото. */
    override suspend fun deleteAvatar(): BackendResult<Unit> = answer("deleteAvatar") {
        myAvatarBytes = null
        avatarVersion = null
    }

    /** Фото контакта. */
    override suspend fun contactAvatar(id: String): BackendResult<ByteArray?> =
        answer("contactAvatar $id") { contactAvatars[id] }

    /** Записывает вызов и отвечает отказом теста или значением [value]. */
    private fun <T> answer(call: String, value: () -> T): BackendResult<T> {
        calls += call
        return failure?.let { BackendResult.Failure(it) } ?: BackendResult.Success(value())
    }
}
