/*
 * InlyAndroidApplicationPlugin.kt
 * Inly Android · Сборка · Приложение
 *
 * Что делает: настраивает модуль приложения: плагин Android, уровни SDK и targetSdk, строгий Kotlin, проверки.
 * Зачем: общие настройки :app совпадают с библиотеками и берутся из каталога версий.
 * Связи: использует ProjectConventions и InlyQualityPlugin; применяется как `id("inly.android.application")`.
 */

package chat.inly.messenger.buildlogic

import com.android.build.api.dsl.ApplicationExtension
import org.gradle.api.Plugin
import org.gradle.api.Project

/** Плагин `inly.android.application`: общая настройка модуля приложения. */
class InlyAndroidApplicationPlugin : Plugin<Project> {
    /** Применяет плагин Android и общие настройки; вкусы, подпись и версия остаются в `app/build.gradle.kts`. */
    override fun apply(target: Project) {
        // Плагин Android (Kotlin в него встроен) и проверки качества.
        target.pluginManager.apply("com.android.application")
        target.pluginManager.apply("inly.quality")
        // Общие настройки Android и targetSdk — он есть только у приложения.
        target.extensions.configure(ApplicationExtension::class.java) {
            target.configureAndroid(this)
            defaultConfig.targetSdk = target.libs.version("targetSdk").toInt()
        }
        // Явный API приложению не нужен: у него нет потребителей.
        target.configureKotlin(strictApi = false)
        // JUnit нужен каждому модулю с тестами.
        target.dependencies.add("testImplementation", target.libs.library("junit"))
    }
}
