/*
 * InlyAndroidLibraryPlugin.kt
 * Inly Android · Сборка · Android-библиотека
 *
 * Что делает: настраивает модуль-библиотеку: плагин Android, уровни SDK, строгий Kotlin с явным API, проверки.
 * Зачем: модули :core, :services, :designsystem, :features и :glasses настроены одинаково и одной строкой.
 * Связи: использует ProjectConventions и InlyQualityPlugin; применяется как `id("inly.android.library")`.
 */

package chat.inly.messenger.buildlogic

import com.android.build.api.dsl.LibraryExtension
import org.gradle.api.Plugin
import org.gradle.api.Project

/** Плагин `inly.android.library`: общая настройка Android-библиотеки. */
class InlyAndroidLibraryPlugin : Plugin<Project> {
    /** Применяет плагин Android и общие настройки; модулю остаётся указать namespace и зависимости. */
    override fun apply(target: Project) {
        // Плагин Android (Kotlin в него встроен) и проверки качества.
        target.pluginManager.apply("com.android.library")
        target.pluginManager.apply("inly.quality")
        // Общие настройки Android: уровни SDK, Java 17, Lint.
        target.extensions.configure(LibraryExtension::class.java) {
            target.configureAndroid(this)
        }
        // Библиотека — с явным API: её контракт должен быть виден в коде.
        target.configureKotlin(strictApi = true)
        // JUnit нужен каждому модулю с тестами.
        target.dependencies.add("testImplementation", target.libs.library("junit"))
    }
}
