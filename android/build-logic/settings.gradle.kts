// Вложенная сборка с плагинами-соглашениями sova.* (общая настройка модулей в одном месте).

dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
    versionCatalogs {
        // Тот же каталог версий, что у основного проекта: версии записаны один раз.
        create("libs") {
            from(files("../gradle/libs.versions.toml"))
        }
    }
}

rootProject.name = "build-logic"

include(":convention")
