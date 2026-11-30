/*
 * InlyFirebasePlugin.kt
 * Inly Android · Сборка · Firebase
 *
 * Что делает: подключает к модулю приложения плагин google-services: он читает `app/google-services.json` и кладёт
 * настройки проекта Firebase (`sova-voiceassistant`) в ресурсы сборки, откуда их берёт инициализация Firebase.
 * Зачем: пуши FCM и аналитика Firebase (Фаза 6). Файл конфигурации вне git (.gitignore) и не читается агентом;
 * без него сборка падает с ошибкой плагина — так магазинная сборка не уйдёт без пушей и аналитики (release.sh копирует
 * файл в чистую копию HEAD, ADR-A29). Модули подключают плагины только через `inly.*` (GOTCHAS, «Сборка»).
 * Связи: применяется в app/build.gradle.kts как `id("inly.firebase")` после `inly.android.application`; версия —
 * каталог, `googleServices`.
 */

package chat.inly.messenger.buildlogic

import org.gradle.api.Plugin
import org.gradle.api.Project

/** Плагин `inly.firebase`: настройки Firebase из `google-services.json` для модуля приложения. */
class InlyFirebasePlugin : Plugin<Project> {
    /** Применяет плагин google-services, если `google-services.json` лежит рядом (Inly: файла может не быть до своего проекта Firebase). */
    override fun apply(target: Project) {
        if (target.file("google-services.json").exists()) {
            target.pluginManager.apply("com.google.gms.google-services")
        } else {
            target.logger.warn("Inly: app/google-services.json нет — Firebase (FCM) в этой сборке не настроен.")
        }
    }
}
