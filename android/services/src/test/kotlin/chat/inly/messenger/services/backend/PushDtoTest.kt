/*
 * PushDtoTest.kt
 * Inly Android · Services · Тесты · Контракт сервера
 *
 * Что делает: проверяет DTO пушей на примерах из контракта сервера: профиль Android кодируется ровно в поля примера,
 * пустые поля в запрос не пишутся, ответ профиля разбирается.
 * Зачем: имена полей `POST /v1/push/register` должны совпадать с сервером байт в байт; примеры в контракте проверены
 * тестом сервера (`fcm.test.mjs`), здесь они же проверяют приложение.
 * Связи: проверяет PushRegisterDto; примеры — ApiFixtures.
 */

package chat.inly.messenger.services.backend

import chat.inly.messenger.services.backend.dto.BackendJson
import chat.inly.messenger.services.backend.dto.PushAppDto
import chat.inly.messenger.services.backend.dto.PushRegisterRequest
import chat.inly.messenger.services.backend.dto.PushRegisterResponse
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** Тесты DTO пушей на фикстурах контракта. */
class PushDtoTest {
    /** Формат JSON сервера — тот же, что в боевом коде. */
    private val json = BackendJson.format

    /** Профиль Android из примера: разбор и обратная запись дают тот же JSON поле в поле. */
    @Test
    fun registerRequestMatchesFixture() {
        // Дано: пример профиля Android.
        val fixture = json.parseToJsonElement(ApiFixtures.read("push.register.request.android")).jsonObject

        // Когда: пример разобран в DTO и записан обратно.
        val request = json.decodeFromString(PushRegisterRequest.serializer(), fixture.toString())
        val encoded = json.encodeToJsonElement(PushRegisterRequest.serializer(), request) // запись DTO

        // Тогда: ни одно поле не потерялось и не переименовалось; платформа — Android.
        assertEquals(fixture, encoded)
        assertEquals(BackendEndpoint.PLATFORM, request.platform)
    }

    /** Без адреса FCM и версии согласия эти поля в запрос не пишутся: сервер оставит прежний адрес. */
    @Test
    fun emptyFieldsAreOmitted() {
        // Дано: профиль без адреса, версии согласия, языка и региона.
        val request = PushRegisterRequest(
            authorized = false,
            marketing = true,
            languages = emptyList(),
            timezone = "UTC",
            app = PushAppDto(version = "1.1", build = "2", variant = "store", os = "Android 16", model = "Pixel 9a"),
        )

        // Когда: профиль записан.
        val encoded = json.encodeToJsonElement(PushRegisterRequest.serializer(), request).jsonObject

        // Тогда: пустых полей нет, платформа есть.
        listOf("token", "consent_version", "language", "region").forEach { key -> assertFalse(key in encoded) }
        assertEquals(BackendEndpoint.PLATFORM, encoded.getValue("platform").jsonPrimitive.content)
    }

    /** Ответ профиля — по примеру контракта. */
    @Test
    fun responseMatchesFixture() {
        // Дано: пример ответа профиля.
        val registered = json.parseToJsonElement(ApiFixtures.read("push.register.response")).jsonObject

        // Когда: ответ разобран.
        val register = json.decodeFromString(PushRegisterResponse.serializer(), registered.toString())

        // Тогда: значения — из примера.
        assertEquals(registered.getValue("ok").jsonPrimitive.boolean, register.ok)
        assertEquals(registered.getValue("marketing").jsonPrimitive.boolean, register.marketing)
        assertEquals(registered.getValue("authorized").jsonPrimitive.boolean, register.authorized)
    }
}
