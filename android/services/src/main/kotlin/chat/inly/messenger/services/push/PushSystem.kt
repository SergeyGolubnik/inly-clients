/*
 * PushSystem.kt
 * Inly Android · Services · Пуши
 *
 * Что делает: внутренний контракт системных вызовов пушей одним набором: включены ли уведомления и канал «Советы и
 * новости», можно ли спросить разрешение, адрес FCM (Firebase Installation ID), языки, регион, часовой пояс и сведения
 * о приложении.
 * Зачем: решения сервиса пушей (когда показать лист, что отправить на сервер) проверяются фейком без Android и
 * Firebase; тонкая реализация — AndroidPushSystem (граница с Android, .tech/kotlin.md).
 * Связи: StoredPushService; боевая — AndroidPushSystem; фейк — в тестах :services. Аналог на iOS — PushSystem.swift.
 */

package chat.inly.messenger.services.push

import chat.inly.messenger.services.backend.dto.PushAppDto

/** Системные вызовы пушей. */
internal interface PushSystem {
    /** Уведомления приложения включены (разрешение Android 13+ выдано и их не выключили в настройках телефона). */
    fun notificationsEnabled(): Boolean

    /** Канал «Советы и новости» не выключен пользователем (канала ещё нет — тоже не выключен). */
    fun newsChannelEnabled(): Boolean

    /** Систему можно попросить разрешение на уведомления: Android 13+. */
    fun canRequestPermission(): Boolean

    /**
     * Адрес устройства в FCM — Firebase Installation ID (с Firebase Messaging 25.1 вместо токена регистрации);
     * `null` — Firebase не настроен в сборке или адрес не выдан (нет Google Play services, нет сети).
     */
    suspend fun token(): String?

    /** Языки по порядку: язык приложения, если выбран, затем системные (теги BCP 47). */
    fun languages(): List<String>

    /** Регион устройства (ISO 3166-1 alpha-2); `null` — не задан. */
    fun region(): String?

    /** Часовой пояс IANA. */
    fun timeZone(): String

    /** Версия, сборка, вариант, ОС и модель — как в журнале (`app` профиля). */
    fun appInfo(): PushAppDto
}
