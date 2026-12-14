/*
 * BackupService.kt
 * Inly Android · Services · Копия переписки
 *
 * Что делает: копия переписки в папке пользователя (C-0065, ADR-070, protocol/history-transfer.md § Б): собрать
 * переписку потоком кадров пакета истории, вложения — отдельными файлами `inly-media/` (только новые), записать
 * `<device_id>.inlybak`; восстановить по ключу фразы; перезаписать обёртку ключа после новой фразы.
 * Зачем: телефон потерян — переписка возвращается вместе с учётной записью по фразе; облако видит только шифротекст.
 * Связи: BackupStorage (папка), BackupFile, BackupMedia, BackupKeyStore, HistoryPackage, MessagesSession.
 * Тест — BackupServiceTest. Аналог на iOS — BackupService.swift.
 */

package chat.inly.messenger.services.backup

import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.models.messages.AttachmentKind
import chat.inly.messenger.models.messages.ChatMessage
import chat.inly.messenger.models.messages.MessageDelivery
import chat.inly.messenger.services.devices.ContactNames
import chat.inly.messenger.services.devices.FileRef
import chat.inly.messenger.services.devices.HistoryPackage
import chat.inly.messenger.services.messages.AttachmentFiles
import chat.inly.messenger.services.messages.AttachmentMime
import chat.inly.messenger.services.messages.MessagesSession
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Base64

/**
 * Что класть в копию.
 *
 * @property media вложения (по умолчанию нет — ADR-070).
 * @property video видео среди вложений.
 * @property mediaLimit предел вложений, байт.
 */
public data class BackupOptions(
    val media: Boolean = false,
    val video: Boolean = false,
    val mediaLimit: Long = MEDIA_LIMIT,
) {
    private companion object {
        const val MEDIA_LIMIT = 2L * 1024 * 1024 * 1024
    }
}

/** Итог записи копии. */
public sealed interface BackupOutcome {
    /** Записана; [createdAt] — unix-с, [mediaFiles] — вложений в копии. */
    public data class Saved(val createdAt: Long, val mediaFiles: Int) : BackupOutcome

    /** Нет резервной фразы — копию нечем открыть, не пишем. */
    public data object NoPhrase : BackupOutcome

    /** Телефон ещё без учётной записи. */
    public data object NoAccount : BackupOutcome

    /** Нет доступа к облаку: аккаунт не выбран или доступ отозван. */
    public data object NoAccess : BackupOutcome

    /** Облако не записало (сеть, место). */
    public data object Failed : BackupOutcome
}

/** Итог восстановления. */
public sealed interface RestoreOutcome {
    /** Переписка в базе: [messages] сообщений, [files] вложений. */
    public data class Imported(val messages: Int, val files: Int) : RestoreOutcome

    /** В папке нет копии. */
    public data object NotFound : RestoreOutcome

    /** Фраза не подходит к копии. */
    public data object WrongPhrase : RestoreOutcome

    /** Файл обрезан или испорчен. */
    public data object Corrupt : RestoreOutcome

    /** Восстановления по фразе не было — ключа нет. */
    public data object NoPhraseKey : RestoreOutcome

    /** Нет доступа к облаку (аккаунт не выбран) или облако не ответило. */
    public data object NoAccess : RestoreOutcome
}

/**
 * Копия переписки.
 *
 * @property messages переписка телефона.
 * @property keys ключ копии и обёртка ключом фразы.
 * @property deviceId id телефона учётной записи.
 * @property tempDir временные файлы (открытый текст живёт там только во время записи/чтения).
 * @property io диспетчер ввода-вывода.
 * @property clock время, мс.
 * @property names имена контактов (кадр `labels`).
 */
public class BackupService internal constructor(
    private val messages: () -> MessagesSession,
    private val keys: BackupKeyStore,
    private val deviceId: suspend () -> String?,
    private val tempDir: File,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val clock: () -> Long = System::currentTimeMillis,
    private val names: ContactNames = ContactNames(),
) {
    /** Записать копию в [storage]. */
    public suspend fun backup(storage: BackupStorage, options: BackupOptions = BackupOptions()): BackupOutcome {
        val wraps = keys.wraps()
        val id = deviceId()
        return when {
            wraps.isEmpty() -> BackupOutcome.NoPhrase
            id == null -> BackupOutcome.NoAccount
            else -> withContext(io) { write(storage, options, id, wraps) }
        }
    }

    /** Восстановить переписку из [storage] ключом фразы [phraseKey] (по умолчанию — от прошедшего восстановления). */
    public suspend fun restore(storage: BackupStorage, phraseKey: ByteArray? = null): RestoreOutcome {
        val key = phraseKey ?: keys.takeRecoveredPhraseKey() ?: return RestoreOutcome.NoPhraseKey
        val id = deviceId()
        return withContext(io) { read(storage, key, id) }
    }

    /** Новая фраза: перезаписать заголовок своей копии новой обёрткой; true — перезаписан (копии нет — тоже true). */
    public suspend fun rewrap(storage: BackupStorage): Boolean {
        val wraps = keys.wraps()
        val name = deviceId()?.let { it + EXTENSION } ?: return false
        if (wraps.isEmpty()) return false
        return withContext(io) {
            val temp = temp("rewrap")
            try {
                // Копия под другим MBK (прежний телефон, ещё не восстановлена) — новая обёртка её бы сломала.
                if (!own(storage, name, keys.mbk())) return@withContext true
                val found = storage.open(name)?.use { input ->
                    temp.outputStream().use { BackupFile.rewrap(input, it, wraps) }
                }
                found == null || (found && storage.write(name) { out -> temp.inputStream().use { it.copyTo(out) } })
            } finally {
                temp.delete()
            }
        }
    }

    /** Время своей копии в [storage] (unix-с) или `null` — копии нет. */
    public suspend fun lastBackupAt(storage: BackupStorage): Long? {
        val name = deviceId()?.let { it + EXTENSION } ?: return null
        return withContext(io) { storage.open(name)?.use(BackupFile::header)?.createdAt }
    }

    // ---- запись ----

    private fun write(
        storage: BackupStorage,
        options: BackupOptions,
        id: String,
        wraps: List<BackupWrap>,
    ): BackupOutcome {
        val session = messages()
        val chats = session.state.value.chats
        val mbk = keys.mbk()
        if (!preserveForeign(storage, id, mbk)) return BackupOutcome.Failed
        val existing = storage.mediaNames()
        val refs = if (options.media) {
            uploadMedia(storage, chats, session.attachmentFiles, mbk, existing, options)
        } else {
            emptyList()
        }
        val plain = temp("backup")
        try {
            val createdAt = clock() / MILLIS
            HistoryPackage.write(
                plain,
                chats,
                files = null,
                now = createdAt,
                refs = refs,
                labels = names.read(),
                profileName = names.readProfile(),
                channelKeys = names.readChannelKeys(),
            )
            val meta = BackupMeta(id, createdAt, wraps)
            val saved = storage.write(id + EXTENSION) { out ->
                plain.inputStream().use { BackupFile.write(out, it, plain.length(), mbk, meta) }
            }
            if (!saved) return BackupOutcome.Failed.also { AppLog.note("копия: папка не записалась") }
            // Вложения, на которые копия больше не ссылается, — после удачной записи основного файла.
            // Пока в папке лежит сохранённая чужая копия, её вложения (имена под другим MBK) не трогаем.
            val kept = refs.map { it.objectName }.toSet()
            if (storage.backups().all { it == id + EXTENSION }) {
                (existing - kept).forEach { storage.delete("${BackupMedia.DIR}/$it") }
            }
            AppLog.note("копия: записана, вложений ${refs.size}")
            return BackupOutcome.Saved(createdAt, refs.size)
        } finally {
            plain.delete()
        }
    }

    /** Копия [name] открывается нашим [mbk] (или её нет). */
    private fun own(storage: BackupStorage, name: String, mbk: ByteArray): Boolean {
        val header = storage.open(name)?.use(BackupFile::header) ?: return true
        return BackupCrypto.unwrapDataKey(mbk, header.dataKey, header.deviceId, header.createdAt) != null
    }

    /**
     * Своя по имени копия под другим MBK — копия прежнего телефона (тот же `device_id` после восстановления), ещё не
     * открытая: переложить в `<id>.<created_at>.inlybak`, а не затирать. false — переложить не удалось, не пишем.
     */
    private fun preserveForeign(storage: BackupStorage, id: String, mbk: ByteArray): Boolean {
        val name = id + EXTENSION
        if (own(storage, name, mbk)) return true
        val createdAt = storage.open(name)?.use(BackupFile::header)?.createdAt ?: return true
        val kept = storage.write("$id.$createdAt$EXTENSION") { out -> storage.open(name)?.use { it.copyTo(out) } }
        AppLog.note("копия: прежняя копия сохранена рядом ($kept)")
        return kept
    }

    /** Вложения новые первыми до предела; грузятся только те, которых нет в папке. */
    private fun uploadMedia(
        storage: BackupStorage,
        chats: Map<String, List<ChatMessage>>,
        files: AttachmentFiles?,
        mbk: ByteArray,
        existing: Set<String>,
        options: BackupOptions,
    ): List<FileRef> {
        if (files == null) return emptyList()
        // Сообщения с файлом на телефоне, новые первыми; видео — только если включено.
        val candidates = chats.values.flatten()
            .filter { it.delivery == MessageDelivery.SENT && it.attachment?.localFile != null }
            .filter { options.video || it.attachment?.kind != AttachmentKind.VIDEO }
            .sortedByDescending(ChatMessage::createdAt)
        val refs = mutableListOf<FileRef>()
        var total = 0L
        for (message in candidates) {
            // Файл вложения на телефоне; нет или сверх предела — мимо.
            val local = message.attachment?.localFile?.let(files::file)?.takeIf { it.isFile }
            if (local == null || total + local.length() > options.mediaLimit) continue
            storeMedia(storage, message, local, mbk, existing)?.let {
                refs += it
                total += local.length()
            }
        }
        return refs
    }

    /** Файл вложения в папку (если его там ещё нет) → ссылка для копии; не записался — `null`. */
    private fun storeMedia(
        storage: BackupStorage,
        message: ChatMessage,
        local: File,
        mbk: ByteArray,
        existing: Set<String>,
    ): FileRef? {
        // Имя и ключ файла — из MBK: тот же файл повторно не грузится.
        val name = BackupMedia.name(mbk, message.contactId, message.id)
        val key = BackupMedia.key(mbk, message.contactId, message.id)
        val stored = name in existing || storage.write("${BackupMedia.DIR}/$name") { out ->
            local.inputStream().use { BackupMedia.seal(it, out, key) }
        }
        return if (stored) {
            FileRef(
                contactId = message.contactId,
                messageId = message.id,
                objectName = name,
                key = encoder.encodeToString(key),
                size = local.length(),
            )
        } else {
            null
        }
    }

    // ---- восстановление ----

    private suspend fun read(storage: BackupStorage, phraseKey: ByteArray, id: String?): RestoreOutcome {
        // Своя копия по id первой, затем остальные от новых к старым; берём первую, что открылась этой фразой.
        val own = id?.let { it + EXTENSION }
        val others = newestFirst(storage).filter { it != own }
        val candidates = listOfNotNull(own?.takeIf { it in storage.backups() }) + others
        var failure: RestoreOutcome = RestoreOutcome.NotFound
        for (name in candidates) {
            val outcome = readOne(storage, name, phraseKey)
            if (outcome is RestoreOutcome.Imported) {
                // Сохранённая рядом копия прежнего телефона своё отслужила.
                if (name != own) storage.delete(name)
                return outcome
            }
            if (outcome == RestoreOutcome.Corrupt || failure == RestoreOutcome.NotFound) failure = outcome
        }
        return failure
    }

    /** Открыть и импортировать одну копию [name]. */
    private suspend fun readOne(storage: BackupStorage, name: String, phraseKey: ByteArray): RestoreOutcome {
        val plain = temp("restore")
        try {
            val result = storage.open(name)?.use { input ->
                plain.outputStream().use { out -> BackupFile.read(input, out) { keys.unwrap(phraseKey, it) } }
            }
            return when (result) {
                null -> RestoreOutcome.NotFound
                is BackupReadResult.Opened -> import(storage, plain, result)
                BackupReadResult.WrongKey -> RestoreOutcome.WrongPhrase
                BackupReadResult.NotBackup, BackupReadResult.Corrupt -> RestoreOutcome.Corrupt
            }
        } finally {
            plain.delete()
        }
    }

    /** Открытая копия [plain] → база телефона; вложения — из папки. */
    private suspend fun import(storage: BackupStorage, plain: File, opened: BackupReadResult.Opened): RestoreOutcome {
        val session = messages()
        // Ссылки на вложения в папке и сами чаты.
        val refs = mutableListOf<FileRef>()
        val labels = mutableMapOf<String, String>()
        val profile = StringBuilder()
        val channelKeys = mutableMapOf<String, Map<Int, String>>()
        val chats = plain.inputStream().use {
            HistoryPackage.read(
                it,
                files = null,
                refs = refs,
                labels = labels,
                profile = profile,
                channelKeys = channelKeys,
            )
        }
        if (channelKeys.isNotEmpty()) names.applyChannelKeys(channelKeys)
        val files = session.attachmentFiles?.let { restoreMedia(storage, chats, refs, it) } ?: 0
        session.importHistory(chats)
        if (labels.isNotEmpty()) names.apply(labels)
        if (profile.isNotBlank()) names.applyProfile(profile.toString())
        // Новой фразы ещё нет — берём ключ прежней копии: вложения в папке не придётся грузить заново.
        if (keys.wraps().isEmpty()) keys.adopt(opened.mbk)
        val count = chats.values.sumOf { it.size }
        AppLog.note("копия: восстановлено сообщений $count, вложений $files")
        return RestoreOutcome.Imported(count, files)
    }

    /** Вложения по ссылкам: расшифровать в папку вложений телефона и привязать к сообщениям; → сколько вернулось. */
    private fun restoreMedia(
        storage: BackupStorage,
        chats: MutableMap<String, MutableList<ChatMessage>>,
        refs: List<FileRef>,
        files: AttachmentFiles,
    ): Int = refs.count { ref -> restoreOne(storage, chats, ref, files) }

    /** Одно вложение по ссылке [ref]; true — файл на телефоне и привязан к сообщению. */
    private fun restoreOne(
        storage: BackupStorage,
        chats: MutableMap<String, MutableList<ChatMessage>>,
        ref: FileRef,
        files: AttachmentFiles,
    ): Boolean {
        // Вложение сообщения и ключ файла; нет того или другого — мимо.
        val attachment = chats[ref.contactId.lowercase()]
            ?.firstOrNull { it.id == ref.messageId.lowercase() }
            ?.attachment
        val key = runCatching { Base64.getUrlDecoder().decode(ref.key) }.getOrNull()
        if (attachment == null || key == null) return false
        val temp = temp("media")
        try {
            val opened = storage.open("${BackupMedia.DIR}/${ref.objectName}")
                ?.use { input -> temp.outputStream().use { BackupMedia.open(input, it, key) } } == true
            val name = if (opened) {
                temp.inputStream().use {
                    files.save(
                        it,
                        AttachmentMime.extension(attachment.mime, attachment.name),
                        if (attachment.kind == AttachmentKind.FILE) attachment.name else null,
                    )
                }
            } else {
                null
            }
            return name != null && HistoryPackage.attach(chats, ref.contactId, ref.messageId, name)
        } finally {
            temp.delete()
        }
    }

    /** Копии в папке от новых к старым (по времени в заголовке). */
    private fun newestFirst(storage: BackupStorage): List<String> = storage.backups()
        .mapNotNull { name -> storage.open(name)?.use(BackupFile::header)?.let { name to it.createdAt } }
        .sortedByDescending { it.second }
        .map { it.first }

    private fun temp(prefix: String): File = File.createTempFile("$prefix-", ".tmp", tempDir.also { it.mkdirs() })

    /** Константы копии. */
    public companion object {
        /** Расширение файла копии. */
        public const val EXTENSION: String = ".inlybak"

        private const val MILLIS = 1000L
        private val encoder = Base64.getUrlEncoder().withoutPadding()
    }
}
