/*
 * AndroidPushSystem.kt
 * Inly Android · Services · Пуши
 *
 * Что делает: системные вызовы пушей на Android: включены ли уведомления и канал «Советы и новости», можно ли спросить
 * разрешение (Android 13+), адрес устройства для FCM, языки (выбранный язык приложения и системные), регион, часовой
 * пояс, версия, сборка, вкус, Android и модель телефона.
 * Зачем: тонкая граница с Android и Firebase для StoredPushService (.tech/kotlin.md, «Граница с Android»): исключения
 * Firebase сюда не выходят — без адреса приложение работает как прежде. Адрес — Firebase Installation ID: с Firebase
 * Messaging 25.1 FCM регистрирует устройство по нему (`getToken` устарел, в манифесте —
 * `firebase_messaging_installation_id_enabled`), а сервер шлёт пуш в поле `fid`. Без `google-services.json` Firebase
 * не настроен, и адреса нет. Вкус сборки виден по суффиксу версии `-glasses` (app/build.gradle.kts).
 * Связи: PushSystem, NotificationIds (канал), PushAppDto; создаёт ServicesGraph.
 */

package chat.inly.messenger.services.push

import android.app.LocaleManager
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.res.Resources
import android.os.Build
import android.os.LocaleList
import androidx.annotation.ChecksSdkIntAtLeast
import androidx.annotation.RequiresApi
import chat.inly.messenger.core.constants.NotificationIds
import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.services.backend.dto.PushAppDto
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseException
import com.google.firebase.installations.FirebaseInstallations
import kotlinx.coroutines.tasks.await
import java.util.Locale
import java.util.TimeZone

/**
 * Системные вызовы пушей на Android.
 *
 * @property context контекст приложения.
 */
internal class AndroidPushSystem(private val context: Context) : PushSystem {
    /** Системная служба уведомлений. */
    private val notifications: NotificationManager = context.getSystemService(NotificationManager::class.java)

    /** Уведомления приложения включены. */
    override fun notificationsEnabled(): Boolean = notifications.areNotificationsEnabled()

    /** Канал «Советы и новости» не выключен (канала ещё нет — тоже не выключен). */
    override fun newsChannelEnabled(): Boolean =
        notifications.getNotificationChannel(NotificationIds.NEWS_CHANNEL)?.importance !=
            NotificationManager.IMPORTANCE_NONE

    /** Разрешение спрашивается с Android 13. */
    @ChecksSdkIntAtLeast(api = Build.VERSION_CODES.TIRAMISU)
    override fun canRequestPermission(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    /**
     * Firebase Installation ID — адрес устройства в FCM: регистрирует его сам Firebase Messaging при запуске и
     * сообщает о ней в `onRegistered`; без Firebase или при отказе — `null` и запись в журнал.
     */
    override suspend fun token(): String? {
        if (FirebaseApp.getApps(context).isEmpty()) return null
        return try {
            FirebaseInstallations.getInstance().id.await()
        } catch (error: FirebaseException) {
            AppLog.note("пуши: адрес FCM не выдан (${error.javaClass.simpleName})")
            null
        }
    }

    /** Язык приложения (если выбран в настройках Android 13+), затем системные, без повторов. */
    override fun languages(): List<String> {
        // Язык, выбранный для приложения; до Android 13 — нет.
        val app = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            appLocales()
        } else {
            LocaleList.getEmptyLocaleList()
        }
        return (app.toList() + Resources.getSystem().configuration.locales.toList())
            .map(Locale::toLanguageTag)
            .distinct()
    }

    /** Регион первого системного языка («RU» из «ru-RU»). */
    override fun region(): String? = Resources.getSystem().configuration.locales.toList().firstOrNull()
        ?.country
        ?.takeIf { it.length == REGION_LENGTH }

    /** Часовой пояс телефона. */
    override fun timeZone(): String = TimeZone.getDefault().id

    /** Версия без суффикса вкуса, `versionCode`, вкус, Android и модель. */
    override fun appInfo(): PushAppDto {
        // Сведения о пакете приложения.
        val info = packageInfo()
        val name = info.versionName.orEmpty() // «1.1» или «1.1-glasses»
        return PushAppDto(
            version = name.removeSuffix(GLASSES_SUFFIX),
            build = info.longVersionCode.toString(),
            variant = if (name.endsWith(GLASSES_SUFFIX)) VARIANT_GLASSES else VARIANT_STORE,
            os = "Android ${Build.VERSION.RELEASE}",
            model = "${Build.MANUFACTURER} ${Build.MODEL}",
        )
    }

    /** Языки, выбранные для приложения в настройках Android. */
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun appLocales(): LocaleList = context.getSystemService(LocaleManager::class.java).applicationLocales

    /** Сведения о пакете; вызов с флагами — с Android 13, раньше — устаревший. */
    private fun packageInfo(): PackageInfo =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION") // замены до Android 13 нет
            context.packageManager.getPackageInfo(context.packageName, 0)
        }

    /** Языки списка по порядку. */
    private fun LocaleList.toList(): List<Locale> = (0 until size()).map(::get)

    /** Постоянные значения системы пушей. */
    private companion object {
        /** Суффикс версии вкуса с очками (`versionNameSuffix` в app/build.gradle.kts). */
        const val GLASSES_SUFFIX = "-glasses"

        /** Вкус магазина. */
        const val VARIANT_STORE = "store"

        /** Вкус с очками. */
        const val VARIANT_GLASSES = "glasses"

        /** Длина кода региона ISO 3166-1 alpha-2. */
        const val REGION_LENGTH = 2
    }
}
