/*
 * AutoDownloadRule.kt
 * Inly Android · Models · Сообщения
 *
 * Что делает: правило автозагрузки входящих вложений одного вида: всегда, только по Wi‑Fi (без счётчика трафика) или
 * никогда.
 * Зачем: «как в WhatsApp» (ADR-0037 iOS, владелец 12.10): фото и голосовые — всегда, видео и документы — по Wi‑Fi;
 * пользователь меняет правила в «Данных и хранилище». Файл, который не скачался сам, скачивается касанием.
 * Связи: хранит ChatPreferences; применяет AutoDownloadPolicy.
 */

package chat.inly.messenger.models.messages

/**
 * Правило автозагрузки.
 *
 * @property wire значение в хранилище настроек.
 */
public enum class AutoDownloadRule(public val wire: String) {
    /** Скачивать сразу по любой сети. */
    ALWAYS("always"),

    /** Скачивать сразу только по Wi‑Fi (сеть без счётчика трафика). */
    WIFI("wifi"),

    /** Не скачивать само: только касанием. */
    NEVER("never"),
    ;

    /** Разбор правила из хранилища. */
    public companion object {
        /** Правило по значению; незнакомое или пустое — [default]. */
        public fun fromWire(wire: String?, default: AutoDownloadRule): AutoDownloadRule =
            entries.firstOrNull { it.wire == wire } ?: default
    }
}
