/*
 * HistoryTransfer.kt
 * Inly Android · Services · Устройства
 *
 * Что делает: перенос истории телефон → привязанное устройство (C-0042, ADR-056, protocol/history-package.md): телефон
 * собирает пакет из своей истории (чаты и файлы вложений), шифрует ключом пакета по частям и загружает
 * `POST /v1/devices/history` + `PUT …/parts/{n}`; десктоп скачивает части, расшифровывает, сливает с историей
 * и стирает пакет.
 * Зачем: «что видишь на телефоне, то видишь на десктопе» — без хранения истории на сервере (ADR-014).
 * Связи: шифр — LabelsCipher (ключ пакета), история — MessagesSession.importHistory; общий для Android и десктопа;
 * тест — HistoryTransferTest; аналог на iOS — HistoryPackage.swift.
 */

package chat.inly.messenger.services.devices

import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.models.groups.GroupChat
import chat.inly.messenger.models.messages.AttachmentKind
import chat.inly.messenger.models.messages.ChatAttachment
import chat.inly.messenger.models.messages.ChatLocation
import chat.inly.messenger.models.messages.ChatMessage
import chat.inly.messenger.models.messages.ChatPoll
import chat.inly.messenger.models.messages.ChatSticker
import chat.inly.messenger.models.messages.MessageDelivery
import chat.inly.messenger.models.messages.PollBallot
import chat.inly.messenger.services.backend.AuthorizedGateway
import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.backend.dto.BackendJson
import chat.inly.messenger.services.channels.ChannelEpochKeyDto
import chat.inly.messenger.services.communication.call
import chat.inly.messenger.services.e2e.ArrivalDto
import chat.inly.messenger.services.e2e.LocationDto
import chat.inly.messenger.services.e2e.SosDto
import chat.inly.messenger.services.messages.AttachmentFiles
import chat.inly.messenger.services.messages.AttachmentMime
import chat.inly.messenger.services.messages.LabelsBox
import chat.inly.messenger.services.messages.LabelsCipher
import chat.inly.messenger.services.messages.MessagesSession
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.File
import java.io.InputStream
import java.security.PrivateKey
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** Миллисекунд в секунде: время в пакете — в секундах. */
private const val MILLIS_PER_SECOND = 1000L

/** Состояние переноса на этом устройстве. */
public enum class HistoryTransferState {
    /** Ничего не идёт. */
    IDLE,

    /** Телефон собирает и загружает пакет. */
    SENDING,

    /** Десктоп скачивает и разбирает пакет. */
    RECEIVING,

    /** Последний перенос завершён. */
    DONE,

    /** Последний перенос не удался. */
    FAILED,
}

/** Перенос истории (обе стороны). */
public class HistoryTransferService internal constructor(
    private val gateway: AuthorizedGateway,
    private val messages: () -> MessagesSession,
    private val tempDir: File,
    private val names: ContactNames = ContactNames(),
) {
    private val mutableState = MutableStateFlow(HistoryTransferState.IDLE)

    /** Что сейчас с переносом. */
    public val state: StateFlow<HistoryTransferState> = mutableState.asStateFlow()

    // ---- телефон ----

    /** Собрать пакет истории и загрузить его устройству [device] (его открытым ключом); true — загружен целиком. */
    public suspend fun send(device: LinkedDevice): Boolean {
        if (device.publicKey == null) return false
        if (mutableState.value == HistoryTransferState.SENDING) return false
        mutableState.value = HistoryTransferState.SENDING
        val plain = File.createTempFile("history-", ".plain", tempDir.also { it.mkdirs() })
        try {
            val session = messages()
            HistoryPackage.write(plain, session.state.value.chats, session.attachmentFiles)
            val size = uploadPackage(device, KIND_HISTORY, plain) ?: return failed("пакет не загрузился")
            AppLog.note("история: пакет $size Б загружен устройству")
            mutableState.value = HistoryTransferState.DONE
            return true
        } finally {
            plain.delete()
        }
    }

    /**
     * Пакет истории новому телефону этой учётной записи (C-0065, ADR-070): `kind: transfer`,
     * адрес — свой [ownDeviceId], ключ пакета — ECIES на одноразовый ключ [agreementSpki] из QR.
     * Нужна открытая заявка `/v1/account/transfer`.
     * true — загружен целиком.
     */
    public suspend fun sendTransfer(ownDeviceId: String, agreementSpki: String): Boolean {
        if (mutableState.value == HistoryTransferState.SENDING) return false
        mutableState.value = HistoryTransferState.SENDING
        val plain = File.createTempFile("transfer-", ".plain", tempDir.also { it.mkdirs() })
        try {
            val session = messages()
            HistoryPackage.write(
                plain,
                session.state.value.chats,
                session.attachmentFiles,
                labels = names.read(),
                profileName = names.readProfile(),
                channelKeys = names.readChannelKeys(),
            )
            val target = LinkedDevice(id = ownDeviceId, role = "primary", publicKey = agreementSpki)
            val size = uploadPackage(target, KIND_TRANSFER, plain) ?: return failed("пакет переноса не загрузился")
            AppLog.note("перенос: пакет $size Б загружен")
            mutableState.value = HistoryTransferState.DONE
            return true
        } finally {
            plain.delete()
        }
    }

    /**
     * Снимок фото из книги [photos] (id контакта → байты миниатюры) устройству [device] пакетом `kind: photos`
     * (C-0043, ADR-057); состояние переноса истории не трогает. true — загружен целиком.
     */
    public suspend fun sendPhotos(device: LinkedDevice, photos: Map<String, ByteArray>): Boolean {
        if (device.publicKey == null) return false
        val plain = File.createTempFile("photos-", ".plain", tempDir.also { it.mkdirs() })
        try {
            PhotosPackage.write(plain, photos)
            val size = uploadPackage(device, KIND_PHOTOS, plain)
            AppLog.note(
                if (size != null) {
                    "фото книги: снимок ${photos.size} шт., $size Б загружен устройству"
                } else {
                    "фото книги: снимок не загрузился"
                }
            )
            return size != null
        } finally {
            plain.delete()
        }
    }

    /** Зашифровать [plain] ключом пакета и загрузить устройству [device]; размер шифротекста или null. */
    private suspend fun uploadPackage(device: LinkedDevice, kind: String, plain: File): Long? {
        val publicKey = device.publicKey ?: return null
        val key = ByteArray(KEY_BYTES).also(random::nextBytes)
        val box = LabelsCipher.seal(publicKey, encoder.encodeToString(key))
        val chunks = ((plain.length() + CHUNK - 1) / CHUNK).toInt()
        val size = plain.length() + chunks.toLong() * OVERHEAD
        val created = gateway.call(
            POST,
            HISTORY,
            BackendJson.format.encodeToString(CreateDto.serializer(), CreateDto(device.id, size, BoxDto.of(box), kind)),
            CreatedDto.serializer(),
        )
        val id = (created as? BackendResult.Success)?.value?.id ?: return null
        plain.inputStream().use { input ->
            for (index in 0 until chunks) {
                val part = HistoryCrypto.seal(key, input.readChunk())
                if (!upload(id, index, part)) return null
            }
        }
        return size
    }

    private suspend fun upload(id: String, index: Int, part: ByteArray): Boolean {
        val body = Base64.getEncoder().encodeToString(part)
        repeat(RETRIES) {
            if (gateway.send(
                    PUT,
                    "$HISTORY/$id/parts/$index",
                    body,
                    binary = false,
                    rawBody = true
                ) is BackendResult.Success
            ) {
                return true
            }
        }
        return false
    }

    // ---- десктоп ----

    /** Готовые пакеты этому устройству (кадр history_ready мог потеряться). */
    public suspend fun pending(): List<HistoryReady> = pendingOf(HISTORY)

    /** Готовые снимки фото из книги этому устройству (кадр photos_ready мог потеряться, C-0043). */
    public suspend fun pendingPhotos(): List<HistoryReady> = pendingOf("$HISTORY?kind=$KIND_PHOTOS")

    /** Готовый пакет переноса этому телефону (C-0065): после claim, кадра нет. */
    public suspend fun pendingTransfer(): List<HistoryReady> = pendingOf("$HISTORY?kind=$KIND_TRANSFER")

    private suspend fun pendingOf(path: String): List<HistoryReady> =
        when (val reply = gateway.call(GET, path, null, ListDto.serializer())) {
            is BackendResult.Success -> reply.value.transfers.map { HistoryReady(it.id, it.parts, it.box.toBox()) }
            is BackendResult.Failure -> emptyList()
        }

    /**
     * Скачать пакет [ready], открыть закрытым ключом устройства [privateKey], слить историю, стереть пакет;
     * true — импортирован.
     */
    public suspend fun receive(ready: HistoryReady, privateKey: PrivateKey): Boolean {
        if (mutableState.value == HistoryTransferState.RECEIVING) return false
        mutableState.value = HistoryTransferState.RECEIVING
        val plain = File.createTempFile("history-", ".plain", tempDir.also { it.mkdirs() })
        try {
            download(ready, privateKey, plain)?.let { reason -> return failed(reason) }
            val session = messages()
            val labels = mutableMapOf<String, String>()
            val profile = StringBuilder()
            val channelKeys = mutableMapOf<String, Map<Int, String>>()
            val chats = plain.inputStream().use {
                HistoryPackage.read(
                    it,
                    session.attachmentFiles,
                    labels = labels,
                    profile = profile,
                    channelKeys = channelKeys,
                )
            }
            session.importHistory(chats)
            if (channelKeys.isNotEmpty()) names.applyChannelKeys(channelKeys)
            if (labels.isNotEmpty()) names.apply(labels)
            if (profile.isNotBlank()) names.applyProfile(profile.toString())
            gateway.send(DELETE, "$HISTORY/${ready.id}", null, binary = false)
            AppLog.note("история: импортировано чатов ${chats.size}, сообщений ${chats.values.sumOf { it.size }}")
            mutableState.value = HistoryTransferState.DONE
            return true
        } finally {
            plain.delete()
        }
    }

    /**
     * Скачать снимок фото [ready] (C-0043), открыть, стереть на сервере;
     * id контакта → байты, или null — не удалось.
     */
    public suspend fun receivePhotos(ready: HistoryReady, privateKey: PrivateKey): Map<String, ByteArray>? {
        val plain = File.createTempFile("photos-", ".plain", tempDir.also { it.mkdirs() })
        try {
            download(ready, privateKey, plain)?.let { reason ->
                AppLog.note("фото книги: $reason")
                return null
            }
            val photos = plain.inputStream().use(PhotosPackage::read) ?: return null
            gateway.send(DELETE, "$HISTORY/${ready.id}", null, binary = false)
            AppLog.note("фото книги: получено ${photos.size} шт.")
            return photos
        } finally {
            plain.delete()
        }
    }

    /** Скачать и расшифровать части [ready] в [plain]; null — удачно, иначе причина. */
    private suspend fun download(ready: HistoryReady, privateKey: PrivateKey, plain: File): String? {
        val key = LabelsCipher.open(privateKey, ready.box)?.let(decoder::decode) ?: return "ключ пакета не открылся"
        plain.outputStream().use { out ->
            for (index in 0 until ready.parts) {
                val reply = gateway.send(GET, "$HISTORY/${ready.id}/parts/$index", null, binary = true)
                val bytes = (reply as? BackendResult.Success)?.value?.let(Base64.getDecoder()::decode)
                    ?: return "часть $index не скачалась"
                out.write(HistoryCrypto.open(key, bytes) ?: return "часть $index не расшифровалась")
            }
        }
        return null
    }

    private fun failed(reason: String): Boolean {
        AppLog.note("история: $reason")
        mutableState.value = HistoryTransferState.FAILED
        return false
    }

    /** Следующий кусок открытого текста (до [CHUNK] байт). */
    private fun InputStream.readChunk(): ByteArray {
        val buffer = ByteArray(CHUNK.toInt())
        var read = 0
        while (read < buffer.size) {
            val n = read(buffer, read, buffer.size - read)
            if (n < 0) break
            read += n
        }
        return buffer.copyOf(read)
    }

    private companion object {
        const val GET = "GET"
        const val POST = "POST"
        const val PUT = "PUT"
        const val DELETE = "DELETE"
        const val HISTORY = "v1/devices/history"
        const val KIND_HISTORY = "history"
        const val KIND_PHOTOS = "photos"
        const val KIND_TRANSFER = "transfer"
        const val KEY_BYTES = 32
        const val CHUNK = 524_288L
        const val OVERHEAD = 28
        const val RETRIES = 3
        val random = SecureRandom()
        val encoder: Base64.Encoder = Base64.getUrlEncoder().withoutPadding()
        val decoder: Base64.Decoder = Base64.getUrlDecoder()
    }
}

/**
 * Готовый пакет истории.
 *
 * @property id id пакета.
 * @property parts частей.
 * @property box ключ пакета, ECIES ключом этого устройства.
 */
public data class HistoryReady(val id: String, val parts: Int, val box: LabelsBox)

/** Часть пакета: iv(12) ‖ AES-256-GCM ‖ тег(16). */
internal object HistoryCrypto {
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128
    private val random = SecureRandom()

    fun seal(key: ByteArray, plain: ByteArray): ByteArray {
        val iv = ByteArray(IV_BYTES).also(random::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, iv))
        return iv + cipher.doFinal(plain)
    }

    fun open(key: ByteArray, part: ByteArray): ByteArray? = runCatching {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, part, 0, IV_BYTES))
        cipher.doFinal(part, IV_BYTES, part.size - IV_BYTES)
    }.getOrNull()
}

/** Открытый текст пакета — поток кадров `u32 длина ‖ заголовок JSON ‖ тело` (protocol/history-package.md). */
internal object HistoryPackage {
    /** Предел файлов вложений в пакете, байт. */
    const val FILES_LIMIT: Long = 300L * 1024 * 1024

    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = true
        encodeDefaults = true
    }

    /**
     * Пишет пакет из [chats] в [file]; файлы вложений из [files] — новые первыми до [FILES_LIMIT]; [refs] — ссылки на
     * вложения копии в облаке (C-0065, кадры `file_ref`) вместо файлов; [labels] — имена контактов (кадр `labels`);
     * [profileName] — своё имя профиля (кадр `profile`, ERR-0101), пустое — кадра нет.
     */
    fun write(
        file: File,
        chats: Map<String, List<ChatMessage>>,
        files: AttachmentFiles?,
        now: Long = System.currentTimeMillis() / MILLIS_PER_SECOND,
        refs: List<FileRef> = emptyList(),
        labels: Map<String, String> = emptyMap(),
        profileName: String = "",
        channelKeys: Map<String, Map<Int, String>> = emptyMap(),
    ) {
        DataOutputStream(file.outputStream().buffered()).use { out ->
            out.frame("""{"type":"history","version":1,"created_at":$now}""", ByteArray(0))
            if (labels.isNotEmpty()) {
                out.frame(json.encodeToString(LabelsFrame.serializer(), LabelsFrame(labels = labels)), ByteArray(0))
            }
            if (profileName.isNotBlank()) {
                val header = json.encodeToString(ProfileFrame.serializer(), ProfileFrame(name = profileName))
                out.frame(header, ByteArray(0))
            }
            if (channelKeys.isNotEmpty()) {
                val frame = ChannelKeysFrame(
                    keys = channelKeys.mapValues { (_, eps) -> eps.map { (ep, k) -> ChannelEpochKeyDto(ep, k) } },
                )
                out.frame(json.encodeToString(ChannelKeysFrame.serializer(), frame), ByteArray(0))
            }
            for ((contactId, list) in chats) {
                val sent = list.filter { it.packable(now) }
                if (sent.isEmpty()) continue
                // Таймер личного чата — последняя строка `svc: "dt"` (C-0068); у группы — открытое поле группы.
                val timer = sent.lastOrNull(ChatMessage::isService)?.disappearSet?.takeIf { it > 0 }
                val header = json.encodeToString(
                    ChatFrame.serializer(),
                    ChatFrame(contactId = contactId, disappearS = timer, messages = sent.map(HistoryMessage::of))
                )
                out.frame(header, ByteArray(0))
            }
            for (ref in refs) out.frame(json.encodeToString(FileRef.serializer(), ref), ByteArray(0))
            if (files == null) return@use
            var total = 0L
            val withFiles = chats.values.flatten().filter { it.packable(now) && it.attachment?.localFile != null }
                .sortedByDescending(ChatMessage::createdAt)
            for (message in withFiles) {
                total = out.fileFrame(message, files, total)
            }
        }
    }

    /**
     * Сообщение идёт в пакет: принято сервером и не истекло к [now] (C-0068, history-package.md); строки таймера
     * группы — локальные (таймер группы открыт на сервере), в пакет не идут.
     */
    private fun ChatMessage.packable(now: Long): Boolean =
        delivery == MessageDelivery.SENT && !isExpired(now) && !(isService && GroupChat.isGroup(contactId))

    /** Кадр файла вложения [message]; возвращает занятое место — без файла или сверх [FILES_LIMIT] не растёт. */
    private fun DataOutputStream.fileFrame(
        message: ChatMessage,
        files: AttachmentFiles,
        total: Long,
    ): Long {
        val local = files.file(message.attachment?.localFile ?: return total)
        if (!local.isFile || total + local.length() > FILES_LIMIT) return total
        val header = "{\"type\":\"file\",\"contact_id\":\"${message.contactId}\"," +
            "\"message_id\":\"${message.id}\",\"size\":${local.length()}}"
        frame(header, local.readBytes())
        return total + local.length()
    }

    /**
     * Читает пакет: id контакта → сообщения; файлы пишутся в [files] и привязываются к сообщениям; ссылки на вложения
     * копии (`file_ref`) складываются в [refs], имена контактов (`labels`) — в [labels], своё имя (`profile`) —
     * в [profile].
     */
    fun read(
        input: InputStream,
        files: AttachmentFiles?,
        refs: MutableList<FileRef>? = null,
        labels: MutableMap<String, String>? = null,
        profile: StringBuilder? = null,
        now: Long = System.currentTimeMillis() / MILLIS_PER_SECOND,
        channelKeys: MutableMap<String, Map<Int, String>>? = null,
    ): MutableMap<String, MutableList<ChatMessage>> {
        val chats = mutableMapOf<String, MutableList<ChatMessage>>()
        val data = DataInputStream(input.buffered())
        // Кадры читаются, пока не кончится поток или не испортится пакет.
        while (readFrame(data, chats, files, refs, labels, profile, channelKeys)) {
            // Один кадр за вызов.
        }
        // Истёкшие за время переноса — не берутся (C-0068); их файлы, если уже записаны, удаляются.
        for (list in chats.values) {
            list.filter { it.isExpired(now) }.mapNotNull { it.attachment?.localFile }.forEach { files?.remove(it) }
            list.removeAll { it.isExpired(now) }
        }
        chats.values.removeAll { it.isEmpty() }
        return chats
    }

    /** Привязать файл [name] из [files] к вложению сообщения [messageId] чата [contactId]; true — привязан. */
    fun attach(
        chats: MutableMap<String, MutableList<ChatMessage>>,
        contactId: String,
        messageId: String,
        name: String,
    ): Boolean {
        val list = chats[contactId.lowercase()] ?: return false
        val index = list.indexOfFirst { it.id == messageId.lowercase() }
        val attachment = list.getOrNull(index)?.attachment ?: return false
        list[index] = list[index].copy(attachment = attachment.copy(localFile = name))
        return true
    }

    /** Разбирает один кадр в [chats]; false — поток кончился или пакет испорчен. */
    private fun readFrame(
        data: DataInputStream,
        chats: MutableMap<String, MutableList<ChatMessage>>,
        files: AttachmentFiles?,
        refs: MutableList<FileRef>?,
        labels: MutableMap<String, String>? = null,
        profile: StringBuilder? = null,
        channelKeys: MutableMap<String, Map<Int, String>>? = null,
    ): Boolean {
        val length = try {
            data.readInt()
        } catch (_: EOFException) {
            return false
        }
        // Негодная длина кадра даёт пустой заголовок: разбор ниже его отбросит.
        val header = if (length in 1..MAX_HEADER) {
            ByteArray(length).also(data::readFully).toString(Charsets.UTF_8)
        } else {
            ""
        }
        val obj = runCatching { json.parseToJsonElement(header) as? JsonObject }.getOrNull()
        if (obj == null) return false
        val size = (obj["size"] as? JsonPrimitive)?.contentOrNull?.toLongOrNull() ?: 0L
        when ((obj["type"] as? JsonPrimitive)?.contentOrNull) {
            "chat" -> readChat(header, chats)
            "file" -> readFileFrame(data, obj, size, chats, files)
            "file_ref" -> runCatching { json.decodeFromString(FileRef.serializer(), header) }.getOrNull()
                ?.let { refs?.add(it) }
            "labels", "profile" -> readNames(header, labels, profile)
            "channel_keys" -> runCatching { json.decodeFromString(ChannelKeysFrame.serializer(), header) }.getOrNull()
                ?.let { frame -> channelKeys?.putAll(frame.models()) }
            else -> data.skipFully(size)
        }
        return true
    }

    /** Кадр имён: имена контактов (`labels`) — в [labels], своё имя (`profile`) — в [profile]. */
    private fun readNames(header: String, labels: MutableMap<String, String>?, profile: StringBuilder?) {
        runCatching { json.decodeFromString(LabelsFrame.serializer(), header) }.getOrNull()
            ?.let { frame -> labels?.putAll(frame.labels.mapKeys { it.key.lowercase() }) }
        runCatching { json.decodeFromString(ProfileFrame.serializer(), header) }.getOrNull()?.let { frame ->
            profile?.clear()
            profile?.append(frame.name)
        }
    }

    /** Кадр чата: сообщения добавляются к списку своего контакта; неразборчивый кадр — мимо. */
    private fun readChat(header: String, chats: MutableMap<String, MutableList<ChatMessage>>) {
        // Разобранный кадр чата.
        val frame = runCatching {
            json.decodeFromString(ChatFrame.serializer(), header)
        }.getOrNull() ?: return
        // id контакта в нижнем регистре — так он хранится в истории.
        val contactId = frame.contactId.lowercase()
        chats.getOrPut(contactId) { mutableListOf() } += frame.messages.mapNotNull { it.toModel(contactId) }
    }

    /** Кадр файла: байты пишутся в [files] и привязываются к сообщению; чужой кадр — мимо. */
    private fun readFileFrame(
        data: DataInputStream,
        obj: JsonObject,
        size: Long,
        chats: MutableMap<String, MutableList<ChatMessage>>,
        files: AttachmentFiles?,
    ) {
        val bytes = ByteArray(size.toInt()).also(data::readFully)
        val contactId = (obj["contact_id"] as? JsonPrimitive)?.contentOrNull?.lowercase()
        val messageId = (obj["message_id"] as? JsonPrimitive)?.contentOrNull?.lowercase()
        val list = contactId?.let(chats::get) ?: return
        val index = list.indexOfFirst { it.id == messageId }
        val attachment = list.getOrNull(index)?.attachment ?: return
        val name = files?.write(
            bytes,
            AttachmentMime.extension(attachment.mime, attachment.name),
            if (attachment.kind == AttachmentKind.FILE) attachment.name else null
        ) ?: return
        list[index] = list[index].copy(attachment = attachment.copy(localFile = name))
    }

    private fun DataInputStream.skipFully(count: Long) {
        var left = count
        while (left > 0) {
            val n = skip(left)
            if (n <= 0) {
                if (read() < 0) return
                left -= 1
            } else {
                left -= n
            }
        }
    }

    private fun DataOutputStream.frame(header: String, body: ByteArray) {
        val bytes = header.toByteArray(Charsets.UTF_8)
        writeInt(bytes.size)
        write(bytes)
        write(body)
    }

    private const val MAX_HEADER = 64 * 1024 * 1024
}

/**
 * Имена контактов в пакете (ERR-0091): id контакта → имя.
 *
 * @property type всегда `labels`.
 * @property labels id контакта → имя.
 */
@Serializable
internal data class LabelsFrame(
    val type: String = "labels",
    val labels: Map<String, String>,
)

/**
 * Ключи эпох каналов в пакете (C-0073, history-package.md): без них новое устройство ждёт ключ от авторов.
 *
 * @property type всегда `channel_keys`.
 * @property keys id канала → ключи эпох.
 */
@Serializable
internal data class ChannelKeysFrame(
    val type: String = "channel_keys",
    val keys: Map<String, List<ChannelEpochKeyDto>> = emptyMap(),
) {
    /** Группа (нижний регистр) → эпоха → base64 ключа. */
    fun models(): Map<String, Map<Int, String>> =
        keys.entries.associate { (g, list) -> g.lowercase() to list.associate { it.ep to it.k } }
}

/**
 * Своё имя профиля в пакете (ERR-0101): имя, которое видит собеседник, живёт только на телефоне.
 *
 * @property type всегда `profile`.
 * @property name имя.
 */
@Serializable
internal data class ProfileFrame(
    val type: String = "profile",
    val name: String,
)

/**
 * Ссылка на вложение копии в облаке (C-0065, protocol/history-transfer.md): файл `inly-media/<object>`, свой ключ.
 *
 * @property type всегда `file_ref`.
 * @property contactId чат.
 * @property messageId сообщение.
 * @property objectName имя файла в `inly-media/`.
 * @property key ключ AES-256 файла, base64url.
 * @property size байт открытого файла.
 */
@Serializable
internal data class FileRef(
    val type: String = "file_ref",
    @SerialName("contact_id") val contactId: String,
    @SerialName("message_id") val messageId: String,
    @SerialName("object") val objectName: String,
    val key: String,
    val size: Long,
)

@Serializable
internal data class ChatFrame(
    val type: String = "chat",
    @SerialName("contact_id") val contactId: String,
    @SerialName("disappear_s") val disappearS: Int? = null,
    val messages: List<HistoryMessage>,
)

/**
 * Опрос группы в пакете истории (C-0070): итог на момент сборки — голоса номерами вариантов по `member_id`.
 *
 * @property q вопрос.
 * @property o варианты.
 * @property multi можно несколько.
 * @property anon анонимный.
 * @property votes голоса по `member_id`.
 * @property closed закрыт автором.
 */
@Serializable
internal data class HistoryPoll(
    val q: String,
    val o: List<String>,
    val multi: Boolean = false,
    val anon: Boolean = false,
    val votes: Map<String, List<Int>> = emptyMap(),
    val closed: Boolean = false,
) {
    /** Модель: голоса без времени — любой живой голос новее них. */
    fun model(): ChatPoll? = ChatPoll(
        question = q,
        options = o,
        multi = multi,
        anon = anon,
        ballots = votes.mapValues { (_, c) -> PollBallot(c, 0, 0) },
        closed = closed,
    ).takeIf { o.size in ChatPoll.MIN_OPTIONS..ChatPoll.MAX_OPTIONS }

    /** Преобразование из модели. */
    companion object {
        /** Запись по опросу [poll]; отозванные голоса не пишутся. */
        fun of(poll: ChatPoll): HistoryPoll = HistoryPoll(
            q = poll.question,
            o = poll.options,
            multi = poll.multi,
            anon = poll.anon,
            votes = poll.ballots.filterValues { it.choices.isNotEmpty() }.mapValues { (_, b) -> b.choices },
            closed = poll.closed,
        )
    }
}

/** Живую точку пакет не переносит: чужая сборка могла записать её, координаты не берём. */
private fun LocationDto.finishedModel(): ChatLocation? = model()?.let { if (it.isLive) it.finished() else it }

/**
 * Сообщение в пакете истории (protocol/history-package.md).
 *
 * @property shop тихое изменение списка покупок группы (C-0112).
 * @property cal тихое изменение календаря группы (C-0115).
 * @property alb тихое изменение альбома группы (C-0116).
 * @property ar отметка «Я дома / доехал» (C-0121).
 * @property loc геопозиция (C-0118); трансляция — уже завершённая.
 * @property sos SOS или отбой (C-0117).
 */
@Serializable
internal data class HistoryMessage(
    val id: String,
    @SerialName("client_id") val clientId: String? = null,
    val outgoing: Boolean,
    val text: String? = null,
    @SerialName("reply_to") val replyTo: String? = null,
    val forwarded: Boolean = false,
    @SerialName("created_at") val createdAt: Long,
    @SerialName("edited_at") val editedAt: Long? = null,
    val deleted: Boolean = false,
    @SerialName("delivered_at") val deliveredAt: Long? = null,
    @SerialName("read_at") val readAt: Long? = null,
    @SerialName("reaction_mine") val reactionMine: String? = null,
    @SerialName("reaction_peer") val reactionPeer: String? = null,
    val attachment: HistoryAttachment? = null,
    @SerialName("sender_member_id") val senderMemberId: String? = null,
    @SerialName("sender_name") val senderName: String? = null,
    @SerialName("member_reactions") val memberReactions: Map<String, String>? = null,
    val mentions: List<chat.inly.messenger.services.e2e.MentionDto>? = null,
    @SerialName("link_preview") val linkPreview: chat.inly.messenger.services.e2e.LinkPreviewDto? = null,
    @SerialName("expires_at") val expiresAt: Long? = null,
    val service: String? = null,
    @SerialName("disappear_s") val disappearS: Int? = null,
    val poll: HistoryPoll? = null,
    val sticker: chat.inly.messenger.services.e2e.StickerDto? = null,
    val shop: chat.inly.messenger.services.e2e.ShoppingDto? = null,
    val cal: chat.inly.messenger.services.e2e.CalendarDto? = null,
    val alb: chat.inly.messenger.services.e2e.AlbumDto? = null,
    val ar: ArrivalDto? = null,
    val loc: LocationDto? = null,
    val sos: SosDto? = null,
) {
    /** Покупки, календарь и альбомы бывают только в группе и только с верным содержимым. */
    private fun groupDataFits(contactId: String): Boolean {
        val checks = listOfNotNull(
            shop?.let { it.model() != null },
            cal?.let { it.model() != null },
            alb?.complete(attachment != null),
        )
        return checks.isEmpty() || (GroupChat.isGroup(contactId) && checks.all { it })
    }

    fun toModel(contactId: String): ChatMessage? {
        if (id.isBlank()) return null
        if (!groupDataFits(contactId)) return null
        // Неизвестное сервисное — мимо (как в ленте, e2e.md).
        if (service != null && service != SERVICE_TIMER) return null
        val timer = disappearS?.takeIf { service == SERVICE_TIMER }?.coerceAtLeast(0)
        if (service == SERVICE_TIMER && timer == null) return null
        return ChatMessage(
            id = id.lowercase(),
            clientId = clientId,
            contactId = contactId,
            outgoing = outgoing,
            text = text,
            replyTo = replyTo?.lowercase(),
            forwarded = forwarded,
            createdAt = createdAt,
            editedAt = editedAt,
            deleted = deleted,
            deliveredAt = deliveredAt,
            readAt = readAt,
            reactionMine = reactionMine,
            reactionPeer = reactionPeer,
            delivery = MessageDelivery.SENT,
            attachment = attachment?.toModel(),
            senderMemberId = senderMemberId?.lowercase(),
            senderName = senderName,
            memberReactions = memberReactions.orEmpty().mapKeys { it.key.lowercase() },
            mentions = mentions.orEmpty().map { it.model() },
            linkPreview = linkPreview?.model(),
            poll = poll?.model(),
            sticker = sticker?.model(),
            shop = shop?.model(),
            cal = cal?.model(),
            alb = alb?.model(),
            arrivalMark = ar?.model(),
            location = loc?.finishedModel(),
            sos = sos?.model(),
            // Срок исчезающего — `expires_at` (`dt` в пакете не пишется); строка таймера — `disappear_s`.
            disappearS = expiresAt?.let { (it - createdAt).toInt() }?.takeIf { it > 0 },
            expiresAt = expiresAt,
            disappearSet = timer,
        )
    }

    companion object {
        fun of(message: ChatMessage): HistoryMessage = HistoryMessage(
            id = message.id,
            clientId = message.clientId,
            outgoing = message.outgoing,
            text = message.text,
            replyTo = message.replyTo,
            forwarded = message.forwarded,
            createdAt = message.createdAt,
            editedAt = message.editedAt,
            deleted = message.deleted,
            deliveredAt = message.deliveredAt,
            readAt = message.readAt,
            reactionMine = message.reactionMine,
            reactionPeer = message.reactionPeer,
            attachment = message.attachment?.let(HistoryAttachment::of),
            senderMemberId = message.senderMemberId,
            senderName = message.senderName,
            memberReactions = message.memberReactions.takeIf { it.isNotEmpty() },
            mentions = chat.inly.messenger.services.e2e.MentionDto.of(message.mentions),
            linkPreview = message.linkPreview?.let(chat.inly.messenger.services.e2e.LinkPreviewDto::of),
            poll = message.poll?.let(HistoryPoll::of),
            sticker = message.sticker?.let(chat.inly.messenger.services.e2e.StickerDto::of),
            shop = message.shop?.let(chat.inly.messenger.services.e2e.ShoppingDto::of),
            cal = message.cal?.let(chat.inly.messenger.services.e2e.CalendarDto::of),
            alb = message.alb?.let(chat.inly.messenger.services.e2e.AlbumDto::of),
            ar = message.displayArrival?.let(ArrivalDto::of),
            loc = message.displayLocation?.let(LocationDto::packed),
            sos = message.displaySos?.let(SosDto::of),
            expiresAt = message.expiresAt,
            service = SERVICE_TIMER.takeIf { message.isService },
            disappearS = message.disappearSet,
        )

        /** Сервисная строка таймера исчезающих (`service: "dt"`, history-package.md). */
        const val SERVICE_TIMER = "dt"
    }
}

/** Вложение в пакете истории (без файла: файл — отдельным кадром). */
@Serializable
internal data class HistoryAttachment(
    val kind: String,
    val mime: String,
    val size: Long,
    val name: String? = null,
    @SerialName("duration_ms") val durationMs: Int? = null,
    val width: Int? = null,
    val height: Int? = null,
    @SerialName("video_note") val videoNote: Boolean? = null,
    @SerialName("sticker_emoji") val stickerEmoji: String? = null,
) {
    fun toModel(): ChatAttachment? {
        val kind = AttachmentKind.entries.firstOrNull { it.wire == kind } ?: return null
        return ChatAttachment(
            kind = kind,
            mime = mime,
            size = size,
            name = name,
            durationMs = durationMs,
            width = width,
            height = height,
            videoNote = videoNote == true,
        ).let { it.copy(stickerEmoji = stickerEmoji?.takeIf { e -> it.canBeSticker && ChatSticker.isEmoji(e) }) }
    }

    companion object {
        fun of(attachment: ChatAttachment): HistoryAttachment = HistoryAttachment(
            kind = attachment.kind.wire,
            mime = attachment.mime,
            size = attachment.size,
            name = attachment.name,
            durationMs = attachment.durationMs,
            width = attachment.width,
            height = attachment.height,
            videoNote = attachment.videoNote.takeIf { it },
            stickerEmoji = attachment.stickerEmoji,
        )
    }
}

@Serializable
internal data class BoxDto(val epk: String, val iv: String, val ct: String) {
    fun toBox(): LabelsBox = LabelsBox(epk, iv, ct)

    companion object {
        fun of(box: LabelsBox): BoxDto = BoxDto(box.epk, box.iv, box.ct)
    }
}

@Serializable
internal data class CreateDto(
    @SerialName(
        "to_device_id"
    ) val toDeviceId: String,
    val size: Long,
    val box: BoxDto,
    val kind: String = "history"
)

@Serializable
internal data class CreatedDto(val id: String, @SerialName("part_bytes") val partBytes: Int)

@Serializable
internal data class TransferDto(
    val id: String,
    val size: Long,
    val parts: Int,
    val box: BoxDto,
    @SerialName("created_at") val createdAt: Long,
    val kind: String = "history",
)

@Serializable
internal data class ListDto(val transfers: List<TransferDto>)
