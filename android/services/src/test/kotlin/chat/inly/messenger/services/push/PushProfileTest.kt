/*
 * PushProfileTest.kt
 * Inly Android · Services · Тесты · Пуши
 *
 * Что делает: проверяет профиль пушей: тело запроса (язык — первый, не больше пяти языков) и отпечаток, который
 * меняется вместе с любым полем, уходящим на сервер.
 * Зачем: отпечаток решает, уходит ли профиль на сервер; поле, которое его не меняет, никогда не дойдёт до сервера.
 * Связи: проверяет PushProfile.
 */

package chat.inly.messenger.services.push

import chat.inly.messenger.services.backend.dto.PushAppDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** Тесты профиля пушей. */
class PushProfileTest {
    /** Профиль образца. */
    private val profile = PushProfile(
        token = FakePushSystem.FID,
        authorized = true,
        marketing = true,
        consentVersion = PushTuning.CONSENT_VERSION,
        languages = listOf("ru-RU", "en-US", "de-DE", "uk-UA", "fr-FR", "es-ES"),
        region = "RU",
        timeZone = "Europe/Moscow",
        app = PushAppDto(
            version = "1.1",
            build = "2",
            variant = "store",
            os = "Android 16",
            model = "samsung SM-F721N",
        ),
    )

    /** Тело запроса: платформа Android, первый язык отдельно, языков не больше пяти. */
    @Test
    fun requestCarriesProfile() {
        // Когда: тело собрано.
        val request = profile.toRequest()

        // Тогда: поля профиля, языки обрезаны.
        assertEquals("android", request.platform)
        assertEquals(profile.token, request.token)
        assertEquals("ru-RU", request.language)
        assertEquals(profile.languages.take(PushTuning.LANGUAGES_LIMIT), request.languages)
        assertEquals(profile.consentVersion, request.consentVersion)
        assertEquals(profile.timeZone, request.timezone)
    }

    /** Любое поле профиля меняет отпечаток; язык за пределами пяти — нет (на сервер он не уходит). */
    @Test
    fun fingerprintFollowsSentFields() {
        // Дано: профили, отличающиеся одним полем.
        val variants = listOf(
            profile.copy(token = null),
            profile.copy(authorized = false),
            profile.copy(marketing = false),
            profile.copy(consentVersion = null),
            profile.copy(languages = profile.languages.drop(1)),
            profile.copy(region = null),
            profile.copy(timeZone = "Europe/Ljubljana"),
            profile.copy(app = profile.app.copy(build = "3")),
        )

        // Когда и тогда: каждый отпечаток другой; шестой язык отпечаток не меняет.
        variants.forEach { changed -> assertNotEquals(profile.fingerprint, changed.fingerprint) }
        assertEquals(profile.fingerprint, profile.copy(languages = profile.languages.dropLast(1)).fingerprint)
    }
}
