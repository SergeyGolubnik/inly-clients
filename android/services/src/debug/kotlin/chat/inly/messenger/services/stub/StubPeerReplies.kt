/*
 * StubPeerReplies.kt
 * Inly Android · Services · Отладка · Сервер-заглушка
 *
 * Что делает: играет собеседника заглушки: на своё сообщение отвечает «доставлено», «прочитано», «печатает…» и
 * ответом. Ответ зависит от слова в тексте: «photo» — фото, «voice» — голосовое, «doc» — документ, иначе — испанская
 * фраза, чтобы проверить перевод получателем. Каждое изменение ленты сопровождается кадром `sync` в канал устройства.
 * Зачем: переписка на эмуляторе без второго телефона (блок H паритета): квитанции, «печатает…», вложения от пира.
 * Связи: пользуется StubMessagingRoutes; лента — StubMessageLog; файлы — StubAttachmentFiles и StubMediaFiles; кадры —
 * StubDeviceChannelTransport.
 */

package chat.inly.messenger.services.stub

import chat.inly.messenger.services.backend.dto.FeedAttachmentDto
import chat.inly.messenger.services.backend.dto.FeedItemDto
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Собеседник заглушки.
 *
 * @property log лента заглушки.
 * @property files файлы вложений заглушки.
 * @property push отправка кадра в канал устройства.
 */
internal class StubPeerReplies(
    private val log: StubMessageLog,
    private val files: StubAttachmentFiles,
    private val push: (String) -> Unit,
) {
    /** Поток отложенных ответов. */
    private val timer = Executors.newSingleThreadScheduledExecutor { task ->
        Thread(task, "stub-peer").apply { isDaemon = true }
    }

    /** Реакция собеседника на отправленное [sent]: доставлено, прочитано, «печатает…», ответ. */
    fun answer(sent: FeedItemDto) {
        // Контакт, которому ответ.
        val contact = sent.contactId ?: return
        after(DELIVERED_MILLIS) { touch(sent.id) { it.copy(deliveredAt = now()) } }
        after(READ_MILLIS) { touch(sent.id) { it.copy(readAt = now()) } }
        after(TYPING_MILLIS) { push(typing(contact, on = true)) }
        after(REPLY_MILLIS) {
            push(typing(contact, on = false))
            log.add(reply(contact, sent.text.orEmpty()))
            push(sync())
        }
    }

    /** Меняет запись и сообщает каналу. */
    private fun touch(id: String, change: (FeedItemDto) -> FeedItemDto) {
        log.update(id, change)
        push(sync())
    }

    /** Ответ собеседника на текст [text]. */
    private fun reply(contact: String, text: String): FeedItemDto {
        // Текст в нижнем регистре.
        val lower = text.lowercase()
        return when {
            "photo" in lower -> withFile(contact, "image", "image/jpeg", "photo.jpg", StubMediaFiles.photo(), "Foto")
            "voice" in lower -> withFile(contact, "voice", "audio/wav", null, StubMediaFiles.voice(), null)
            "doc" in lower -> {
                withFile(contact, "file", "text/plain", "report.txt", StubMediaFiles.document(), "Informe")
            }
            else -> incoming(contact, "¡Hola! Recibí: $text", null)
        }
    }

    /** Входящее вложение [kind] с подписью [caption]. */
    private fun withFile(
        contact: String,
        kind: String,
        mime: String,
        name: String?,
        bytes: ByteArray,
        caption: String?,
    ): FeedItemDto {
        // Описание вложения.
        val attachment = files.store(
            FeedAttachmentDto(
                id = "",
                kind = kind,
                mime = mime,
                name = name,
                durationMs = if (kind == "voice") VOICE_MILLIS else null,
                width = if (kind == "image") PHOTO_WIDTH else null,
                height = if (kind == "image") PHOTO_HEIGHT else null,
            ),
            bytes,
        )
        return incoming(contact, caption.orEmpty(), attachment)
    }

    /** Входящая запись. */
    private fun incoming(contact: String, text: String, attachment: FeedAttachmentDto?): FeedItemDto = FeedItemDto(
        id = UUID.randomUUID().toString(),
        seq = 0,
        contactId = contact,
        direction = "in",
        text = text.ifEmpty { null },
        srcLang = "es",
        createdAt = now(),
        attachment = attachment,
    )

    /** Кадр «собеседник печатает». */
    private fun typing(contact: String, on: Boolean) = """{"type":"typing","seq":0,"contact_id":"$contact","on":$on}"""

    /** Кадр «в ленте новое». */
    private fun sync() = """{"type":"sync","seq":${log.lastSeq()}}"""

    /** Выполнить [action] через [millis]. */
    private fun after(millis: Long, action: () -> Unit) {
        timer.schedule(action, millis, TimeUnit.MILLISECONDS)
    }

    /** Сейчас, секунды Unix. */
    private fun now(): Long = System.currentTimeMillis() / MILLIS_PER_SECOND

    /** Паузы ответов и размеры образцов. */
    private companion object {
        /** Через сколько собеседник «доставил», мс. */
        const val DELIVERED_MILLIS = 700L

        /** Через сколько собеседник «прочитал», мс. */
        const val READ_MILLIS = 1_500L

        /** Через сколько собеседник начал «печатать», мс. */
        const val TYPING_MILLIS = 1_800L

        /** Через сколько собеседник ответил, мс. */
        const val REPLY_MILLIS = 3_200L

        /** Миллисекунд в секунде. */
        const val MILLIS_PER_SECOND = 1_000L

        /** Длительность голосового образца, мс. */
        const val VOICE_MILLIS = 3_000

        /** Ширина фото образца, пикселей. */
        const val PHOTO_WIDTH = 320

        /** Высота фото образца, пикселей. */
        const val PHOTO_HEIGHT = 240
    }
}
