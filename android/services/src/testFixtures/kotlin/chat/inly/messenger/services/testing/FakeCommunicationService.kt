/*
 * FakeCommunicationService.kt
 * Inly Android · Services · Общие фейки для тестов
 *
 * Что делает: держит контакты, блоки и приглашения «Общения» в памяти; записывает вызовы; отдаёт заготовленные итоги
 * или причину отказа, когда тест её задал.
 * Зачем: ViewModel чатов, приглашения, контакта и ссылки проверяются без сети.
 * Связи: реализует CommunicationService; боевая реализация — BackendCommunicationService.
 */

package chat.inly.messenger.services.testing

import chat.inly.messenger.models.communication.ActiveInvite
import chat.inly.messenger.models.communication.BlockRecord
import chat.inly.messenger.models.communication.Contact
import chat.inly.messenger.models.communication.InviteTicket
import chat.inly.messenger.models.communication.LinkInfo
import chat.inly.messenger.models.communication.LinkKind
import chat.inly.messenger.models.communication.RedeemResult
import chat.inly.messenger.services.communication.CommunicationFailure
import chat.inly.messenger.services.communication.CommunicationResult
import chat.inly.messenger.services.communication.CommunicationService
import chat.inly.messenger.services.communication.CommunicationState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Контакты и приглашения в памяти. */
@Suppress("TooManyFunctions") // фейк повторяет все функции интерфейса CommunicationService
public class FakeCommunicationService : CommunicationService {
    /** Состояние контактов, изменяемое тестом. */
    public val mutableState: MutableStateFlow<CommunicationState> = MutableStateFlow(CommunicationState())

    /** Вызовы по порядку: «операция аргумент». */
    public val calls: MutableList<String> = mutableListOf()

    /** Пока задана, любая операция заканчивается этой причиной. */
    public var failure: CommunicationFailure? = null

    /** Блоки, которые вернёт «Заблокированные». */
    public var blockList: List<BlockRecord> = emptyList()

    /** Ссылка, которую вернёт `link`; по умолчанию открытое приглашение. */
    public var linkInfo: (String) -> LinkInfo = { code -> LinkInfo(code, LinkKind.CONTACT, state = "open") }

    /** Контакт, который появится после погашения. */
    public var redeemedContact: Contact = Contact(id = "new-contact")

    /** Имя пригласившего, которое вернёт погашение. */
    public var redeemedLabel: String? = "Anna"

    /** Сколько кодов выдано. */
    public var inviteCount: Int = 0

    /** Выдавать личную многоразовую ссылку (C-0018). */
    public var reusableInvites: Boolean = false

    /** Действующие приглашения, которые вернёт список. */
    public var activeInvites: List<ActiveInvite> = emptyList()

    /** Состояние. */
    override val state: StateFlow<CommunicationState> = mutableState

    /** Загрузка: список считается загруженным. */
    override suspend fun refresh() {
        calls += "refresh"
        mutableState.value = mutableState.value.copy(isLoaded = true, isLoading = false, failure = failure)
    }

    /** Новый код. */
    override suspend fun createInvite(): CommunicationResult<InviteTicket> =
        answer("createInvite") {
            inviteCount += 1
            InviteTicket(
                "CODE000$inviteCount",
                "CODE-000$inviteCount",
                "https://inly.chat/c/CODE000$inviteCount",
                reusable = reusableInvites,
            )
        }

    /** Отзыв кода. */
    override suspend fun revokeInvite(code: String): CommunicationResult<Unit> =
        answer("revokeInvite $code") { activeInvites = activeInvites.filterNot { it.code == code } }

    /** Действующие приглашения. */
    override suspend fun invites(): CommunicationResult<List<ActiveInvite>> = answer("invites") { activeInvites }

    /** Ссылка. */
    override suspend fun link(code: String): CommunicationResult<LinkInfo> = answer("link $code") { linkInfo(code) }

    /** Погашение: контакт попадает в список. */
    override suspend fun redeem(code: String, via: String): CommunicationResult<RedeemResult> = answer("redeem $code") {
        mutableState.value = mutableState.value.copy(contacts = mutableState.value.contacts + redeemedContact)
        RedeemResult(redeemedContact, redeemedLabel)
    }

    /** Блок. */
    override suspend fun setBlocked(contactId: String, blocked: Boolean): CommunicationResult<Unit> =
        answer("setBlocked $contactId $blocked") {
            mutableState.value = mutableState.value.copy(
                contacts = mutableState.value.contacts.map {
                    if (it.id == contactId) it.copy(blocked = blocked) else it
                },
            )
        }

    /** «Без звука» у контакта; в журнал — `setMuted`. */
    override suspend fun updateContact(contactId: String, muted: Boolean?): CommunicationResult<Unit> =
        answer("setMuted $contactId $muted") {
            mutableState.value = mutableState.value.copy(
                contacts = mutableState.value.contacts.map { contact ->
                    if (contact.id != contactId) return@map contact
                    contact.copy(muted = muted ?: contact.muted)
                },
            )
        }

    /** Удаление контакта. */
    override suspend fun deleteContact(contactId: String): CommunicationResult<Unit> =
        answer("deleteContact $contactId") {
            mutableState.value = mutableState.value.copy(
                contacts = mutableState.value.contacts.filterNot { it.id == contactId },
            )
        }

    /** Блоки. */
    override suspend fun blocks(): CommunicationResult<List<BlockRecord>> = answer("blocks") { blockList }

    /** Снятие блока. */
    override suspend fun unblock(blockId: String): CommunicationResult<Unit> = answer("unblock $blockId") {
        blockList = blockList.filterNot { it.id == blockId }
    }

    /** Записывает вызов; отдаёт причину теста или значение [value]. */
    private fun <T> answer(call: String, value: () -> T): CommunicationResult<T> {
        calls += call
        return failure?.let { CommunicationResult.Failed(it) } ?: CommunicationResult.Done(value())
    }
}
