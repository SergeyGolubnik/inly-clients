/*
 * InlyComposePlugin.kt
 * Inly Android · Сборка · Compose
 *
 * Что делает: включает Jetpack Compose в Android-модуле: плагин компилятора, сборочный флаг и базовые библиотеки.
 * Зачем: версии Compose задаёт один BOM, а Material 3 сюда не входит — он живёт только в ките (:designsystem).
 * Связи: применяется после inly.android.application или inly.android.library как `id("inly.compose")`.
 */

package chat.inly.messenger.buildlogic

import com.android.build.api.dsl.CommonExtension
import org.gradle.api.Plugin
import org.gradle.api.Project

/** Плагин `inly.compose`: Compose для одного Android-модуля. */
class InlyComposePlugin : Plugin<Project> {
    /** Включает Compose и добавляет runtime, ui, foundation и превью; инструменты превью — только в debug. */
    override fun apply(target: Project) {
        // Плагин компилятора Compose той же версии, что и Kotlin.
        target.pluginManager.apply("org.jetbrains.kotlin.plugin.compose")
        // Сборочный флаг Compose — общий для приложения и библиотек.
        target.extensions.configure(CommonExtension::class.java) {
            buildFeatures.compose = true
        }
        // Каталог версий: версии библиотек Compose задаёт BOM, поэтому у них самих версий нет.
        val libs = target.libs
        target.dependencies.add("implementation", target.dependencies.platform(libs.library("androidx-compose-bom")))
        target.dependencies.add("implementation", libs.library("androidx-compose-runtime"))
        target.dependencies.add("implementation", libs.library("androidx-compose-ui"))
        target.dependencies.add("implementation", libs.library("androidx-compose-foundation"))
        target.dependencies.add("implementation", libs.library("androidx-compose-ui-tooling-preview"))
        // Инструменты превью нужны только студии и отладочной сборке.
        target.dependencies.add("debugImplementation", libs.library("androidx-compose-ui-tooling"))
    }
}
