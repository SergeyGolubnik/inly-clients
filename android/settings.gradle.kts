// Настройки сборки: откуда брать плагины и библиотеки и какие модули входят в проект.
// Слои iOS = модули Gradle (ADR-A02): направление зависимостей проверяет компилятор.

pluginManagement {
    // Плагины-соглашения inly.* живут во вложенной сборке build-logic.
    includeBuild("build-logic")
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    // Репозитории объявляются только здесь: модуль не может тихо добавить свой.
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        // C-0071: LiveKit тянет audioswitch с JitPack — только эту группу.
        maven("https://jitpack.io") { content { includeGroup("com.github.davidliu") } }
    }
}

rootProject.name = "inly-android"

include(":app")
include(":features")
include(":designsystem")
include(":services")
include(":models")
include(":core")
// Десктоп macOS/Windows на Compose Multiplatform (C-0027, ADR-054).
include(":desktop")
