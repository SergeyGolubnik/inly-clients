/*
 * PushLink.kt
 * Inly Android · Services · Пуши
 *
 * Что делает: перечисляет места приложения, куда ведёт касание пуша сервера (поле `sova_link`).
 * Зачем: место пуша важнее «просто открыть приложение» (владелец 26.09 iOS, ADR-0018 iOS). Значения общие с сервером
 * (GlassesVoice `backend/lib/push.mjs`, LINKS) и с iOS (PushLink.swift); неизвестное значение — просто открыть
 * приложение. Экранов перевода, баланса и ассистента больше нет (ADR-025): их значения остаются ради старых пушей
 * и ведут во вкладку «Чаты».
 * Те же места открывает ссылка `inly://<место>` (события Google Play и реклама, iOS 1.2): `fromUrl`.
 * Связи: PushTap (разбор), PushTaps.link (переход), корень приложения в :app (вкладка по ссылке), PushIntents (ссылка
 * из интента VIEW). Аналог на iOS — PushLink.swift.
 */

package chat.inly.messenger.services.push

/**
 * Место в приложении, куда ведёт пуш.
 *
 * @property wire значение поля `sova_link` пуша; значения не менять — их знает сервер.
 */
public enum class PushLink(public val wire: String) {
    /** Вкладка «Чаты» (iOS 2.0, `inly://communication`). */
    COMMUNICATION("communication"),

    /** Чат с контактом (пуш «Новое сообщение»); пока чатов нет — вкладка «Чаты». */
    MESSAGES("messages"),

    /** Вкладка «Помощник» (на iOS — «Разговор»). */
    CONVERSATION("conversation"),

    /** Старые пуши: вкладки «Перевод» нет (ADR-025), место ведёт во вкладку «Чаты». */
    TRANSLATOR("translator"),

    /** Вкладка «Баланс». */
    BALANCE("balance"),

    /** «Возможности» (экран — Фаза 6а; до него — Настройки). */
    CAPABILITIES("capabilities"),

    /** Настройки. */
    SETTINGS("settings"),

    /** «Память» (экран — Фаза 6а; до него — Настройки). */
    MEMORY("memory"),
    ;

    /** Поиск по значению пуша. */
    public companion object {
        /** Место по значению [wire]; `null` — пусто или неизвестно этой версии приложения. */
        public fun fromWire(wire: String?): PushLink? = entries.firstOrNull { it.wire == wire }

        /**
         * Место по ссылке `inly://<место>`: [scheme] и [host] из адреса, регистр не важен; чужая схема, пустое или
         * неизвестное место — `null`.
         */
        public fun fromUrl(scheme: String?, host: String?): PushLink? {
            if (!URL_SCHEME.equals(scheme, ignoreCase = true) || host.isNullOrBlank()) return null
            return fromWire(host.lowercase())
        }

        /** Схема ссылок в приложение (`<data android:scheme>` в манифесте :app). */
        public const val URL_SCHEME: String = "inly"
    }
}
