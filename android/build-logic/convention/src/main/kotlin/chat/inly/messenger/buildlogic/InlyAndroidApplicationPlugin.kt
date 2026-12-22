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
import com.android.build.api.instrumentation.FramesComputationMode
import com.android.build.api.instrumentation.InstrumentationScope
import com.android.build.api.variant.ApplicationAndroidComponentsExtension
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
        // ADR-097. Только :app, все варианты. При обновлении SDK сначала проверить LiveKit #1097.
        check(target.libs.library("livekit-android").get().versionConstraint.strictVersion == "2.32.0") {
            "Пересмотреть LiveKitOfferPatch" // журнал
        }
        target.extensions.configure(ApplicationAndroidComponentsExtension::class.java) {
            onVariants { variant ->
                variant.instrumentation.transformClassesWith(LiveKitOfferPatch::class.java, InstrumentationScope.ALL) {}
                variant.instrumentation.setAsmFramesComputationMode(
                    FramesComputationMode.COMPUTE_FRAMES_FOR_INSTRUMENTED_METHODS,
                )
            }
        }
        // Явный API приложению не нужен: у него нет потребителей.
        target.configureKotlin(strictApi = false)
        // JUnit нужен каждому модулю с тестами.
        target.dependencies.add("testImplementation", target.libs.library("junit"))
    }
}
