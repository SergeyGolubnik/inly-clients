/*
 * AutoDownloadPolicy.kt
 * Inly Android · Models · Сообщения
 *
 * Что делает: решает, скачивать ли входящее вложение само: по виду, правилам пользователя и сети.
 * Зачем: правила WhatsApp (ADR-0037 iOS): фото и голосовые — всегда, видео и документы — по Wi‑Fi; голосовые не
 * настраиваются, потому что без файла нет ни звука, ни перевода.
 * Связи: хранит значения ChatPrefs; пользуется MessagesAttachments; тест — AutoDownloadPolicyTest.
 */

package chat.inly.messenger.models.messages

/**
 * Правила автозагрузки по видам.
 *
 * @property photos правило для фото.
 * @property videos правило для видео.
 * @property documents правило для документов.
 */
public data class AutoDownloadPolicy(
    val photos: AutoDownloadRule = AutoDownloadRule.ALWAYS,
    val videos: AutoDownloadRule = AutoDownloadRule.WIFI,
    val documents: AutoDownloadRule = AutoDownloadRule.WIFI,
) {
    /** Скачивать вложение вида [kind] само; [unmetered] — сеть без счётчика трафика (Wi‑Fi). */
    public fun allows(kind: AttachmentKind, unmetered: Boolean): Boolean {
        // Правило вида; голосовые всегда.
        val rule = when (kind) {
            AttachmentKind.VOICE -> AutoDownloadRule.ALWAYS
            AttachmentKind.IMAGE -> photos
            AttachmentKind.VIDEO -> videos
            AttachmentKind.FILE -> documents
        }
        return when (rule) {
            AutoDownloadRule.ALWAYS -> true
            AutoDownloadRule.WIFI -> unmetered
            AutoDownloadRule.NEVER -> false
        }
    }
}
