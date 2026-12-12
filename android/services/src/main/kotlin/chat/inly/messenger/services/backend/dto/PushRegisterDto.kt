/*
 * PushRegisterDto.kt
 * Inly Android · Services · Сервер · DTO
 *
 * Что делает: описывает запрос и ответ `POST /v1/push/register` — профиль устройства для пушей: платформа, адрес FCM
 * (Firebase Installation ID), разрешение, согласие на советы и новости, языки, регион, часовой пояс и сведения о
 * приложении.
 * Зачем: сервер шлёт цепочку по дням установки и рассылки на системном языке и в дневное время устройства, только с
 * согласием (ADR-0018 iOS); Android передаёт `platform: android`, и сервер шлёт ему пуши через FCM (контракт —
 * GlassesVoice `backend/API.md`, пример `push.register.request.android`).
 * Связи: PushProfile.toRequest, HttpBackendClient (PushBackend); тест — PushDtoTest.
 */

package chat.inly.messenger.services.backend.dto

import chat.inly.messenger.services.backend.BackendEndpoint
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Профиль устройства для пушей.
 *
 * @property platform платформа — всегда `android`: сервер отправит пуш через FCM.
 * @property token адрес FCM — Firebase Installation ID как есть (регистр важен); `null` — ещё не выдан, сервер
 * оставит прежний.
 * @property authorized система показывает уведомления Inly (и канал «Советы и новости» не выключен).
 * @property marketing советы и новости включены.
 * @property consentVersion версия принятого текста согласия; `null` — явно не соглашался.
 * @property language первый язык устройства.
 * @property languages до пяти языков по порядку.
 * @property region регион устройства (ISO 3166-1 alpha-2).
 * @property timezone часовой пояс IANA.
 * @property app версия, сборка, вариант, ОС и модель.
 * @property caps что умеет сборка (C-0071: `group_call` — звон групповых звонков).
 */
@Serializable
internal data class PushRegisterRequest(
    val platform: String = BackendEndpoint.PLATFORM,
    val token: String? = null,
    val authorized: Boolean,
    val marketing: Boolean,
    @SerialName("consent_version") val consentVersion: Int? = null,
    val language: String? = null,
    val languages: List<String>,
    val region: String? = null,
    val timezone: String,
    val app: PushAppDto,
    val caps: List<String>? = null,
)

/**
 * Сведения о приложении в профиле пушей.
 *
 * @property version версия приложения («1.1»).
 * @property build номер сборки (`versionCode`).
 * @property variant вкус сборки: `store` или `glasses`.
 * @property os версия Android («Android 16»).
 * @property model производитель и модель телефона.
 */
@Serializable
internal data class PushAppDto(
    val version: String,
    val build: String,
    val variant: String,
    val os: String,
    val model: String,
)

/**
 * Ответ на профиль.
 *
 * @property ok профиль сохранён.
 * @property marketing сервер считает советы и новости включёнными.
 * @property authorized сервер считает уведомления разрешёнными.
 */
@Serializable
internal data class PushRegisterResponse(
    val ok: Boolean = false,
    val marketing: Boolean = false,
    val authorized: Boolean = false,
)
