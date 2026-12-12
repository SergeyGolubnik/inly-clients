/*
 * E2eStore.kt
 * Inly Android · Services · Сквозное шифрование
 *
 * Что делает: хранит состояние Signal Protocol этого устройства — ключ identity, prekey, signed prekey, Kyber prekey,
 * сеансы и ключи identity собеседников — в SecureStore (на Android — под ключом Keystore, на десктопе — файл).
 * Зачем: libsignal сам ничего не хранит, ему нужны хранилища; общий код — и телефону, и десктопу (C-0049, ADR-059).
 * Связи: пользуется E2eEngine; формат и адресация — protocol/e2e.md. Доверие — «с первого раза» (TOFU): смена ключа
 * собеседника не блокирует, а отмечается через [onIdentityChanged] (Ф5 — код безопасности).
 */

package chat.inly.messenger.services.e2e

import chat.inly.messenger.services.storage.SecureStore
import org.signal.libsignal.protocol.IdentityKey
import org.signal.libsignal.protocol.IdentityKeyPair
import org.signal.libsignal.protocol.InvalidKeyIdException
import org.signal.libsignal.protocol.NoSessionException
import org.signal.libsignal.protocol.SignalProtocolAddress
import org.signal.libsignal.protocol.ecc.ECPublicKey
import org.signal.libsignal.protocol.state.IdentityKeyStore
import org.signal.libsignal.protocol.state.KyberPreKeyRecord
import org.signal.libsignal.protocol.state.KyberPreKeyStore
import org.signal.libsignal.protocol.state.PreKeyRecord
import org.signal.libsignal.protocol.state.PreKeyStore
import org.signal.libsignal.protocol.state.SessionRecord
import org.signal.libsignal.protocol.state.SessionStore
import org.signal.libsignal.protocol.state.SignedPreKeyRecord
import org.signal.libsignal.protocol.state.SignedPreKeyStore
import org.signal.libsignal.protocol.util.KeyHelper
import java.util.Base64

/**
 * Хранилище Signal Protocol поверх [SecureStore].
 *
 * @property secure защищённое хранилище строк.
 * @property onIdentityChanged ключ identity собеседника `name` сменился (переустановка или новое устройство).
 */
@Suppress("TooManyFunctions") // интерфейсы libsignal: по функции на каждую операцию хранилищ
internal class E2eStore(
    private val secure: SecureStore,
    private val onIdentityChanged: (String) -> Unit = {},
) : IdentityKeyStore, PreKeyStore, SignedPreKeyStore, KyberPreKeyStore, SessionStore {

    // ---- своё устройство ----

    /** Есть ли уже ключ identity. */
    fun hasIdentity(): Boolean = secure.get(IDENTITY) != null

    /** Создаёт ключ identity и registration id, если их нет. */
    fun ensureIdentity() {
        if (hasIdentity()) return
        secure.set(IDENTITY, b64(IdentityKeyPair.generate().serialize()))
        secure.set(REGISTRATION, KeyHelper.generateRegistrationId(false).toString())
    }

    override fun getIdentityKeyPair(): IdentityKeyPair =
        IdentityKeyPair(unb64(checkNotNull(secure.get(IDENTITY)) { "no e2e identity" }))

    override fun getLocalRegistrationId(): Int = checkNotNull(secure.get(REGISTRATION)).toInt()

    // ---- собеседники ----

    override fun saveIdentity(
        address: SignalProtocolAddress,
        identityKey: IdentityKey
    ): IdentityKeyStore.IdentityChange {
        val key = "$PEER${address.name}.${address.deviceId}"
        val before = secure.get(key)
        val now = b64(identityKey.serialize())
        if (before == now) return IdentityKeyStore.IdentityChange.NEW_OR_UNCHANGED
        secure.set(key, now)
        if (before == null) return IdentityKeyStore.IdentityChange.NEW_OR_UNCHANGED
        onIdentityChanged(address.name)
        return IdentityKeyStore.IdentityChange.REPLACED_EXISTING
    }

    /** Доверие с первого раза: смена ключа не блокирует (Ф5 — проверка кода безопасности). */
    override fun isTrustedIdentity(
        address: SignalProtocolAddress,
        identityKey: IdentityKey,
        direction: IdentityKeyStore.Direction,
    ): Boolean = true

    override fun getIdentity(address: SignalProtocolAddress): IdentityKey? =
        secure.get("$PEER${address.name}.${address.deviceId}")?.let { IdentityKey(unb64(it)) }

    // ---- одноразовые EC prekey ----

    override fun loadPreKey(preKeyId: Int): PreKeyRecord =
        PreKeyRecord(unb64(secure.get("$PREKEY$preKeyId") ?: throw InvalidKeyIdException("no prekey $preKeyId")))

    override fun storePreKey(preKeyId: Int, record: PreKeyRecord) {
        secure.set("$PREKEY$preKeyId", b64(record.serialize()))
    }

    override fun containsPreKey(preKeyId: Int): Boolean = secure.get("$PREKEY$preKeyId") != null

    override fun removePreKey(preKeyId: Int) {
        secure.set("$PREKEY$preKeyId", null)
    }

    // ---- signed prekey ----

    override fun loadSignedPreKey(signedPreKeyId: Int): SignedPreKeyRecord = SignedPreKeyRecord(
        unb64(secure.get("$SIGNED$signedPreKeyId") ?: throw InvalidKeyIdException("no signed prekey $signedPreKeyId")),
    )

    override fun loadSignedPreKeys(): List<SignedPreKeyRecord> = ids(SIGNED_INDEX).mapNotNull { id ->
        secure.get("$SIGNED$id")?.let { SignedPreKeyRecord(unb64(it)) }
    }

    override fun storeSignedPreKey(signedPreKeyId: Int, record: SignedPreKeyRecord) {
        secure.set("$SIGNED$signedPreKeyId", b64(record.serialize()))
        addId(SIGNED_INDEX, signedPreKeyId.toString())
    }

    override fun containsSignedPreKey(signedPreKeyId: Int): Boolean = secure.get("$SIGNED$signedPreKeyId") != null

    override fun removeSignedPreKey(signedPreKeyId: Int) {
        secure.set("$SIGNED$signedPreKeyId", null)
        removeId(SIGNED_INDEX, signedPreKeyId.toString())
    }

    // ---- Kyber prekey ----

    override fun loadKyberPreKey(kyberPreKeyId: Int): KyberPreKeyRecord = KyberPreKeyRecord(
        unb64(secure.get("$KYBER$kyberPreKeyId") ?: throw InvalidKeyIdException("no kyber prekey $kyberPreKeyId")),
    )

    override fun loadKyberPreKeys(): List<KyberPreKeyRecord> = ids(KYBER_INDEX).mapNotNull { id ->
        secure.get("$KYBER$id")?.let { KyberPreKeyRecord(unb64(it)) }
    }

    override fun storeKyberPreKey(kyberPreKeyId: Int, record: KyberPreKeyRecord) {
        secure.set("$KYBER$kyberPreKeyId", b64(record.serialize()))
        addId(KYBER_INDEX, kyberPreKeyId.toString())
    }

    /** Kyber last-resort: не стирается после использования. */
    fun markLastResort(kyberPreKeyId: Int) {
        addId(LAST_RESORT_INDEX, kyberPreKeyId.toString())
    }

    override fun containsKyberPreKey(kyberPreKeyId: Int): Boolean = secure.get("$KYBER$kyberPreKeyId") != null

    /** Одноразовый Kyber после использования стирается; last-resort остаётся. */
    override fun markKyberPreKeyUsed(kyberPreKeyId: Int, signedPreKeyId: Int, baseKey: ECPublicKey) {
        if (kyberPreKeyId.toString() in ids(LAST_RESORT_INDEX)) return
        secure.set("$KYBER$kyberPreKeyId", null)
        removeId(KYBER_INDEX, kyberPreKeyId.toString())
    }

    // ---- сеансы ----

    override fun loadSession(address: SignalProtocolAddress): SessionRecord? =
        secure.get(sessionKey(address))?.let { SessionRecord(unb64(it)) }

    override fun loadExistingSessions(addresses: List<SignalProtocolAddress>): List<SessionRecord> =
        addresses.map { loadSession(it) ?: throw NoSessionException("no session for $it") }

    override fun getSubDeviceSessions(name: String): List<Int> =
        ids("$SESSION_INDEX$name").mapNotNull { it.toIntOrNull() }.filter { it != 1 }

    /** Устройства собеседника `name`, с которыми есть сеанс (с телефоном — тоже). */
    fun sessionDevices(name: String): Set<Int> = ids("$SESSION_INDEX$name").mapNotNull { it.toIntOrNull() }.toSet()

    override fun storeSession(address: SignalProtocolAddress, record: SessionRecord) {
        secure.set(sessionKey(address), b64(record.serialize()))
        addId("$SESSION_INDEX${address.name}", address.deviceId.toString())
    }

    override fun containsSession(address: SignalProtocolAddress): Boolean = secure.get(sessionKey(address)) != null

    override fun deleteSession(address: SignalProtocolAddress) {
        secure.set(sessionKey(address), null)
        removeId("$SESSION_INDEX${address.name}", address.deviceId.toString())
    }

    override fun deleteAllSessions(name: String) {
        for (id in ids("$SESSION_INDEX$name")) secure.set("$SESSION$name.$id", null)
        secure.set("$SESSION_INDEX$name", null)
    }

    // ---- служебное ----

    /** Строка состояния движка (флаги, счётчики id). */
    fun meta(key: String): String? = secure.get("$META$key")

    /** Записывает строку состояния движка; `null` — стирает. */
    fun setMeta(key: String, value: String?) {
        secure.set("$META$key", value)
    }

    /** Расшифрованное содержимое конверта `digest` (повтор ленты до квитанции не расшифровать второй раз). */
    fun plain(digest: String): String? = secure.get("$PLAIN$digest")

    /** Стирает расшифрованное (индекс почистится вытеснением). */
    fun forgetPlain(digest: String) {
        secure.set("$PLAIN$digest", null)
    }

    /** Запоминает расшифрованное; старше [PLAIN_KEEP] записей — стираются. */
    fun keepPlain(digest: String, value: String) {
        secure.set("$PLAIN$digest", value)
        val all = ids(PLAIN_INDEX) + digest
        val drop = all.dropLast(PLAIN_KEEP)
        for (d in drop) secure.set("$PLAIN$d", null)
        secure.set(PLAIN_INDEX, all.takeLast(PLAIN_KEEP).joinToString(","))
    }

    /**
     * Запоминает содержимое своего сообщения под ключами [keys] (client_id, id сообщения) на [SENT_DAYS] дней — только
     * для переотправки по запросу получателя (ADR-068). Старше срока и сверх [SENT_KEEP] записей — стираются.
     */
    fun keepSent(keys: List<String>, value: String, nowSeconds: Long) {
        val entry = "$nowSeconds:$value"
        for (key in keys) secure.set("$SENT$key", entry)
        // Индекс «ключ@время»: срок проверяется без чтения самих записей (на Android каждое чтение — Keystore).
        val all = ids(SENT_INDEX).filter { it.substringBefore('@') !in keys } + keys.map { "$it@$nowSeconds" }
        val fresh = all.filter { nowSeconds - (it.substringAfter('@').toLongOrNull() ?: 0L) <= SENT_DAYS * DAY_SECONDS }
        val keep = fresh.takeLast(SENT_KEEP)
        for (gone in all - keep.toSet()) secure.set("$SENT${gone.substringBefore('@')}", null)
        secure.set(SENT_INDEX, keep.joinToString(",").ifEmpty { null })
    }

    /** Содержимое своего сообщения по ключу (id или client_id); `null` — нет или старше срока. */
    fun sent(key: String, nowSeconds: Long): String? {
        val entry = secure.get("$SENT$key") ?: return null
        val at = entry.substringBefore(':').toLongOrNull() ?: return null
        return entry.substringAfter(':').takeIf { nowSeconds - at <= SENT_DAYS * DAY_SECONDS }
    }

    private fun sessionKey(address: SignalProtocolAddress) = "$SESSION${address.name}.${address.deviceId}"

    private fun ids(index: String): List<String> =
        secure.get(index)?.split(",")?.filter { it.isNotEmpty() } ?: emptyList()

    private fun addId(index: String, id: String) {
        val list = ids(index)
        if (id !in list) secure.set(index, (list + id).joinToString(","))
    }

    private fun removeId(index: String, id: String) {
        val list = ids(index)
        if (id in list) secure.set(index, (list - id).joinToString(",").ifEmpty { null })
    }

    /** Ключи хранилища. */
    internal companion object {
        private const val IDENTITY = "e2e.identity"
        private const val REGISTRATION = "e2e.registration"
        private const val PEER = "e2e.peer."
        private const val PREKEY = "e2e.pk."
        private const val SIGNED = "e2e.spk."
        private const val SIGNED_INDEX = "e2e.spk.index"
        private const val KYBER = "e2e.kpk."
        private const val KYBER_INDEX = "e2e.kpk.index"
        private const val LAST_RESORT_INDEX = "e2e.kpk.last"
        private const val SESSION = "e2e.sess."
        private const val SESSION_INDEX = "e2e.sessidx."
        private const val META = "e2e.meta."
        private const val PLAIN = "e2e.plain."
        private const val PLAIN_INDEX = "e2e.plain.index"
        private const val SENT = "e2e.sent."
        private const val SENT_INDEX = "e2e.sent.index"

        /** Сколько ключей своих сообщений помнить для переотправки (по два на сообщение: client_id и id; ADR-068). */
        private const val SENT_KEEP = 600

        /** Срок хранения своего содержимого — как запрос повторной отправки на сервере. */
        const val SENT_DAYS = 7L
        private const val DAY_SECONDS = 86_400L

        /** Сколько расшифрованных конвертов помнить. */
        private const val PLAIN_KEEP = 300

        /** base64 без переносов. */
        fun b64(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)

        /** Обратно из base64. */
        fun unb64(text: String): ByteArray = Base64.getDecoder().decode(text)
    }
}
