/*
 * LinkedDevices.kt
 * Inly Android · Services · Устройства
 *
 * Что делает: связанные устройства учётной записи (C-0040, ADR-055): код QR десктопа, привязка с телефона, список,
 * отвязка — POST /v1/devices/link-codes, POST /v1/devices/link, GET /v1/devices, DELETE /v1/devices/{id};
 * телефон шлёт привязанным метки контактов (`labels_sync`, шифр LabelsCipher) и ключ меток; десктоп шлёт
 * телефону свою метку (`labels_set`, C-0042, ADR-056).
 * Зачем: десктоп работает только как привязанное устройство телефона (как WhatsApp).
 * Связи: HTTP — AuthorizedGateway; кадры — MessagesSession.sendChannelFrame; общий для Android и десктопа.
 */

package chat.inly.messenger.services.devices

import chat.inly.messenger.services.backend.AuthorizedGateway
import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.backend.dto.BackendJson
import chat.inly.messenger.services.backend.map
import chat.inly.messenger.services.communication.call
import chat.inly.messenger.services.messages.LabelsCipher
import chat.inly.messenger.services.storage.SecureStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer

/** Префикс содержимого QR привязки. */
public const val LINK_QR_PREFIX: String = "inly-link:"

/**
 * Устройство учётной записи.
 *
 * @property id id устройства.
 * @property primary телефон учётной записи.
 * @property platform ios | android | desktop.
 * @property name имя в списке.
 * @property publicKey открытый ключ (для меток).
 * @property linkedAt когда привязано, unix-секунды.
 * @property lastSeenAt последняя активность, unix-секунды.
 * @property current это устройство.
 */
@Serializable
public data class LinkedDevice(
    @SerialName("device_id") val id: String,
    /** Роль устройства: "primary" — телефон учётной записи, "linked" — привязанное. */
    val role: String,
    val platform: String? = null,
    val name: String? = null,
    @SerialName("public_key") val publicKey: String? = null,
    @SerialName("linked_at") val linkedAt: Long? = null,
    @SerialName("last_seen_at") val lastSeenAt: Long = 0,
    val current: Boolean = false,
) {
    /** Телефон учётной записи. */
    val primary: Boolean get() = role == "primary"
}

/**
 * Код QR.
 *
 * @property code код.
 * @property expiresAt до когда, unix-секунды.
 */
@Serializable
public data class LinkCode(val code: String, @SerialName("expires_at") val expiresAt: Long) {
    /** Содержимое QR. */
    val qr: String get() = LINK_QR_PREFIX + code
}

@Serializable
internal data class DeviceListDto(@SerialName("account_id") val accountId: String, val devices: List<LinkedDevice>)

@Serializable
internal data class LinkRequestDto(val code: String, val name: String? = null)

@Serializable
internal data class UnlinkDto(val unlinked: Boolean)

/** Метка с десктопа (открытый текст `labels_set`). */
@Serializable
internal data class LabelSetDto(@SerialName("contact_id") val contactId: String, val label: String? = null)

/** Ключ меток учётной записи в хранилище [SecureStore] (C-0042). */
public const val LABELS_KEY: String = "inly.labels_key"

/**
 * Связанные устройства учётной записи; [secure] — где лежит ключ меток
 * (телефон создаёт, десктоп получает от телефона).
 */
public class LinkedDevicesService internal constructor(
    private val gateway: AuthorizedGateway,
    private val sendFrame: (String) -> Unit,
    private val secure: SecureStore? = null,
) {
    private val mutableDevices = MutableStateFlow<List<LinkedDevice>>(emptyList())

    /** Последний загруженный список (телефон первым). */
    public val devices: StateFlow<List<LinkedDevice>> = mutableDevices.asStateFlow()

    /** Код QR для этого (непривязанного) устройства. */
    public suspend fun linkCode(): BackendResult<LinkCode> =
        gateway.call(POST, LINK_CODES, "{}", LinkCode.serializer())

    /** Привязать устройство по содержимому QR [scanned] (с префиксом или без). */
    public suspend fun link(scanned: String, name: String? = null): BackendResult<LinkedDevice> {
        val body = BackendJson.format.encodeToString(LinkRequestDto.serializer(), LinkRequestDto(scanned.trim(), name))
        return gateway.call(
            POST,
            LINK,
            body,
            LinkedDevice.serializer()
        ).also { if (it is BackendResult.Success) refresh() }
    }

    /** Загрузить список. */
    public suspend fun refresh(): BackendResult<List<LinkedDevice>> =
        gateway.call(GET, DEVICES, null, DeviceListDto.serializer()).map { it.devices }
            .also { if (it is BackendResult.Success) mutableDevices.value = it.value }

    /** Отвязать устройство [id] (телефон — любое, привязанное — себя). */
    public suspend fun unlink(id: String): BackendResult<Unit> =
        gateway.call(DELETE, "$DEVICES/$id", null, UnlinkDto.serializer()).map { }
            .also {
                if (it is BackendResult.Success) {
                    mutableDevices.value = mutableDevices.value.filterNot { d -> d.id == id }
                }
            }

    /** Телефон: метки [names] (id контакта → имя) и ключ меток каждому привязанному устройству из последнего списка. */
    public fun publishLabels(names: Map<String, String>) {
        val me = mutableDevices.value.firstOrNull { it.current } ?: return
        if (!me.primary) return
        val plain = BackendJson.format.encodeToString(MapSerializer(String.serializer(), String.serializer()), names)
        val labelsKey = phoneLabelsKey()
        for (device in mutableDevices.value) {
            publishLabelsTo(device, plain, labelsKey)
        }
    }

    /** Метки одному устройству [device]: без ключа, для телефона и при ошибке шифра — ничего не уходит. */
    private fun publishLabelsTo(device: LinkedDevice, plain: String, labelsKey: String?) {
        val key = device.publicKey ?: return
        if (device.primary) return
        val box = runCatching { LabelsCipher.seal(key, plain) }.getOrNull() ?: return
        val keyBox = labelsKey?.let { runCatching { LabelsCipher.seal(key, it) }.getOrNull() }
        val keyPart = keyBox?.let { ""","key_box":{"epk":"${it.epk}","iv":"${it.iv}","ct":"${it.ct}"}""" }.orEmpty()
        sendFrame(
            """{"type":"labels_sync","to_device_id":"${device.id}","box":""" +
                """{"epk":"${box.epk}","iv":"${box.iv}","ct":"${box.ct}"}$keyPart}"""
        )
    }

    /** Ключ меток телефона: создаётся при первом обращении. */
    private fun phoneLabelsKey(): String? {
        val store = secure ?: return null
        return store.get(LABELS_KEY) ?: LabelsCipher.newKey().also { store.set(LABELS_KEY, it) }
    }

    /** Десктоп: ключ меток от телефона — сохранить (открытый `key_box`). */
    public fun rememberLabelsKey(key: String) {
        secure?.set(LABELS_KEY, key)
    }

    /**
     * Десктоп: метка [label] (`null` — снять) контакта [contactId] телефону;
     * без ключа меток — false (старый телефон).
     */
    public fun sendLabel(contactId: String, label: String?): Boolean {
        val key = secure?.get(LABELS_KEY) ?: return false
        val plain = BackendJson.format.encodeToString(LabelSetDto.serializer(), LabelSetDto(contactId, label))
        val (iv, ct) = runCatching { LabelsCipher.sealWith(key, plain) }.getOrNull() ?: return false
        sendFrame("""{"type":"labels_set","box":{"iv":"$iv","ct":"$ct"}}""")
        return true
    }

    /** Телефон: открыть метку с десктопа → id контакта и метка (`null` — снять); не открылась — `null`. */
    public fun openLabel(iv: String, ct: String): Pair<String, String?>? {
        val key = secure?.get(LABELS_KEY) ?: return null
        val plain = LabelsCipher.openWith(key, iv, ct) ?: return null
        val dto = runCatching {
            BackendJson.format.decodeFromString(LabelSetDto.serializer(), plain)
        }.getOrNull() ?: return null
        return dto.contactId.lowercase() to dto.label?.trim()?.takeIf(String::isNotEmpty)
    }

    /** Разбор открытого пакета меток (десктоп). */
    public fun parseLabels(plain: String): Map<String, String> = runCatching {
        BackendJson.format.decodeFromString(MapSerializer(String.serializer(), String.serializer()), plain)
    }.getOrDefault(emptyMap())

    private companion object {
        const val GET = "GET"
        const val POST = "POST"
        const val DELETE = "DELETE"
        const val DEVICES = "v1/devices"
        const val LINK_CODES = "v1/devices/link-codes"
        const val LINK = "v1/devices/link"
    }
}

/** Фабрика для графов (Android, десктоп). */
internal fun linkedDevices(
    gateway: AuthorizedGateway,
    sendFrame: (String) -> Unit,
    secure: SecureStore? = null
): LinkedDevicesService =
    LinkedDevicesService(gateway, sendFrame, secure)
