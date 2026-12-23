/*
 * ErrorDto.kt
 * Inly Android · Services · Сервер Inly · DTO
 *
 * Что делает: описывает тело отказа сервера — `{ code, error }`, иногда с кошельком.
 * Зачем: по `code` приложение выбирает свой текст; форму проверяют тесты по фикстурам `error.unauthorized` и
 * `error.balance_empty` (GlassesVoice `backend/API.md`).
 * Связи: разбирает HttpBackendClient в BackendError.Http; отвечает StubBackendTransport.
 */

package chat.inly.messenger.services.backend.dto

import chat.inly.messenger.services.backend.DevicesMismatch
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Тело отказа.
 *
 * @property code машиночитаемый код отказа.
 * @property error русский текст для старых сборок и журнала.
 * @property retryAfterSeconds через сколько секунд повторить (`retry_after_s`: звонки, лимиты).
 * @property missing `devices_mismatch`: устройства без конверта.
 * @property extra `devices_mismatch`: лишние конверты.
 */
@Serializable
internal data class ErrorDto(
    val code: String? = null,
    val error: String? = null,
    @SerialName("retry_after_s") val retryAfterSeconds: Int? = null,
    val missing: List<MismatchDeviceDto>? = null,
    val extra: List<MismatchDeviceDto>? = null,
) {
    /** Расхождение по участникам группы; в личном чате участников нет — `null`. */
    fun mismatch(): DevicesMismatch? {
        val lacking = missing.orEmpty().mapNotNull { it.memberId?.lowercase() }.toSet()
        val spare = extra.orEmpty().filter { it.memberId != null }
            .groupBy({ it.memberId.orEmpty().lowercase() }, { it.deviceNo })
            .mapValues { it.value.toSet() }
        return DevicesMismatch(lacking, spare).takeIf { lacking.isNotEmpty() || spare.isNotEmpty() }
    }
}

/**
 * Устройство в ответе `devices_mismatch`.
 *
 * @property deviceNo номер устройства.
 * @property memberId участник группы; в личном чате и у своих устройств — `null`.
 */
@Serializable
internal data class MismatchDeviceDto(
    @SerialName("device_no") val deviceNo: Int,
    @SerialName("member_id") val memberId: String? = null,
)
