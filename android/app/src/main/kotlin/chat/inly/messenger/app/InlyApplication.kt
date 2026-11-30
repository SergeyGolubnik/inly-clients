/*
 * InlyApplication.kt
 * Inly Android · App · Вход
 *
 * Что делает: создаёт единственный AppContainer, подключает журнал и создаёт каналы уведомлений.
 * Зачем: корень композиции живёт столько же, сколько процесс; экраны берут зависимости только отсюда. Каналы — при
 * запуске: канал «Советы и новости» должен существовать до первого пуша, иначе пользователь не увидит его в
 * настройках, а сервис пушей — его выключенным.
 * Связи: указан в манифесте; контейнер читают Activity, сервисы (плитка, FCM) и фабрики ViewModel; каналы —
 * NotificationChannels. Аналог на iOS — GlassesVoiceApp.
 */

package chat.inly.messenger.app

import android.app.Application
import android.content.pm.ApplicationInfo
import chat.inly.messenger.app.di.AppContainer
import chat.inly.messenger.app.session.NotificationChannels
import chat.inly.messenger.core.contracts.LaunchOption
import chat.inly.messenger.core.contracts.LaunchOptions
import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.core.logging.LogcatSink

/** Приложение Inly. */
class InlyApplication : Application() {
    /** Отладочные флаги запуска; их приносит интент первой Activity, до создания контейнера. */
    private var launchOptions: LaunchOptions = LaunchOptions.NONE

    /** Ленивое создание контейнера: при первом обращении, уже с флагами запуска. */
    private val containerHolder = lazy { AppContainer(this, launchOptions) }

    /** Корень композиции; создаётся при первом обращении и живёт до конца процесса. */
    val container: AppContainer by containerHolder

    /** Контейнер, если он уже создан; `null` — не создавать его ради плитки (режим выбирают флаги Activity). */
    val containerOrNull: AppContainer?
        get() = if (containerHolder.isInitialized()) containerHolder.value else null

    /** Подключает журнал: в отладочной сборке события идут в Logcat. */
    override fun onCreate() {
        super.onCreate()
        // Logcat — только в отладочной сборке: в магазинной журнал уходит на сервер (LogReporter, с Фазы 3).
        if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
            AppLog.install(LogcatSink())
        }
        AppLog.note("приложение запущено")
        NotificationChannels.ensure(this)
    }

    /**
     * Принимает флаги запуска от первой Activity. Действуют только до создания контейнера: режим приложения
     * выбирается один раз на процесс, поэтому запуск с флагами — `am start -S` (с остановкой процесса).
     * Если процесс уже работает с другими флагами, новые не применяются — об этом остаётся запись в журнале.
     */
    fun adoptLaunchOptions(options: LaunchOptions) {
        if (!containerHolder.isInitialized()) {
            launchOptions = options
        } else if (LaunchOption.entries.any { options.isPresent(it) != launchOptions.isPresent(it) }) {
            AppLog.note("флаги запуска не применены: приложение уже работает, нужен запуск с остановкой процесса")
        }
    }
}
