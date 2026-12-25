/*
 * AndroidBackup.kt
 * Inly Android · Services · Копия переписки
 *
 * Что делает: копия переписки на Android (C-0065, ADR-070 § «Пересмотр»): скрытая папка приложения в Google Drive
 * пользователя, **включена по умолчанию** (флажок выключает); аккаунт Google спрашивается один раз, когда есть
 * резервная фраза; копия раз в сутки при уходе приложения в фон, «Создать сейчас», восстановление после восстановления
 * по фразе, новая обёртка после новой фразы. Состояние — для экрана Настройки → «Копия переписки».
 * Зачем: экраны (Гермес, Ф4a) работают с готовым состоянием и командами.
 * Связи: BackupService, DriveBackupStorage, DriveAccess, SecureStore, MainActivity (окно Google).
 * Только Android — в desktop/shared-excludes.txt.
 */

package chat.inly.messenger.services.backup

import android.app.PendingIntent
import android.content.Intent
import chat.inly.messenger.core.constants.StorageKeys
import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.services.storage.SecureStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.OkHttpClient
import java.io.File
import java.io.IOException

/** Доступ к облаку. */
public enum class BackupAccess {
    /** Ещё не проверяли. */
    UNKNOWN,

    /** Аккаунт Google выбран, доступ есть. */
    CONNECTED,

    /** Нужно выбрать аккаунт (не выбирали, отказались или доступ отозван) — кнопка «Выбрать аккаунт». */
    NEEDS_ACCOUNT,

    /** Google Play services нет — копия на этом телефоне невозможна. */
    UNAVAILABLE,
}

/**
 * Состояние копии для экрана.
 *
 * @property enabled флажок «Копия переписки» (по умолчанию вкл.).
 * @property access доступ к Google Drive.
 * @property lastAt время последней удачной копии, unix-с; `null` — не было.
 * @property options что кладём.
 * @property running копия или восстановление идёт.
 * @property problem последняя копия не записалась.
 * @property restored итог последнего возврата переписки из копии (после восстановления по фразе); `null` — не было.
 */
public data class BackupState(
    val enabled: Boolean = true,
    val access: BackupAccess = BackupAccess.UNKNOWN,
    val lastAt: Long? = null,
    val options: BackupOptions = BackupOptions(),
    val running: Boolean = false,
    val problem: BackupOutcome? = null,
    val restored: RestoreOutcome? = null,
)

/** Копия переписки для экранов (Настройки → «Копия переписки», шаг восстановления); подменяется в тестах экранов. */
public interface ChatBackup {
    /** Состояние для экрана. */
    public val state: StateFlow<BackupState>

    /** Подключить Google Drive: окно Google ([PendingIntent]) или `null` — доступ уже есть / невозможен. */
    public suspend fun connect(): PendingIntent?

    /** Ответ окна Google из `StartIntentSenderForResult`. */
    public suspend fun onConsent(data: Intent?)

    /** Флажок «Копия переписки». */
    public fun setEnabled(enabled: Boolean)

    /** Вложения и видео в копии. */
    public fun setOptions(options: BackupOptions)

    /** «Создать сейчас». */
    public suspend fun backupNow(): BackupOutcome

    /** Вернуть переписку из копии (после восстановления по фразе). */
    public suspend fun restore(): RestoreOutcome
}

/** Копия переписки на Android. */
public class AndroidBackup internal constructor(
    private val drive: DriveAccess,
    private val client: OkHttpClient,
    private val store: SecureStore,
    private val keys: BackupKeyStore,
    private val service: BackupService,
    private val tempDir: File,
    private val clock: () -> Long = System::currentTimeMillis,
) : ChatBackup {
    private val lock = Mutex()
    private val mutableState = MutableStateFlow(loadState())
    private val mutableAsk = MutableStateFlow(false)

    /** Восстановление по фразе ждёт доступа к Drive (ключ фразы в памяти). */
    @Volatile
    private var restorePending = false

    /** Состояние для экрана. */
    override val state: StateFlow<BackupState> = mutableState.asStateFlow()

    /**
     * Пора один раз спросить аккаунт Google: копия включена, фраза есть, аккаунт ещё не спрашивали. Activity вызывает
     * [connect] и показывает окно. После восстановления по фразе окно само не открывается: его зовёт кнопка на экране
     * итога, а вход в Google сразу за вводом слов выглядел обязательным (ERR-0391).
     */
    public val askAccount: StateFlow<Boolean> = mutableAsk.asStateFlow()

    init {
        refreshAsk()
    }

    /**
     * Подключить Google Drive (первый запуск, кнопка «Выбрать аккаунт»): доступ уже есть — сразу копия, `null`;
     * нужно окно Google — его PendingIntent (ответ — в [onConsent]); Play services нет — `null`.
     */
    override suspend fun connect(): PendingIntent? {
        if (!restorePending) store.set(StorageKeys.Secure.BACKUP_ASKED, "true")
        refreshAsk()
        return when (val grant = drive.grant()) {
            is DriveGrant.NeedsConsent -> grant.intent.also { access(BackupAccess.NEEDS_ACCOUNT) }
            is DriveGrant.Granted -> null.also {
                access(BackupAccess.CONNECTED)
                afterAccess()
            }
            DriveGrant.Unavailable -> null.also { access(BackupAccess.UNAVAILABLE) }
        }
    }

    /**
     * Ответ окна Google: аккаунт выбран — вернуть переписку (если ждёт) или сразу копия; отказ — ждёт кнопки
     * «Выбрать аккаунт».
     */
    override suspend fun onConsent(data: Intent?) {
        if (drive.fromConsent(data) == null) {
            access(BackupAccess.NEEDS_ACCOUNT)
            return
        }
        access(BackupAccess.CONNECTED)
        afterAccess()
    }

    private suspend fun afterAccess() {
        if (restorePending) restore() else backupNow()
    }

    /** Флажок «Копия переписки». Выключение не стирает копию в облаке (её стирают в Google Drive → Управление). */
    override fun setEnabled(enabled: Boolean) {
        store.set(StorageKeys.Secure.BACKUP_OFF, if (enabled) null else "true")
        mutableState.value = mutableState.value.copy(enabled = enabled, problem = null)
        refreshAsk()
    }

    /** Что класть в копию. */
    override fun setOptions(options: BackupOptions) {
        store.set(StorageKeys.Secure.BACKUP_MEDIA, options.media.toString())
        store.set(StorageKeys.Secure.BACKUP_VIDEO, options.video.toString())
        mutableState.value = mutableState.value.copy(options = options)
    }

    /** Приложение ушло в фон: копия, если включена, фраза есть и прошлой больше суток. Окон не показывает. */
    public suspend fun onBackground() {
        val current = mutableState.value
        val due = current.lastAt.let { it == null || clock() / MILLIS - it > DAY_SECONDS }
        if (current.enabled && due && keys.wraps().isNotEmpty()) backupNow()
    }

    /** «Создать сейчас». */
    override suspend fun backupNow(): BackupOutcome = run {
        val options = mutableState.value.options
        val outcome = withDrive<BackupOutcome>(BackupOutcome.NoAccess) { service.backup(it, options) }
        if (outcome is BackupOutcome.Saved) store.set(StorageKeys.Secure.BACKUP_LAST_AT, outcome.createdAt.toString())
        mutableState.value = mutableState.value.copy(
            lastAt = (outcome as? BackupOutcome.Saved)?.createdAt ?: mutableState.value.lastAt,
            problem = outcome.takeIf { it !is BackupOutcome.Saved },
        )
        outcome
    }

    /**
     * После восстановления по фразе (ключ фразы в памяти): вернуть переписку из копии в Google Drive. Нет доступа —
     * [RestoreOutcome.NoAccess]: экран вызывает [connect], затем снова сюда.
     */
    override suspend fun restore(): RestoreOutcome = run {
        withDrive<RestoreOutcome>(RestoreOutcome.NoAccess) { service.restore(it) }
            .also {
                AppLog.note("копия: восстановление — $it")
                restorePending = it == RestoreOutcome.NoAccess
                mutableState.value = mutableState.value.copy(restored = it)
                refreshAsk()
            }
    }

    /** Новая фраза записана: копия в облаке получает новую обёртку ключа (тело не перекачивается). */
    public suspend fun onPhraseChanged() {
        refreshAsk()
        if (!mutableState.value.enabled) return
        lock.withLock { withDrive(false) { service.rewrap(it) } }
    }

    /**
     * [block] с хранилищем Drive: токен без окна; 401 — токен сброшен и ещё одна попытка; сеть упала — [fallback].
     */
    private suspend fun <T> withDrive(fallback: T, block: suspend (BackupStorage) -> T): T {
        repeat(ATTEMPTS) {
            val token = token() ?: return fallback
            val storage = DriveBackupStorage(client, token, tempDir)
            val result = attempt(fallback, storage, block)
            if (!storage.unauthorized) return result
            drive.clear(token)
        }
        access(BackupAccess.NEEDS_ACCOUNT)
        return fallback
    }

    /** Токен без окна; нет — состояние доступа обновлено, `null`. */
    private suspend fun token(): String? = when (val grant = drive.grant()) {
        is DriveGrant.Granted -> grant.token.also { access(BackupAccess.CONNECTED) }
        is DriveGrant.NeedsConsent -> null.also { access(BackupAccess.NEEDS_ACCOUNT) }
        DriveGrant.Unavailable -> null.also { access(BackupAccess.UNAVAILABLE) }
    }

    /** [block] над [storage]; сеть упала — [fallback]. */
    private suspend fun <T> attempt(fallback: T, storage: BackupStorage, block: suspend (BackupStorage) -> T): T = try {
        block(storage)
    } catch (cancel: CancellationException) {
        throw cancel
    } catch (_: IOException) {
        fallback
    } catch (_: IllegalStateException) {
        fallback
    }

    private suspend fun <T> run(block: suspend () -> T): T = lock.withLock {
        mutableState.value = mutableState.value.copy(running = true)
        try {
            block()
        } finally {
            mutableState.value = mutableState.value.copy(running = false)
        }
    }

    private fun access(access: BackupAccess) {
        mutableState.value = mutableState.value.copy(access = access)
        refreshAsk()
    }

    /** Окно Google само — только у тех, кто записал фразу: с одним авто-ключом оно встало бы перед каждым новичком. */
    private fun refreshAsk() {
        val current = mutableState.value
        mutableAsk.value = current.enabled &&
            !restorePending &&
            current.access != BackupAccess.CONNECTED &&
            current.access != BackupAccess.UNAVAILABLE &&
            store.get(StorageKeys.Secure.BACKUP_ASKED) != "true" &&
            keys.hasPhrase
    }

    private fun loadState(): BackupState = BackupState(
        enabled = store.get(StorageKeys.Secure.BACKUP_OFF) != "true",
        lastAt = store.get(StorageKeys.Secure.BACKUP_LAST_AT)?.toLongOrNull(),
        options = BackupOptions(
            media = store.get(StorageKeys.Secure.BACKUP_MEDIA) == "true",
            video = store.get(StorageKeys.Secure.BACKUP_VIDEO) == "true",
        ),
    )

    private companion object {
        const val MILLIS = 1000L
        const val DAY_SECONDS = 86_400L
        const val ATTEMPTS = 2
    }
}
