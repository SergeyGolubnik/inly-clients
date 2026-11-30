/*
 * ProjectConventions.kt
 * Inly Android · Сборка · Общие настройки модулей
 *
 * Что делает: даёт плагинам inly.* доступ к каталогу версий и общую настройку Android и Kotlin.
 * Зачем: уровни SDK, версия JVM и строгость компилятора записаны один раз, а не в каждом модуле.
 * Связи: используют InlyAndroidApplicationPlugin, InlyAndroidLibraryPlugin, InlyJvmLibraryPlugin,
 * InlyComposePlugin и InlyQualityPlugin; значения берутся из gradle/libs.versions.toml.
 */

package chat.inly.messenger.buildlogic

import com.android.build.api.dsl.CommonExtension
import org.gradle.api.JavaVersion
import org.gradle.api.Project
import org.gradle.api.artifacts.MinimalExternalModuleDependency
import org.gradle.api.artifacts.VersionCatalog
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.api.provider.Provider
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinJvmCompile

/** Каталог версий `gradle/libs.versions.toml`. */
internal val Project.libs: VersionCatalog
    get() = extensions.getByType(VersionCatalogsExtension::class.java).named("libs")

/** Версия из каталога по имени; если имени нет, сборка падает сразу, а не тихо берёт чужое значение. */
internal fun VersionCatalog.version(name: String): String = findVersion(name).get().requiredVersion

/** Библиотека из каталога по имени. */
internal fun VersionCatalog.library(name: String): Provider<MinimalExternalModuleDependency> =
    findLibrary(name).get()

/**
 * Общая настройка Android-модуля: уровни SDK (ADR-A06), Java 17, Android Lint с общим конфигом
 * и запуск тестов на устройстве (`src/androidTest`) через AndroidJUnitRunner.
 */
internal fun Project.configureAndroid(android: CommonExtension) {
    // Уровни SDK — из каталога версий: одно место правки на все модули.
    android.compileSdk = libs.version("compileSdk").toInt()
    android.defaultConfig.minSdk = libs.version("minSdk").toInt()
    // Тесты на устройстве запускает стандартный исполнитель AndroidX.
    android.defaultConfig.testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    // Java-код (в том числе сгенерированный) собирается под JVM 17, как и Kotlin.
    android.compileOptions.sourceCompatibility = JavaVersion.VERSION_17
    android.compileOptions.targetCompatibility = JavaVersion.VERSION_17
    // Android Lint: общий конфиг, ошибки валят сборку.
    android.lint.lintConfig = rootProject.file("config/lint/lint.xml")
    android.lint.abortOnError = true
}

/**
 * Общая настройка компилятора Kotlin: байт-код JVM 17 и предупреждения как ошибки.
 *
 * При [strictApi] включает явный API: у всего публичного обязан стоять модификатор видимости,
 * поэтому контракт модуля виден в коде (.tech/conventions.md, «Видимость»). Включается флагом компилятора:
 * он одинаково действует и в модулях Android (встроенный Kotlin плагина Android 9), и в чистом Kotlin.
 * Тестовые наборы (в имени задачи есть «Test») от явного API свободны.
 */
internal fun Project.configureKotlin(strictApi: Boolean) {
    // Настраиваются сами задачи компиляции: так одинаково работают модули Android и чистый Kotlin.
    tasks.withType(KotlinJvmCompile::class.java).configureEach {
        compilerOptions.jvmTarget.set(JvmTarget.JVM_17)
        compilerOptions.allWarningsAsErrors.set(true)
        // Явный API — только боевому коду; тестам модификаторы видимости ни к чему.
        if (strictApi && !name.contains("Test")) {
            compilerOptions.freeCompilerArgs.add("-Xexplicit-api=strict")
        }
    }
}
