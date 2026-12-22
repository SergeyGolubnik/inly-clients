/*
 * OkHttpBackendTransport.kt
 * Inly Android · Services · Сервер Inly
 *
 * Что делает: отправляет запросы к серверу Inly через OkHttp и отдаёт статус и тело ответа.
 * Зачем: тонкая граница с сетью: без логики, только перевод запроса и ответа; отмена корутины отменяет запрос.
 * Связи: реализует BackendTransport; создаёт ServicesGraph; таймаут — BackendEndpoint.
 */

package chat.inly.messenger.services.backend

import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.util.Base64
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Транспорт на OkHttp. */
internal class OkHttpBackendTransport : BackendTransport {
    /** HTTP-клиент; создаётся при первом запросе, чтобы не замедлять запуск приложения. */
    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .callTimeout(BackendEndpoint.REQUEST_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .build()
    }

    /** Отправляет запрос в очереди OkHttp; тело ответа читается на его потоке, не на потоке вызывающего. */
    override suspend fun execute(request: BackendRequest): BackendResponse =
        suspendCancellableCoroutine { continuation ->
            // Запрос OkHttp; неверный адрес — ошибка ввода-вывода, как и отсутствие сети.
            val call = try {
                (continuation.context[BackendRoute]?.client(client) ?: client).newCall(request.toOkHttp())
            } catch (error: IOException) {
                continuation.resumeWithException(error)
                return@suspendCancellableCoroutine
            }
            // Свой срок запроса (поиск), если задан.
            request.timeoutSeconds?.let { seconds -> call.timeout().timeout(seconds, TimeUnit.SECONDS) }
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(
                object : Callback {
                    /** Запрос не дошёл или ответ не пришёл. */
                    override fun onFailure(call: Call, e: IOException) {
                        continuation.resumeWithException(e)
                    }

                    /** Ответ пришёл: читается целиком и закрывается. */
                    override fun onResponse(call: Call, response: Response) {
                        // Статус и тело; обрыв при чтении тела — тоже ошибка ввода-вывода.
                        val result = try {
                            response.use { BackendResponse(it.code, it.bodyText(request.binary)) }
                        } catch (error: IOException) {
                            continuation.resumeWithException(error)
                            return
                        }
                        continuation.resume(result)
                    }
                },
            )
        }

    /** Тело ответа: текст или, для файла, его байты в base64 (JPEG не переживает перекодировку в строку). */
    private fun Response.bodyText(binary: Boolean): String =
        if (binary) Base64.getEncoder().encodeToString(body.bytes()) else body.string()

    /** Переводит запрос в запрос OkHttp. */
    private fun BackendRequest.toOkHttp(): Request {
        // Адрес: задаётся разработчиком в настройках, поэтому может оказаться неверным.
        val target = url.toHttpUrlOrNull() ?: throw IOException("malformed backend url")
        // Тело: у POST оно есть всегда, пусть и пустое; часть вложения — сырые байты из base64.
        val payload = when {
            method == METHOD_GET -> null
            rawBody -> Base64.getDecoder().decode(body.orEmpty()).toRequestBody(OCTET_STREAM)
            else -> body.orEmpty().toRequestBody(JSON)
        }
        // Сборка запроса: метод, тело и токен устройства.
        val builder = Request.Builder().url(target).method(method, payload)
        if (bearer != null) builder.header("Authorization", "Bearer $bearer")
        return builder.build()
    }

    /** Постоянные значения запросов. */
    private companion object {
        /** Метод без тела. */
        const val METHOD_GET = "GET"

        /** Тип содержимого запросов. */
        val JSON = "application/json; charset=utf-8".toMediaType()

        /** Тип содержимого частей вложения. */
        val OCTET_STREAM = "application/octet-stream".toMediaType()
    }
}
