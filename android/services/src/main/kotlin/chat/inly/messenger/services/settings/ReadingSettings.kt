/*
 * ReadingSettings.kt
 * Inly Android · Сервисы · Настройки
 *
 * Что делает: режим чтения (C-0126, ADR-116) — размер текста, высокий контраст, жирный текст.
 * Зачем: людям со слабым зрением не нужно искать настройки телефона; выбор действует поверх системного.
 * Связи: хранит AppearanceSettings (ключи `ui.reading.*`, как на iOS); тему строят оболочка и десктоп.
 */

package chat.inly.messenger.services.settings

/**
 * Размер текста: [wire] — запись на диске, [scale] — во сколько раз крупнее системного.
 */
public enum class ReadingTextSize(public val wire: String, public val scale: Float) {
    /** Как в телефоне. */
    SYSTEM("system", 1f),

    /** Крупный. */
    LARGE("large", 1.3f),

    /** Очень крупный. */
    HUGE("huge", 1.6f),
    ;

    /** Разбор записи. */
    public companion object {
        /** Размер по записи [wire]; неизвестная или пустая — как в телефоне. */
        public fun fromWire(wire: String?): ReadingTextSize = entries.firstOrNull { it.wire == wire } ?: SYSTEM
    }
}

/**
 * Режим чтения.
 *
 * @property textSize размер текста.
 * @property highContrast контрастная палитра без узора.
 * @property boldText жирный текст.
 */
public data class ReadingSettings(
    val textSize: ReadingTextSize = ReadingTextSize.SYSTEM,
    val highContrast: Boolean = false,
    val boldText: Boolean = false,
)
