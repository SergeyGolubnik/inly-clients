/*
 * PushProfile.kt
 * Inly Android · Services · Пуши
 *
 * Что делает: профиль устройства для сервера пушей — адрес FCM (Firebase Installation ID), разрешение, согласие на
 * советы и новости с версией текста, языки, регион, часовой пояс и сведения о приложении; тело запроса и отпечаток.
 * Зачем: цепочка по дням установки и рассылки идут на системном языке устройства и в его дневное время (ADR-0018
 * iOS); отпечаток не даёт слать одно и то же при каждом открытии приложения — профиль уходит при изменениях и раз в
 * сутки.
 * Связи: StoredPushService (собирает и отправляет), PushRegisterRequest (DTO), PushTuning. Аналог на iOS —
 * PushProfile.swift.
 */

package chat.inly.messenger.services.push

import chat.inly.messenger.services.backend.dto.PushAppDto
import chat.inly.messenger.services.backend.dto.PushRegisterRequest

/**
 * Профиль устройства для пушей.
 *
 * @property token адрес FCM (Firebase Installation ID); `null` — ещё не выдан.
 * @property authorized уведомления Inly показываются (и канал «Советы и новости» не выключен).
 * @property marketing советы и новости включены.
 * @property consentVersion версия принятого текста согласия; `null` — явно не соглашался.
 * @property languages языки устройства по порядку.
 * @property region регион устройства; `null` — не задан.
 * @property timeZone часовой пояс IANA.
 * @property app версия, сборка, вариант, ОС и модель.
 */
internal data class PushProfile(
    val token: String?,
    val authorized: Boolean,
    val marketing: Boolean,
    val consentVersion: Int?,
    val languages: List<String>,
    val region: String?,
    val timeZone: String,
    val app: PushAppDto,
) {
    /** Языки, которые уходят на сервер: не больше пяти. */
    private val sentLanguages: List<String>
        get() = languages.take(PushTuning.LANGUAGES_LIMIT)

    /** Тело `POST /v1/push/register`. */
    fun toRequest(): PushRegisterRequest = PushRegisterRequest(
        token = token,
        authorized = authorized,
        marketing = marketing,
        consentVersion = consentVersion,
        language = sentLanguages.firstOrNull(),
        languages = sentLanguages,
        region = region,
        timezone = timeZone,
        app = app,
        caps = CAPS,
    )

    /** Отпечаток профиля: меняется, когда меняется хоть одно поле, которое уходит на сервер. */
    val fingerprint: String
        get() = listOf(
            token ?: NONE,
            if (authorized) "1" else "0",
            if (marketing) "1" else "0",
            consentVersion?.toString() ?: NONE,
            sentLanguages.joinToString(","),
            region ?: NONE,
            timeZone,
            listOf(app.version, app.build, app.variant, app.os, app.model).joinToString("&"),
            CAPS.joinToString(","),
        ).joinToString("|")

    /** Постоянные значения профиля. */
    private companion object {
        /** Пустое поле в отпечатке. */
        const val NONE = "-"

        /**
         * Что умеет сборка (`caps`): звон групповых звонков (C-0071) — старым сборкам сервер его не шлёт; каналы
         * (C-0073) — без них в канал не добавят.
         */
        val CAPS = listOf("group_call", "channels")
    }
}
