/*
 * InlyJvmLibraryPlugin.kt
 * Inly Android · Сборка · Чистый Kotlin
 *
 * Что делает: настраивает модуль без Android: Kotlin/JVM 17, явный API, проверки качества и Android Lint.
 * Зачем: :models не должен видеть Android — это проверяет компилятор, потому что Android SDK ему не подключён.
 * Связи: использует ProjectConventions и InlyQualityPlugin; применяется как `id("inly.jvm.library")`.
 */

package chat.inly.messenger.buildlogic

import com.android.build.api.dsl.Lint
import org.gradle.api.JavaVersion
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.plugins.JavaPluginExtension

/** Плагин `inly.jvm.library`: общая настройка модуля на чистом Kotlin. */
class InlyJvmLibraryPlugin : Plugin<Project> {
    /** Применяет Kotlin/JVM и общие настройки. */
    override fun apply(target: Project) {
        // Kotlin без Android, Android Lint для чистого Kotlin и проверки качества.
        target.pluginManager.apply("org.jetbrains.kotlin.jvm")
        target.pluginManager.apply("com.android.lint")
        target.pluginManager.apply("inly.quality")
        // Байт-код JVM 17 — тот же, что у модулей Android.
        target.extensions.configure(JavaPluginExtension::class.java) {
            sourceCompatibility = JavaVersion.VERSION_17
            targetCompatibility = JavaVersion.VERSION_17
        }
        // Android Lint: общий конфиг, ошибки валят сборку.
        target.extensions.configure(Lint::class.java) {
            lintConfig = target.rootProject.file("config/lint/lint.xml")
            abortOnError = true
        }
        // Модуль — библиотека, поэтому с явным API.
        target.configureKotlin(strictApi = true)
        // JUnit нужен каждому модулю с тестами.
        target.dependencies.add("testImplementation", target.libs.library("junit"))
    }
}
