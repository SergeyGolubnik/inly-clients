/*
 * InlyDesktopPlugin.kt
 * Inly Android · Сборка · Десктоп
 *
 * Что делает: применяет Kotlin/JVM и компилятор Compose к модулю десктопа (C-0027, ADR-054).
 * Зачем: Kotlin Gradle Plugin виден модулям только через build-logic; плагин Compose Multiplatform
 * подключается в самом :desktop (на корне ломает компилятор Compose — H-0034).
 */

package chat.inly.messenger.buildlogic

import org.gradle.api.Plugin
import org.gradle.api.Project

/** Плагин `inly.desktop`: Kotlin/JVM + Compose compiler. */
class InlyDesktopPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        target.pluginManager.apply("org.jetbrains.kotlin.jvm")
        target.pluginManager.apply("org.jetbrains.kotlin.plugin.compose")
        target.pluginManager.apply("org.jetbrains.kotlin.plugin.serialization")
    }
}
