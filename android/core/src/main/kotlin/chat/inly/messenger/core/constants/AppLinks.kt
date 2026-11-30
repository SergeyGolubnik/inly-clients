/*
 * AppLinks.kt
 * Inly Android · Core · Константы
 *
 * Что делает: хранит внешние адреса приложения: политику конфиденциальности, условия использования, карточку
 * Inly в Google Play и адрес сервера Inly по умолчанию.
 * Зачем: один источник адресов вместо литералов в экранах и сервисах.
 * Связи: экран согласия (ссылки), Настройки («Оценить Sova в Google Play»), ServicesConfig (адрес сервера).
 * Аналог на iOS — AppLinks.swift; условия на Android — страница сервера Inly, а не лицензионное соглашение Apple.
 */

package chat.inly.messenger.core.constants

/** Внешние адреса приложения. */
public object AppLinks {
    /** Политика конфиденциальности Inly. */
    public const val PRIVACY: String = "https://inly.chat/privacy"

    /** Условия использования Inly. */
    public const val TERMS: String = "https://inly.chat/terms"

    /**
     * Карточка Inly в Google Play: ссылку открывает приложение Play Маркет (аналог iOS `AppLinks.writeReview`);
     * идентификатор приложения после публикации не меняется (ADR-A06).
     */
    public const val PLAY_LISTING: String = "https://play.google.com/store/apps/details?id=chat.inly.messenger"

    /** Адрес сервера Inly по умолчанию: основной хост с «Общением» (на `inly.chat` его нет, ERR-0047). */
    public const val DEFAULT_BACKEND_ADDRESS: String = "https://inly.chat"
}
