/*
 * BackupKeyStore.kt
 * Inly Android · Services · Копия переписки
 *
 * Что делает: ключ копии MBK и его обёртка ключом фразы в секретном хранилище (C-0065, ADR-070,
 * protocol/history-transfer.md § «Ключи»). Фразу и энтропию телефон не хранит: обёртка делается в момент, когда фраза
 * создана (или введена при восстановлении); ключ фразы после восстановления держится только в памяти до открытия копии.
 * Зачем: копию можно включить позже без фразы; смена фразы меняет только обёртку.
 * Связи: HttpRecoveryService (создание фразы, восстановление), BackupCrypto; тест — BackupFileTest.
 */

package chat.inly.messenger.services.backup

import chat.inly.messenger.core.constants.StorageKeys
import chat.inly.messenger.services.storage.SecureStore
import kotlinx.serialization.json.Json
import java.util.Base64

/** Ключи копии на телефоне. */
public class BackupKeyStore internal constructor(private val store: SecureStore) {
    /** Ключ фразы после восстановления — только в памяти, до открытия копии. */
    @Volatile
    private var recoveredPhraseKey: ByteArray? = null

    /** Ключ копии; нет — создаётся. */
    internal fun mbk(): ByteArray = synchronized(this) {
        store.get(StorageKeys.Secure.BACKUP_KEY)?.let(decoder::decode)?.takeIf { it.size == BackupCrypto.KEY_BYTES }
            ?: BackupCrypto.newKey().also { store.set(StorageKeys.Secure.BACKUP_KEY, encoder.encodeToString(it)) }
    }

    /** Заменить ключ копии (открыта копия прежнего телефона). */
    internal fun adopt(mbk: ByteArray): Unit = synchronized(this) {
        store.set(StorageKeys.Secure.BACKUP_KEY, encoder.encodeToString(mbk))
    }

    /** Новая фраза: обернуть MBK её ключом [phraseKey] и запомнить обёртку. */
    internal fun wrapWithPhrase(phraseKey: ByteArray) {
        val wrapped = BackupCrypto.wrapMbk(phraseKey, mbk())
        store.set(StorageKeys.Secure.BACKUP_PHRASE_WRAP, json.encodeToString(WrappedKey.serializer(), wrapped))
    }

    /** Ключ автоматического возврата сменился; `null` — его больше нет. */
    internal fun setAutoKey(key: ByteArray?) {
        store.set(StorageKeys.Secure.BACKUP_AUTO_KEY, key?.let(encoder::encodeToString))
    }

    /** Обёртки для заголовка копии: ключом фразы и ключом возврата; нет ни одной — копию не включать. */
    internal fun wraps(): List<BackupWrap> = phraseWrap() + autoWrap()

    /** Записана ли фраза на этом телефоне. */
    internal val hasPhrase: Boolean get() = phraseWrap().isNotEmpty()

    /** Копия открыта на новом телефоне: оставить её ключ и обёртку фразы [wraps], если своей фразы ещё нет. */
    internal fun adopt(mbk: ByteArray, wraps: List<BackupWrap>) {
        if (hasPhrase) return
        adopt(mbk)
        // Авто-ключ фразу не гасит: записанные слова должны и дальше открывать копию.
        wraps.firstOrNull { it.type == BackupFile.WRAP_PHRASE }?.let {
            val wrapped = json.encodeToString(WrappedKey.serializer(), WrappedKey(it.iv, it.ct))
            store.set(StorageKeys.Secure.BACKUP_PHRASE_WRAP, wrapped)
        }
    }

    /** MBK под ключом автоматического возврата; обёртка каждый раз новая, поэтому смена MBK её не ломает. */
    private fun autoWrap(): List<BackupWrap> =
        store.get(StorageKeys.Secure.BACKUP_AUTO_KEY)
            ?.let(decoder::decode)
            ?.let { BackupCrypto.wrapMbk(it, mbk()) }
            ?.let { listOf(BackupWrap(BackupFile.WRAP_AUTO, it.iv, it.ct)) }
            .orEmpty()

    /** MBK под ключом фразы. */
    private fun phraseWrap(): List<BackupWrap> =
        store.get(StorageKeys.Secure.BACKUP_PHRASE_WRAP)
            ?.let { runCatching { json.decodeFromString(WrappedKey.serializer(), it) }.getOrNull() }
            ?.let { listOf(BackupWrap(BackupFile.WRAP_PHRASE, it.iv, it.ct)) }
            .orEmpty()

    /** Фраза выключена: обёртка стирается, копию больше не обновить. */
    internal fun dropPhraseWrap() {
        store.set(StorageKeys.Secure.BACKUP_PHRASE_WRAP, null)
    }

    /** Учётная запись восстановлена фразой: её ключ для копии — в память до [takeRecoveredPhraseKey]. */
    internal fun rememberRecovered(phraseKey: ByteArray) {
        recoveredPhraseKey = phraseKey
    }

    /** Ключ фразы восстановления (один раз); `null` — восстановления не было. */
    internal fun takeRecoveredPhraseKey(): ByteArray? = recoveredPhraseKey.also { recoveredPhraseKey = null }

    /** Открыть MBK из обёрток копии ключом [phraseKey]. */
    internal fun unwrap(phraseKey: ByteArray, wraps: List<BackupWrap>): ByteArray? =
        wraps.firstNotNullOfOrNull { BackupCrypto.unwrapMbk(phraseKey, WrappedKey(it.iv, it.ct)) }

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
        val encoder: Base64.Encoder = Base64.getUrlEncoder().withoutPadding()
        val decoder: Base64.Decoder = Base64.getUrlDecoder()
    }
}
