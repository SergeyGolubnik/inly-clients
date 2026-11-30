/*
 * FakePushSystem.kt
 * Inly Android · Services · Тесты · Пуши
 *
 * Что делает: системные вызовы пушей, которые тест задаёт сам: уведомления, канал, можно ли спросить разрешение,
 * адрес FCM, языки, регион, часовой пояс и сведения о приложении.
 * Зачем: решения сервиса пушей проверяются без Android и Firebase; адрес можно «задержать», чтобы проверить срок.
 * Связи: подменяет PushSystem в StoredPushServiceTest.
 */

package chat.inly.messenger.services.push

import chat.inly.messenger.services.backend.dto.PushAppDto
import kotlinx.coroutines.awaitCancellation

/** Системные вызовы пушей теста. */
internal class FakePushSystem : PushSystem {
    /** Уведомления приложения включены. */
    var enabled: Boolean = false

    /** Канал «Советы и новости» не выключен. */
    var channelEnabled: Boolean = true

    /** Систему можно попросить разрешение (Android 13+). */
    var canRequest: Boolean = true

    /** Адрес FCM; `null` — не выдан. */
    var address: String? = FID

    /** Адрес не приходит никогда (нет Google Play services): сервис должен перестать ждать сам. */
    var addressHangs: Boolean = false

    /** Языки устройства. */
    var languages: List<String> = listOf("ru-RU", "en-US", "de-DE", "uk-UA", "fr-FR", "es-ES")

    /** Сведения о приложении. */
    val app: PushAppDto = PushAppDto(
        version = "1.1",
        build = "2",
        variant = "store",
        os = "Android 16",
        model = "samsung SM-F721N",
    )

    /** Уведомления включены. */
    override fun notificationsEnabled(): Boolean = enabled

    /** Канал не выключен. */
    override fun newsChannelEnabled(): Boolean = channelEnabled

    /** Можно спросить. */
    override fun canRequestPermission(): Boolean = canRequest

    /** Адрес FCM или вечное ожидание. */
    override suspend fun token(): String? {
        if (addressHangs) awaitCancellation()
        return address
    }

    /** Языки. */
    override fun languages(): List<String> = languages

    /** Регион. */
    override fun region(): String = "RU"

    /** Часовой пояс. */
    override fun timeZone(): String = "Europe/Moscow"

    /** Сведения о приложении. */
    override fun appInfo(): PushAppDto = app

    /** Значения теста. */
    companion object {
        /** Адрес FCM образца — Firebase Installation ID (регистр важен). */
        const val FID = "cY3Hn0Yd0ESr1NyGTWBx3Q"
    }
}
