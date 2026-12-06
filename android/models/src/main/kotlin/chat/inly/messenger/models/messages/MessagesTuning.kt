/*
 * MessagesTuning.kt
 * Inly Android · Models · Сообщения
 *
 * Что делает: числа и таблицы сообщений: размер порции ленты, паузы «печатает…», предел истории чата, длина цитаты,
 * быстрые реакции, пределы вложений и голоса.
 * Зачем: те же значения, что у iOS (`MessagesTuning.swift`), а размеры вложений — из контракта сервера
 * (`ATTACHMENT_MAX_MB` 25, `ATTACHMENT_PART_KB` 768); живые значения сервер отдаёт в `/v1/config`.
 * Связи: читают MessagesService, MessagesStore, чат и композер; менять — только вместе с iOS и сервером.
 */

package chat.inly.messenger.models.messages

/** Постоянные значения сообщений. */
public object MessagesTuning {
    /** Записей ленты за запрос. */
    public const val FEED_PAGE_LIMIT: Int = 200

    /** Наибольшее число порций ленты за одну синхронизацию (защита от бесконечного цикла). */
    public const val FEED_MAX_PAGES: Int = 25

    /** «Печатает…» уходит не чаще раза в столько миллисекунд. */
    public const val TYPING_THROTTLE_MILLIS: Long = 3_000L

    /** «Печатает…» собеседника гаснет без нового сигнала через столько миллисекунд. */
    public const val TYPING_TIMEOUT_MILLIS: Long = 6_000L

    /** Паузы переподключения канала устройства, мс: 1 / 2 / 4 / 8 / 15 / 30 с (последняя повторяется), как на iOS. */
    @Suppress("MagicNumber") // таблица пауз из iOS: секунды видны прямо в списке
    public val RECONNECT_DELAYS_MILLIS: List<Long> = listOf(1_000L, 2_000L, 4_000L, 8_000L, 15_000L, 30_000L)

    /** Сообщений в одном чате на телефоне (старые уходят). */
    public const val MAX_MESSAGES_PER_CHAT: Int = 5_000

    /** Запасной предел длины сообщения; истина — `limits.message_max_chars` из `/v1/config`. */
    public const val FALLBACK_MAX_CHARS: Int = 2_000

    /** Длина цитаты ответа и превью в строке чата, символов. */
    public const val QUOTE_LENGTH: Int = 80

    /** Задержка записи истории на диск, мс: несколько изменений подряд — одна запись. */
    public const val SAVE_DELAY_MILLIS: Long = 500L

    /** Запасной предел файла вложения, байт (25 МБ); истина — `limits.attachment_max_bytes` из `/v1/config`. */
    public const val FALLBACK_ATTACHMENT_MAX_BYTES: Long = 25L * 1024 * 1024

    /** Предел записи голосового, секунд. */
    public const val VOICE_MAX_SECONDS: Int = 15 * 60

    /** Короче этого голосовое не отправляется (случайное касание), мс. */
    public const val VOICE_MIN_MILLIS: Int = 700

    /** Предел видеокружка, секунд (C-0054, ADR-074): дальше запись уходит сама. */
    public const val VIDEO_NOTE_MAX_SECONDS: Int = 60

    /** Короче — кружок не уходит, мс. */
    public const val VIDEO_NOTE_MIN_MILLIS: Int = 1_000

    /** Сторона квадрата кружка, px. */
    public const val VIDEO_NOTE_SIDE: Int = 400

    /** Шаг округления списания за перевод голосового, секунд (ADR-0044). */
    public const val VOICE_BILLING_STEP_SECONDS: Int = 10

    /** Быстрые реакции в меню сообщения. */
    public val REACTIONS: List<String> = listOf("👍", "❤️", "😂", "😮", "😢", "🙏")
}
