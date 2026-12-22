/*
 * E2eEngine.kt
 * Inly Android · Services · Сквозное шифрование
 *
 * Что делает: держит ключи этого устройства на сервере (создаёт, загружает, пополняет, меняет signed prekey раз в
 * неделю), шифрует содержимое сообщения конвертами на каждое устройство собеседника и мои другие, расшифровывает
 * конверт из ленты (protocol/e2e.md).
 * Зачем: libsignal (ADR-059) — сеансы Double Ratchet на каждое устройство; сервер видит только шифротекст.
 * Связи: хранит состояние в E2eStore, ключи — через E2eKeysBackend; пользуется SealedMessagesBackend.
 * Все операции — под одним замком: ratchet не терпит параллельных шифрований одного сеанса.
 */

package chat.inly.messenger.services.e2e

import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.services.backend.BackendError
import chat.inly.messenger.services.backend.BackendErrorCode
import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.backend.dto.EnvelopeInDto
import chat.inly.messenger.services.backend.dto.EnvelopeOutDto
import chat.inly.messenger.services.e2e.E2eStore.Companion.b64
import chat.inly.messenger.services.e2e.E2eStore.Companion.unb64
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.signal.libsignal.protocol.DuplicateMessageException
import org.signal.libsignal.protocol.IdentityKey
import org.signal.libsignal.protocol.SessionBuilder
import org.signal.libsignal.protocol.SessionCipher
import org.signal.libsignal.protocol.SignalProtocolAddress
import org.signal.libsignal.protocol.ecc.ECKeyPair
import org.signal.libsignal.protocol.ecc.ECPublicKey
import org.signal.libsignal.protocol.kem.KEMKeyPair
import org.signal.libsignal.protocol.kem.KEMKeyType
import org.signal.libsignal.protocol.kem.KEMPublicKey
import org.signal.libsignal.protocol.message.CiphertextMessage
import org.signal.libsignal.protocol.message.PreKeySignalMessage
import org.signal.libsignal.protocol.message.SignalMessage
import org.signal.libsignal.protocol.state.KyberPreKeyRecord
import org.signal.libsignal.protocol.state.PreKeyBundle
import org.signal.libsignal.protocol.state.PreKeyRecord
import org.signal.libsignal.protocol.state.SignedPreKeyRecord
import java.security.MessageDigest

/** Итог шифрования. */
internal sealed interface SealOutcome {
    /** Шифровать некому (E2E выключено или у собеседника нет ключей): слать открыто. */
    data object Plain : SealOutcome

    /** Связки не удалось запросить. Быстрое сообщение должно остаться в очереди. */
    data object Unavailable : SealOutcome

    /** Конверты на каждое устройство. */
    data class Sealed(val envelopes: List<EnvelopeOutDto>) : SealOutcome
}

/**
 * Движок сквозного шифрования.
 *
 * @property store состояние Signal Protocol.
 * @property backend ключи на сервере.
 * @property nowSeconds часы, unix-секунды.
 */
@Suppress("TooManyFunctions") // ключи, связки, шифрование и расшифровка — один замок на всё
internal class E2eEngine(
    private val store: E2eStore,
    private val backend: E2eKeysBackend,
    private val nowSeconds: () -> Long,
) {
    /** Замок всех операций. */
    private val lock = Mutex()

    /** Устройства (с ключами) собеседников и мои другие: имя адреса → номера. Сброс — при mismatch и keys_changed. */
    private val devices = mutableMapOf<String, Set<Int>>()

    /** Когда последний раз проверяли сервер (выключено — пробуем снова не чаще раза в [RECHECK_SECONDS]). */
    private var checkedAt = 0L

    /** Сервер принимает ключи (`null` — ещё не спрашивали). */
    @Volatile
    var enabled: Boolean? = null
        private set

    /** Проверить ключи на сервере при следующем обращении (восстановление по фразе стёрло их там, C-0050). */
    suspend fun recheck() = lock.withLock { checkedAt = 0 }

    /** Ключи на сервере есть и свежие; E2E выключено — false. */
    suspend fun ready(): Boolean = lock.withLock { readyLocked() }

    /** Сбрасывает кэш устройств `name` (contact_id или [SELF]) — после devices_mismatch или keys_changed. */
    suspend fun forgetDevices(name: String? = null) = lock.withLock {
        if (name == null) devices.clear() else devices.remove(name)
    }

    /** Есть кому шифровать в чате [contactId]: E2E включено и у собеседника есть устройства с ключами. */
    suspend fun canSeal(contactId: String): Boolean = lock.withLock {
        readyLocked() && !devicesOf(contactId).isNullOrEmpty()
    }

    /**
     * Шифрует [plaintext] для чата [contactId]: конверт на каждое устройство собеседника и каждое моё другое.
     * У собеседника нет устройств с ключами — [SealOutcome.Plain].
     */
    suspend fun seal(contactId: String, plaintext: ByteArray): SealOutcome = lock.withLock {
        if (!readyLocked()) return@withLock if (enabled == false) SealOutcome.Plain else SealOutcome.Unavailable
        // Ошибку запроса отличаем от успешного ответа без устройств.
        val peer = devicesOf(contactId) ?: return@withLock SealOutcome.Unavailable
        if (peer.isEmpty()) return@withLock SealOutcome.Plain
        val self = devicesOf(SELF).orEmpty()
        val out = mutableListOf<EnvelopeOutDto>()
        for (no in peer) out += envelope(PEER, contactId, no, plaintext)
        for (no in self) out += envelope(TO_SELF, SELF, no, plaintext)
        SealOutcome.Sealed(out)
    }

    /**
     * Шифрует [plaintext] для группы [groupId] (C-0051, ADR-071): конверт на каждое устройство каждого участника из
     * [recipients] (`to: member`) и каждое моё другое. Адрес участника — [GroupRecipient.address].
     * [callKeyNewcomers] задан только при рассылке ключа звонка. Пустое множество означает смену без новых входов.
     * `null` — сервер не отдал связки (повторить позже); у участника без ключей конвертов просто нет.
     */
    suspend fun sealGroup(
        groupId: String,
        recipients: List<GroupRecipient>,
        plaintext: ByteArray,
        self: Boolean = true,
        callKeyNewcomers: Set<String>? = null,
    ): List<EnvelopeOutDto>? =
        lock.withLock {
            if (!readyLocked()) return@withLock null
            val out = mutableListOf<EnvelopeOutDto>()
            for (r in recipients) {
                val name = r.address(groupId)
                // После переноса member_id и номер libsignal прежние. Вне контактов нет кадра keys_changed.
                if (callKeyNewcomers?.contains(r.memberId) == true) devices.remove(name)
                // Строгая проверка подписи действует и при повторной попытке после сбоя.
                val nos = devicesOf(name, forCallKey = callKeyNewcomers != null) ?: return@withLock null
                for (no in nos) out += envelope(MEMBER, name, no, plaintext).copy(memberId = r.memberId)
            }
            if (self) for (no in devicesOf(SELF).orEmpty()) out += envelope(TO_SELF, SELF, no, plaintext)
            out
        }

    /**
     * Расшифровывает конверт [envelope] сообщения чата [contactId] ([outgoing] — моё с другого устройства).
     * `null` — не удалось (нет сеанса, чужой ключ, испорчен). Повтор того же конверта отдаёт запомненное.
     */
    // libsignal бросает на битый конверт десяток разных типов (InvalidMessage, LegacyMessage, InvalidKey);
    // отличать их незачем — любая ошибка расшифровки означает «показать открытое, если оно есть».
    @Suppress("TooGenericExceptionCaught")
    suspend fun open(contactId: String?, outgoing: Boolean, envelope: EnvelopeInDto): ByteArray? = lock.withLock {
        val digest = digest(envelope.body)
        store.plain(digest)?.let { return@withLock unb64(it) }
        // Группа: адрес отправителя — [GroupRecipient.address] (contact_id или g:<группа>:<участник>),
        // его даёт вызывающий.
        val name = if (outgoing) SELF else contactId ?: return@withLock null
        val cipher = SessionCipher(
            store,
            store,
            store,
            store,
            store,
            SignalProtocolAddress(name, envelope.senderDeviceNo)
        )
        val bytes = unb64(envelope.body)
        val plain = try {
            if (envelope.type == TYPE_PREKEY) {
                cipher.decrypt(
                    PreKeySignalMessage(bytes)
                )
            } else {
                cipher.decrypt(SignalMessage(bytes))
            }
        } catch (_: DuplicateMessageException) {
            AppLog.note("e2e: повтор конверта (${envelope.type}, устройство ${envelope.senderDeviceNo})")
            return@withLock null
        } catch (error: Exception) {
            AppLog.note("e2e: не расшифровано (${error.javaClass.simpleName})")
            return@withLock null
        }
        store.keepPlain(digest, b64(plain))
        plain
    }

    /** Забывает расшифрованное [envelope] (ключ кадров звонка не хранится — group-calls.md). */
    suspend fun forgetOpened(envelope: EnvelopeInDto) = lock.withLock { store.forgetPlain(digest(envelope.body)) }

    /**
     * Самовосстановление (ADR-068): с устройством [deviceNo] ([toSelf] — моё другое, иначе собеседника [contactId])
     * начинается новый сеанс из свежей связки — конверт первого сообщения нового сеанса с [plaintext].
     * `null` — связки нет.
     */
    @Suppress("TooGenericExceptionCaught") // шифрование новым сеансом: любой отказ libsignal — «переотправить нечем»
    suspend fun reseal(
        contactId: String,
        toSelf: Boolean,
        deviceNo: Int,
        plaintext: ByteArray,
        memberId: String? = null,
    ): EnvelopeOutDto? =
        lock.withLock {
            if (!readyLocked()) return@withLock null
            val name = if (toSelf) SELF else contactId
            // Новый сеанс поверх старого: прежнее состояние libsignal держит в архиве — конверты в пути расшифруются.
            devices.remove(name)
            val ready = devicesOf(name, renew = deviceNo) ?: return@withLock null
            if (deviceNo !in ready) return@withLock null
            try {
                // Группа (C-0051): [contactId] — адрес участника, конверт `to: member` с его member_id.
                when {
                    toSelf -> envelope(TO_SELF, name, deviceNo, plaintext)
                    memberId != null -> envelope(MEMBER, name, deviceNo, plaintext).copy(memberId = memberId)
                    else -> envelope(PEER, name, deviceNo, plaintext)
                }
            } catch (error: Exception) {
                AppLog.note("e2e: переотправка не зашифрована (${error.javaClass.simpleName})")
                null
            }
        }

    /** Запоминает содержимое своего сообщения [plaintext] под [keys] (client_id, id) для переотправки. */
    suspend fun keepSent(keys: List<String>, plaintext: ByteArray) = lock.withLock {
        store.keepSent(keys.filter { it.isNotEmpty() }, b64(plaintext), nowSeconds())
    }

    /** Содержимое своего сообщения по id или client_id; `null` — нет или старше 7 дней. */
    suspend fun sentContent(vararg keys: String?): ByteArray? = lock.withLock {
        keys.filterNotNull().firstNotNullOfOrNull { store.sent(it, nowSeconds()) }?.let(::unb64)
    }

    /** Сколько раз уже просили переотправить [messageId]; [bump] — ещё одна просьба. */
    suspend fun retryAttempts(messageId: String, bump: Boolean = false): Int = lock.withLock {
        val key = "$RETRY$messageId"
        val n = store.meta(key)?.toIntOrNull() ?: 0
        if (bump) store.setMeta(key, (n + 1).toString())
        n
    }

    // ---- внутреннее ----

    /** Конверт одному устройству: сеанса нет — его создаёт связка из кэша [devicesOf]. */
    private fun envelope(to: String, name: String, no: Int, plaintext: ByteArray): EnvelopeOutDto {
        val message = SessionCipher(
            store,
            store,
            store,
            store,
            store,
            SignalProtocolAddress(name, no)
        ).encrypt(plaintext)
        val type = if (message.type == CiphertextMessage.PREKEY_TYPE) TYPE_PREKEY else TYPE_WHISPER
        return EnvelopeOutDto(to = to, deviceNo = no, type = type, body = b64(message.serialize()))
    }

    /**
     * Устройства с ключами для адреса [name]: из кэша или по связкам с сервера (новым устройствам — сеанс из связки,
     * исчезнувшим — сеанс стирается; [renew] — этому устройству новый сеанс в любом случае).
     * `null` — сервер не ответил.
     */
    private suspend fun devicesOf(name: String, renew: Int? = null, forCallKey: Boolean = false): Set<Int>? =
        devices[name] ?: loadDevices(name, renew, forCallKey)

    /** Проверяет подпись и формат связки в libsignal. При ошибке смены ключа исключает старый сеанс из звонка. */
    @Suppress("TooGenericExceptionCaught")
    private suspend fun loadDevices(name: String, renew: Int?, forCallKey: Boolean): Set<Int>? {
        // Участник без личного чата получает связки по адресу группы.
        val member = GroupRecipient.parse(name)
        val reply = when {
            name == SELF -> backend.selfBundles()
            member != null -> backend.memberBundles(member.first, member.second)
            else -> backend.contactBundles(name)
        }
        val bundles = (reply as? BackendResult.Success)?.value ?: return null
        val known = store.sessionDevices(name)
        for (bundle in bundles) {
            val address = SignalProtocolAddress(name, bundle.deviceNo)
            val sameKey = store.getIdentity(address)?.serialize()?.contentEquals(unb64(bundle.identityKey)) == true
            if (bundle.deviceNo in known && sameKey && bundle.deviceNo != renew) continue
            try {
                SessionBuilder(
                    store,
                    store,
                    store,
                    store,
                    address
                ).process(bundle.toPreKeyBundle(), java.time.Instant.now())
            } catch (error: Exception) {
                AppLog.note("e2e: связка не принята (${error.javaClass.simpleName})")
                // После замены телефона containsSession всё ещё может видеть сеанс со старым ключом.
                if (forCallKey && bundle.deviceNo in known) return null
            }
        }
        val nos = bundles.map { it.deviceNo }.toSet()
        for (gone in known - nos) store.deleteSession(SignalProtocolAddress(name, gone))
        val ready = nos.filter { store.containsSession(SignalProtocolAddress(name, it)) }.toSet()
        devices[name] = ready
        return ready
    }

    /** Ключи: создать, загрузить, пополнить, сменить signed prekey. */
    private suspend fun readyLocked(): Boolean {
        val now = nowSeconds()
        // Результат прошлой проверки ещё свеж; `enabled == null` — она не дошла до конца, проверяем заново.
        if (now - checkedAt < RECHECK_SECONDS && enabled != null) return enabled == true
        checkedAt = now
        store.ensureIdentity()
        return syncKeys(now)
    }

    /** Сверяет ключи на сервере с местными: нет или стары — выгрузить все, мало — досыпать. */
    private suspend fun syncKeys(now: Long): Boolean {
        // Своей загрузки ещё не было (0) — грузить, что бы ни показывал счёт сервера.
        val signedAt = store.meta(SIGNED_AT)?.toLongOrNull() ?: 0L
        val count = backend.count()
        if (isOff(count)) return off()
        val left = (count as? BackendResult.Success)?.value
        // Сервер не ответил — ключи не перевыпускаем (ERR-0082: сбой сети давал новый signed prekey), переспросим.
        val fresh = left == null || signedAt == 0L || left.prekeys == 0 && left.kyberPrekeys == 0 ||
            now - signedAt > ROTATE_SECONDS
        if (fresh) return if (left == null && signedAt != 0L) (enabled == true).also { checkedAt = 0 } else putKeys(now)
        if (left.prekeys < LOW || left.kyberPrekeys < LOW) {
            backend.addPrekeys(PrekeysUploadDto(newPrekeys(BATCH), newKyberPrekeys(BATCH)))
        }
        enabled = true
        return true
    }

    /** Полная выгрузка ключей: `PUT /v1/keys`. Отказ — выключаемся; прочие ошибки — переспросим сразу. */
    private suspend fun putKeys(now: Long): Boolean {
        val put = backend.putKeys(uploadBody(now))
        if (isOff(put)) return off()
        if (put is BackendResult.Failure) return (enabled == true).also { checkedAt = 0 }
        enabled = true
        return true
    }

    private fun off(): Boolean {
        enabled = false
        return false
    }

    private fun isOff(result: BackendResult<*>): Boolean =
        result is BackendResult.Failure && (result.error as? BackendError.Http)?.code == BackendErrorCode.E2E_OFF

    /** Тело `PUT /v1/keys`: новый signed prekey и last-resort Kyber, первая порция одноразовых. */
    private fun uploadBody(now: Long): KeysUploadDto {
        val identity = store.identityKeyPair
        val signedId = nextId(SIGNED_NEXT)
        val signedPair = ECKeyPair.generate()
        val signedSig = identity.privateKey.calculateSignature(signedPair.publicKey.serialize())
        store.storeSignedPreKey(signedId, SignedPreKeyRecord(signedId, now * MILLIS, signedPair, signedSig))
        val kyberId = nextId(KYBER_NEXT)
        val kyberPair = KEMKeyPair.generate(KEMKeyType.KYBER_1024)
        val kyberSig = identity.privateKey.calculateSignature(kyberPair.publicKey.serialize())
        store.storeKyberPreKey(kyberId, KyberPreKeyRecord(kyberId, now * MILLIS, kyberPair, kyberSig))
        store.markLastResort(kyberId)
        store.setMeta(SIGNED_AT, now.toString())
        pruneSigned(signedId)
        return KeysUploadDto(
            identityKey = b64(identity.publicKey.serialize()),
            registrationId = store.localRegistrationId,
            signedPrekey = SignedKeyDto(signedId, b64(signedPair.publicKey.serialize()), b64(signedSig)),
            kyberLastResort = SignedKeyDto(kyberId, b64(kyberPair.publicKey.serialize()), b64(kyberSig)),
            prekeys = newPrekeys(BATCH),
            kyberPrekeys = newKyberPrekeys(BATCH),
        )
    }

    /**
     * Старые signed prekey: хранятся [SIGNED_KEEP_SECONDS] (30 дней) и всегда два последних — запоздавший первый
     * конверт сеанса ещё расшифруется (ADR-068; раньше оставались только два последних).
     */
    private fun pruneSigned(current: Int) {
        val now = nowSeconds()
        val old = store.loadSignedPreKeys().filter { it.id != current }.sortedBy { it.timestamp }.dropLast(1)
        for (record in old) {
            if (now - record.timestamp / MILLIS > SIGNED_KEEP_SECONDS) store.removeSignedPreKey(record.id)
        }
    }

    private fun newPrekeys(count: Int): List<PrekeyDto> = List(count) {
        val id = nextId(PREKEY_NEXT)
        val pair = ECKeyPair.generate()
        store.storePreKey(id, PreKeyRecord(id, pair))
        PrekeyDto(id, b64(pair.publicKey.serialize()))
    }

    private fun newKyberPrekeys(count: Int): List<SignedKeyDto> {
        val identity = store.identityKeyPair
        return List(count) {
            val id = nextId(KYBER_NEXT)
            val pair = KEMKeyPair.generate(KEMKeyType.KYBER_1024)
            val sig = identity.privateKey.calculateSignature(pair.publicKey.serialize())
            store.storeKyberPreKey(id, KyberPreKeyRecord(id, nowSeconds() * MILLIS, pair, sig))
            SignedKeyDto(id, b64(pair.publicKey.serialize()), b64(sig))
        }
    }

    /** Следующий id ключа (24 бита, по кругу с 1). */
    private fun nextId(key: String): Int {
        val next = ((store.meta(key)?.toIntOrNull() ?: 0) % MAX_ID) + 1
        store.setMeta(key, next.toString())
        return next
    }

    private fun digest(body: String): String =
        MessageDigest.getInstance(
            "SHA-256"
        ).digest(body.toByteArray()).joinToString("") { "%02x".format(it) }.take(DIGEST_CHARS)

    /** Значения движка. */
    internal companion object {
        /** Имя адреса моих других устройств. */
        const val SELF = "self"
        private const val PEER = "peer"
        private const val MEMBER = "member"
        private const val TO_SELF = "self"
        private const val TYPE_PREKEY = "prekey"
        private const val TYPE_WHISPER = "whisper"
        private const val SIGNED_AT = "signed_at"
        private const val SIGNED_NEXT = "signed_next"
        private const val KYBER_NEXT = "kyber_next"
        private const val PREKEY_NEXT = "prekey_next"
        private const val MAX_ID = 0xFFFFFF
        private const val MILLIS = 1000L
        private const val DIGEST_CHARS = 32

        /** Одноразовых в одной порции (тело запроса ≤ 256 КБ: Kyber ≈ 2,2 КБ в base64). */
        private const val BATCH = 40

        /** Меньше — пополнить (как порог сервера prekeys_low). */
        private const val LOW = 20

        /** Signed prekey и last-resort Kyber — раз в неделю. */
        private const val ROTATE_SECONDS = 7 * 86_400L

        /** Старые signed prekey живут 30 дней. */
        private const val SIGNED_KEEP_SECONDS = 30 * 86_400L
        private const val RETRY = "retry."

        /** Повторная проверка сервера. */
        private const val RECHECK_SECONDS = 600L
    }
}

/** Связка сервера → PreKeyBundle libsignal. */
private fun BundleDto.toPreKeyBundle(): PreKeyBundle = PreKeyBundle(
    registrationId,
    deviceNo,
    prekey?.id ?: PreKeyBundle.NULL_PRE_KEY_ID,
    prekey?.let { ECPublicKey(unb64(it.publicKey)) },
    signedPrekey.id,
    ECPublicKey(unb64(signedPrekey.publicKey)),
    unb64(signedPrekey.signature),
    IdentityKey(unb64(identityKey)),
    kyberPrekey.id,
    KEMPublicKey(unb64(kyberPrekey.publicKey)),
    unb64(kyberPrekey.signature),
)

/**
 * Получатель в группе: участник [memberId]; [contactId] — если он мой контакт (тогда общий сеанс с личным чатом).
 */
internal data class GroupRecipient(val memberId: String, val contactId: String?) {
    /**
     * Имя адреса libsignal на этом устройстве: контакт — `contact_id` (сеанс личного чата), иначе
     * `g:<группа>:<участник>` (имя локальное: по нему движок берёт связки `/v1/keys/groups/{id}/members/{member_id}`).
     */
    fun address(groupId: String): String = contactId ?: "$GROUP_PREFIX$groupId:$memberId"

    /** Разбор имени адреса. */
    companion object {
        private const val GROUP_PREFIX = "g:"

        /** Имя адреса группы → (группа, участник); иное — `null`. */
        fun parse(name: String): Pair<String, String>? {
            if (!name.startsWith(GROUP_PREFIX)) return null
            val parts = name.removePrefix(GROUP_PREFIX).split(':')
            return if (parts.size == 2) parts[0] to parts[1] else null
        }
    }
}
