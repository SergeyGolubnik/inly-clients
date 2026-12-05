/*
 * E2eKeysBackend.kt
 * Inly Android · Services · Сквозное шифрование · Сервер
 *
 * Что делает: маршруты ключей `/v1/keys*` (protocol/e2e.md): загрузка своих открытых ключей, пополнение одноразовых,
 * счёт, связки устройств собеседника и моих других устройств.
 * Зачем: E2eEngine работает с интерфейсом, тесты — с фейком.
 * Связи: реализует HttpE2eKeysBackend; контракт — protocol/openapi.yaml «keys».
 */

package chat.inly.messenger.services.e2e

import chat.inly.messenger.services.backend.AuthorizedGateway
import chat.inly.messenger.services.backend.BackendError
import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.backend.dto.BackendJson
import chat.inly.messenger.services.backend.map
import chat.inly.messenger.services.communication.call
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Ключи сквозного шифрования на сервере. */
internal interface E2eKeysBackend {
    /** `PUT /v1/keys`. */
    suspend fun putKeys(keys: KeysUploadDto): BackendResult<Unit>

    /** `POST /v1/keys/prekeys`. */
    suspend fun addPrekeys(keys: PrekeysUploadDto): BackendResult<Unit>

    /** `GET /v1/keys/count`. */
    suspend fun count(): BackendResult<PrekeyCountDto>

    /** `GET /v1/keys/contacts/{id}` — связки всех устройств собеседника (забирают одноразовые). */
    suspend fun contactBundles(contactId: String): BackendResult<List<BundleDto>>

    /** `GET /v1/keys/self` — связки моих других устройств. */
    suspend fun selfBundles(): BackendResult<List<BundleDto>>

    /** `GET /v1/keys/groups/{id}/members/{member_id}` — связки участника группы (C-0051). */
    suspend fun memberBundles(groupId: String, memberId: String): BackendResult<List<BundleDto>> =
        BackendResult.Failure(BackendError.Http(status = 501, code = null, message = "unsupported"))
}

/** HTTP-реализация через шлюз с токеном устройства. */
internal class HttpE2eKeysBackend(private val gateway: AuthorizedGateway) : E2eKeysBackend {
    override suspend fun putKeys(keys: KeysUploadDto): BackendResult<Unit> =
        gateway.send(
            PUT,
            KEYS,
            BackendJson.format.encodeToString(KeysUploadDto.serializer(), keys),
            binary = false
        ).map { }

    override suspend fun addPrekeys(keys: PrekeysUploadDto): BackendResult<Unit> {
        val body = BackendJson.format.encodeToString(PrekeysUploadDto.serializer(), keys)
        return gateway.send(POST, "$KEYS/prekeys", body, binary = false).map { }
    }

    override suspend fun count(): BackendResult<PrekeyCountDto> =
        gateway.call(GET, "$KEYS/count", null, PrekeyCountDto.serializer())

    override suspend fun contactBundles(contactId: String): BackendResult<List<BundleDto>> =
        gateway.call(GET, "$KEYS/contacts/$contactId", null, BundleListDto.serializer()).map { it.bundles }

    override suspend fun selfBundles(): BackendResult<List<BundleDto>> =
        gateway.call(GET, "$KEYS/self", null, BundleListDto.serializer()).map { it.bundles }

    override suspend fun memberBundles(groupId: String, memberId: String): BackendResult<List<BundleDto>> =
        gateway.call(GET, "$KEYS/groups/$groupId/members/$memberId", null, BundleListDto.serializer())
            .map { it.bundles }

    /** Значения запросов. */
    private companion object {
        const val KEYS = "v1/keys"
        const val GET = "GET"
        const val PUT = "PUT"
        const val POST = "POST"
    }
}

/**
 * Подписанный ключ (signed prekey или Kyber).
 *
 * @property id id ключа.
 * @property publicKey открытый ключ, base64.
 * @property signature подпись ключом identity, base64.
 */
@Serializable
internal data class SignedKeyDto(
    val id: Int,
    @SerialName("public_key") val publicKey: String,
    val signature: String,
)

/**
 * Одноразовый EC prekey.
 *
 * @property id id ключа.
 * @property publicKey открытый ключ, base64.
 */
@Serializable
internal data class PrekeyDto(val id: Int, @SerialName("public_key") val publicKey: String)

/**
 * Тело `PUT /v1/keys`.
 *
 * @property identityKey открытый ключ identity.
 * @property registrationId registration id libsignal.
 * @property signedPrekey текущий signed prekey.
 * @property kyberLastResort Kyber last-resort.
 * @property prekeys первые одноразовые EC.
 * @property kyberPrekeys первые одноразовые Kyber.
 */
@Serializable
internal data class KeysUploadDto(
    @SerialName("identity_key") val identityKey: String,
    @SerialName("registration_id") val registrationId: Int,
    @SerialName("signed_prekey") val signedPrekey: SignedKeyDto,
    @SerialName("kyber_last_resort") val kyberLastResort: SignedKeyDto,
    val prekeys: List<PrekeyDto> = emptyList(),
    @SerialName("kyber_prekeys") val kyberPrekeys: List<SignedKeyDto> = emptyList(),
)

/**
 * Тело `POST /v1/keys/prekeys`.
 *
 * @property prekeys одноразовые EC.
 * @property kyberPrekeys одноразовые Kyber.
 */
@Serializable
internal data class PrekeysUploadDto(
    val prekeys: List<PrekeyDto> = emptyList(),
    @SerialName("kyber_prekeys") val kyberPrekeys: List<SignedKeyDto> = emptyList(),
)

/**
 * Ответ `GET /v1/keys/count`.
 *
 * @property prekeys одноразовых EC на сервере.
 * @property kyberPrekeys одноразовых Kyber на сервере.
 */
@Serializable
internal data class PrekeyCountDto(
    val prekeys: Int = 0,
    @SerialName("kyber_prekeys") val kyberPrekeys: Int = 0,
)

/**
 * Связка PreKeyBundle одного устройства.
 *
 * @property deviceNo номер устройства.
 * @property registrationId registration id.
 * @property identityKey ключ identity.
 * @property signedPrekey signed prekey.
 * @property kyberPrekey Kyber (одноразовый или last-resort).
 * @property prekey одноразовый EC; `null` — кончились.
 */
@Serializable
internal data class BundleDto(
    @SerialName("device_no") val deviceNo: Int,
    @SerialName("registration_id") val registrationId: Int,
    @SerialName("identity_key") val identityKey: String,
    @SerialName("signed_prekey") val signedPrekey: SignedKeyDto,
    @SerialName("kyber_prekey") val kyberPrekey: SignedKeyDto,
    val prekey: PrekeyDto? = null,
)

/**
 * Ответ со связками.
 *
 * @property bundles связки устройств.
 */
@Serializable
internal data class BundleListDto(val bundles: List<BundleDto> = emptyList())
