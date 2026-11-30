/*
 * InlyQualityPlugin.kt
 * Inly Android · Сборка · Проверки качества
 *
 * Что делает: подключает detekt с правилами ktlint (detekt-formatting) и общим конфигом config/detekt/detekt.yml.
 * Зачем: стиль, сложность и корутины проверяются одинаково во всех модулях командой `./gradlew detekt`.
 * Связи: применяют остальные плагины sova.*; железные правила проекта сверх detekt — scripts/lint.py.
 */

package chat.inly.messenger.buildlogic

import io.gitlab.arturbosch.detekt.Detekt
import io.gitlab.arturbosch.detekt.extensions.DetektExtension
import io.gitlab.arturbosch.detekt.getSupportedKotlinVersion
import org.gradle.api.Plugin
import org.gradle.api.Project

/** Плагин `inly.quality`: detekt + ktlint для одного модуля. */
class InlyQualityPlugin : Plugin<Project> {
    /** Подключает detekt и настраивает его на все наборы исходников модуля. */
    override fun apply(target: Project) {
        target.pluginManager.apply("io.gitlab.arturbosch.detekt")
        target.extensions.configure(DetektExtension::class.java) {
            // Наш конфиг дополняет стандартный набор правил, а не заменяет его.
            buildUponDefaultConfig = true
            parallel = true
            config.setFrom(target.rootProject.file("config/detekt/detekt.yml"))
            // Все наборы исходников сразу: main, debug, вкусы, тесты — без проверки не остаётся ни один файл.
            source.setFrom(target.file("src"))
            // Пути в отчётах — от корня репозитория.
            basePath = target.rootDir.absolutePath
        }
        // Правила ktlint подключаются к detekt отдельным набором.
        target.dependencies.add("detektPlugins", target.libs.library("detekt-formatting"))
        // detekt собран со своей версией компилятора Kotlin; если её подменит версия проекта, он откажется работать.
        target.configurations.matching { it.name == "detekt" }.configureEach {
            resolutionStrategy.eachDependency {
                if (requested.group == "org.jetbrains.kotlin") {
                    useVersion(getSupportedKotlinVersion())
                }
            }
        }
        // Отчёт — только HTML: его открывает человек; остальные форматы никто не читает.
        target.tasks.withType(Detekt::class.java).configureEach {
            jvmTarget = "17"
            reports.html.required.set(true)
            reports.xml.required.set(false)
            reports.txt.required.set(false)
            reports.sarif.required.set(false)
            reports.md.required.set(false)
        }
    }
}
