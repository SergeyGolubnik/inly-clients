/*
 * KeystoreSecureStore.kt
 * Inly Android · Services · Хранилища
 *
 * Что делает: хранит секреты в отдельном файле настроек; каждое значение зашифровано AES-GCM, ключ шифрования
 * лежит в Android Keystore и телефон не покидает.
 * Зачем: UUID устройства — ключ кошелька, токен устройства — право тратить баланс; в открытом виде на диске им
 * не место (.tech/conventions.md §12). Файл исключён из резервных копий и переноса на другой телефон
 * (data_extraction_rules.xml): ключ Keystore туда не переносится, и запись стала бы нечитаемой.
 * Связи: реализует SecureStore; создаёт ServicesGraph; имена файла и ключа — StorageKeys. Проверяется на
 * устройстве — KeystoreSecureStoreTest (src/androidTest).
 */

package chat.inly.messenger.services.storage

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import chat.inly.messenger.core.constants.StorageKeys
import chat.inly.messenger.core.logging.AppLog
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.ProviderException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Секретное хранилище на Android Keystore.
 *
 * @param context контекст приложения.
 */
internal class KeystoreSecureStore(context: Context) : SecureStore {
    /** Файл с зашифрованными значениями; открывается при первом обращении — с фонового потока. */
    private val preferences: SharedPreferences by lazy {
        context.getSharedPreferences(StorageKeys.SECURE_FILE, Context.MODE_PRIVATE)
    }

    /** Замок: к хранилищу обращаются из разных корутин. */
    private val lock = Any()

    /** Сбой Keystore не должен удалить признак запрета регистрации при его проверке. */
    override fun contains(key: String): Boolean = synchronized(lock) { preferences.contains(key) }

    /** Читает и расшифровывает значение; нечитаемая запись удаляется и считается отсутствующей. */
    override fun get(key: String): String? = synchronized(lock) {
        // Зашифрованное значение как оно лежит в файле.
        val stored = preferences.getString(key, null) ?: return null
        try {
            decrypt(stored)
        } catch (error: GeneralSecurityException) {
            discard(key, error)
        } catch (error: ProviderException) {
            discard(key, error)
        } catch (error: IllegalArgumentException) {
            discard(key, error)
        }
    }

    /** Шифрует и записывает значение; `null` удаляет запись. Отказ Keystore — событие журнала, не падение. */
    override fun set(key: String, value: String?) {
        synchronized(lock) {
            // Что положить в файл: шифр значения или ничего.
            val encrypted = if (value == null) null else encryptOrNull(value)
            if (value != null && encrypted == null) return
            // Запись сразу на диск: потеря UUID устройства — это новый пустой кошелёк.
            val saved = preferences.edit().apply {
                if (encrypted == null) remove(key) else putString(key, encrypted)
            }.commit()
            if (!saved) AppLog.note("секретное хранилище: запись на диск не удалась")
        }
    }

    /** Удаляет нечитаемую запись и пишет событие в журнал (без ключа и значения). */
    private fun discard(key: String, error: Exception): String? {
        AppLog.note("секретное хранилище: запись не читается и сброшена (${error.javaClass.simpleName})")
        preferences.edit().remove(key).apply()
        return null
    }

    /** Шифрует значение; при отказе Keystore возвращает `null` и пишет событие в журнал. */
    private fun encryptOrNull(value: String): String? =
        try {
            encrypt(value)
        } catch (error: GeneralSecurityException) {
            AppLog.note("секретное хранилище: шифрование не удалось (${error.javaClass.simpleName})")
            null
        } catch (error: ProviderException) {
            AppLog.note("секретное хранилище: шифрование не удалось (${error.javaClass.simpleName})")
            null
        }

    /** Шифрует строку: Base64 от «вектор инициализации + шифртекст с меткой подлинности». */
    private fun encrypt(value: String): String {
        // Шифр в режиме шифрования; вектор инициализации Keystore создаёт сам.
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        // Шифртекст вместе с меткой подлинности.
        val sealed = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(cipher.iv + sealed, Base64.NO_WRAP)
    }

    /** Расшифровывает строку, записанную [encrypt]; подделанная или чужая запись даёт исключение. */
    private fun decrypt(stored: String): String {
        // Байты записи: сначала вектор инициализации, за ним шифртекст.
        val bytes = Base64.decode(stored, Base64.NO_WRAP)
        require(bytes.size > IV_BYTES) { "stored value is shorter than the IV" }
        // Шифр в режиме расшифровки с вектором из записи.
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(TAG_BITS, bytes, 0, IV_BYTES))
        return String(cipher.doFinal(bytes, IV_BYTES, bytes.size - IV_BYTES), Charsets.UTF_8)
    }

    /** Ключ шифрования из Android Keystore; при первом обращении создаётся. */
    private fun secretKey(): SecretKey {
        // Системное хранилище ключей приложения.
        val keyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        // Ключ, созданный раньше.
        val existing = keyStore.getKey(StorageKeys.SECURE_KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing
        // Новый ключ AES-256 только для GCM; из Keystore его не достать.
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                StorageKeys.SECURE_KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(KEY_BITS)
                .build(),
        )
        return generator.generateKey()
    }

    /** Параметры шифрования. */
    private companion object {
        /** Имя системного хранилища ключей. */
        const val KEYSTORE = "AndroidKeyStore"

        /** Алгоритм, режим и дополнение шифра. */
        const val TRANSFORMATION = "AES/GCM/NoPadding"

        /** Длина ключа, бит. */
        const val KEY_BITS = 256

        /** Длина вектора инициализации GCM, байт. */
        const val IV_BYTES = 12

        /** Длина метки подлинности GCM, бит. */
        const val TAG_BITS = 128
    }
}
