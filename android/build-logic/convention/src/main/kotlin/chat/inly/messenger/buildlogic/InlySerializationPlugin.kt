/*
 * InlySerializationPlugin.kt
 * Inly Android · Сборка · Сериализация
 *
 * Что делает: включает kotlinx.serialization в модуле: плагин компилятора и библиотеку JSON.
 * Зачем: DTO сервера (:services) и маршруты навигации (:app) описываются аннотацией @Serializable; плагин
 * компилятора — той же версии, что и Kotlin, поэтому модули не подключают его сами.
 * Связи: применяется после inly.android.application или inly.android.library как `id("inly.serialization")`.
 */

package chat.inly.messenger.buildlogic

import org.gradle.api.Plugin
import org.gradle.api.Project

/** Плагин `inly.serialization`: kotlinx.serialization для одного модуля. */
class InlySerializationPlugin : Plugin<Project> {
    /** Подключает плагин компилятора и библиотеку JSON. */
    override fun apply(target: Project) {
        // Плагин компилятора создаёт сериализаторы для классов с @Serializable.
        target.pluginManager.apply("org.jetbrains.kotlin.plugin.serialization")
        // Формат JSON — единственный, который нужен серверу и навигации.
        target.dependencies.add("implementation", target.libs.library("kotlinx-serialization-json"))
    }
}
