/*
 * GroupSealedFakes.kt
 * Inly Android · Services · Тесты · Группы
 *
 * Что делает: хранилище, сервер ключей и сервер групп в памяти для GroupSealedTest и GroupEditAudienceTest.
 */

package chat.inly.messenger.services.e2e

import chat.inly.messenger.services.backend.BackendError
import chat.inly.messenger.services.backend.BackendErrorCode
import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.backend.dto.EnvelopeOutDto
import chat.inly.messenger.services.groups.GroupDto
import chat.inly.messenger.services.groups.GroupInviteDto
import chat.inly.messenger.services.groups.GroupJoinDto
import chat.inly.messenger.services.groups.GroupJoinPreviewDto
import chat.inly.messenger.services.groups.GroupReportDto
import chat.inly.messenger.services.groups.GroupRequestDto
import chat.inly.messenger.services.groups.GroupViewDto
import chat.inly.messenger.services.groups.GroupsBackend
import chat.inly.messenger.services.storage.SecureStore

/** Хранилище в памяти. */
internal class Memory : SecureStore {
    private val map = mutableMapOf<String, String>()

    override fun get(key: String): String? = map[key]

    override fun set(key: String, value: String?) {
        if (value == null) map.remove(key) else map[key] = value
    }
}

/** Сервер ключей: [contacts] — contact_id → учётная запись, [members] — member_id → учётная запись. */
internal class Keys(
    val account: String,
    val all: MutableMap<String, KeysUploadDto>,
    val contacts: Map<String, String> = emptyMap(),
    val members: Map<String, String> = emptyMap(),
) : E2eKeysBackend {
    val memberAsks = mutableListOf<String>()

    override suspend fun putKeys(keys: KeysUploadDto): BackendResult<Unit> {
        all[account] = keys
        return BackendResult.Success(Unit)
    }

    override suspend fun addPrekeys(keys: PrekeysUploadDto): BackendResult<Unit> = BackendResult.Success(Unit)

    override suspend fun count(): BackendResult<PrekeyCountDto> = BackendResult.Success(PrekeyCountDto(LOTS, LOTS))

    override suspend fun contactBundles(contactId: String): BackendResult<List<BundleDto>> =
        bundle(contacts[contactId])

    override suspend fun selfBundles(): BackendResult<List<BundleDto>> = BackendResult.Success(emptyList())

    override suspend fun memberBundles(groupId: String, memberId: String): BackendResult<List<BundleDto>> {
        memberAsks += "$groupId/$memberId"
        return bundle(members[memberId])
    }

    private fun bundle(owner: String?): BackendResult<List<BundleDto>> {
        val k = owner?.let { all[it] } ?: return BackendResult.Success(emptyList())
        return BackendResult.Success(
            listOf(
                BundleDto(
                    1,
                    k.registrationId,
                    k.identityKey,
                    k.signedPrekey,
                    k.kyberLastResort,
                    k.prekeys.firstOrNull(),
                ),
            ),
        )
    }
}

/** Сервер групп: одна группа `GROUP` с участниками глазами [me]. */
internal class Groups(val view: () -> GroupViewDto?) : GroupsBackend {
    override suspend fun list(): BackendResult<List<GroupDto>> = BackendResult.Success(listOfNotNull(view()?.group))

    override suspend fun get(id: String): BackendResult<GroupViewDto> =
        view()?.let { BackendResult.Success(it) }
            ?: BackendResult.Failure(BackendError.Http(404, BackendErrorCode.GROUP_NOT_FOUND, "nope"))

    override suspend fun create(clientId: String, title: String, contactIds: List<String>) = unused<GroupDto>()
    override suspend fun update(
        id: String,
        title: String?,
        joinApproval: Boolean?,
        muted: Boolean?,
        disappearS: Int?,
    ) = unused<GroupDto>()
    override suspend fun delete(id: String) = unused<Unit>()
    override suspend fun setPhoto(id: String, jpeg: ByteArray?) = unused<Unit>()
    override suspend fun addMembers(id: String, contactIds: List<String>) = unused<Unit>()
    override suspend fun removeMember(id: String, memberId: String) = unused<Unit>()
    override suspend fun setRole(id: String, memberId: String, role: String) = unused<Unit>()
    override suspend fun invite(id: String, revoke: Boolean) = unused<GroupInviteDto?>()
    override suspend fun preview(code: String) = unused<GroupJoinPreviewDto>()
    override suspend fun join(code: String) = unused<GroupJoinDto>()
    override suspend fun requests(id: String) = unused<List<GroupRequestDto>>()
    override suspend fun decide(id: String, requestId: String, approve: Boolean) = unused<Unit>()
    override suspend fun report(
        id: String,
        messageId: String,
        reason: String,
        envelopes: List<EnvelopeOutDto>,
    ) = unused<Unit>()
    override suspend fun reports(id: String) = unused<List<GroupReportDto>>()
    override suspend fun resolve(id: String, reportId: String, action: String) = unused<Unit>()

    private fun <T> unused(): BackendResult<T> = BackendResult.Failure(BackendError.Network)
}

/** Остаток одноразовых ключей, при котором пополнение не нужно. */
private const val LOTS = 100
