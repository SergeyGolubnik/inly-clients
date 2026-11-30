/*
 * CallFailureMapping.kt
 * Inly Android · Services · Звонки
 *
 * Что делает: переводит ошибку клиента сервера в отказ звонка: код отказа важнее статуса, `retry_after_s` переходит в
 * паузу «повторите через…».
 * Зачем: у каждого кода отказа свой текст (ERR-0214 iOS: «Что-то пошло не так» без пояснения не годится); 404 на
 * маршруте звонков — «Общение» выключено для этого хоста (на старом `inly.chat` маршрутов «Общения» нет,
 * ADR-0029 iOS).
 * Связи: пользуется LiveCallEngine; модель отказа — CallFailure в :models; тест — CallFailureMappingTest.
 */

package chat.inly.messenger.services.call

import chat.inly.messenger.models.call.CallFailure
import chat.inly.messenger.services.backend.BackendError
import java.net.HttpURLConnection

/** Отказ звонка по ошибке сервера. */
internal fun BackendError.toCallFailure(): CallFailure = when (this) {
    BackendError.Network -> CallFailure.Network
    BackendError.Malformed -> CallFailure.Server("bad_response", HttpURLConnection.HTTP_OK)
    is BackendError.Http -> when {
        // Маршрута звонков нет: «Общение» не включено на этом сервере.
        code == null && status == HttpURLConnection.HTTP_NOT_FOUND -> CallFailure.CallsOff
        else -> CallFailure.from(status, code?.raw, retryAfterSeconds)
    }
}
