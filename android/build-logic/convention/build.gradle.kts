// Плагины-соглашения inly.*: общая настройка модулей (SDK, Kotlin, Compose, сериализация, проверки качества).

plugins {
    // Плагины пишутся на Kotlin и компилируются вместе со сборкой.
    `kotlin-dsl`
}

group = "chat.inly.messenger.buildlogic"

dependencies {
    // Плагины подключаются как библиотеки: модули применяют только inly.*, версии — из каталога.
    implementation(libs.android.gradlePlugin)
    implementation(libs.kotlin.gradlePlugin)
    implementation(libs.compose.gradlePlugin)
    implementation(libs.kotlin.serialization.gradlePlugin)
    implementation(libs.detekt.gradlePlugin)
    implementation(libs.google.services.gradlePlugin)
}

// Идентификаторы плагинов inly.* и классы, которые их реализуют.
gradlePlugin {
    plugins {
        register("inlyAndroidApplication") {
            id = "inly.android.application"
            implementationClass = "chat.inly.messenger.buildlogic.InlyAndroidApplicationPlugin"
        }
        register("inlyAndroidLibrary") {
            id = "inly.android.library"
            implementationClass = "chat.inly.messenger.buildlogic.InlyAndroidLibraryPlugin"
        }
        register("inlyCompose") {
            id = "inly.compose"
            implementationClass = "chat.inly.messenger.buildlogic.InlyComposePlugin"
        }
        register("inlySerialization") {
            id = "inly.serialization"
            implementationClass = "chat.inly.messenger.buildlogic.InlySerializationPlugin"
        }
        register("inlyDesktop") {
            id = "inly.desktop"
            implementationClass = "chat.inly.messenger.buildlogic.InlyDesktopPlugin"
        }
        register("inlyJvmLibrary") {
            id = "inly.jvm.library"
            implementationClass = "chat.inly.messenger.buildlogic.InlyJvmLibraryPlugin"
        }
        register("inlyFirebase") {
            id = "inly.firebase"
            implementationClass = "chat.inly.messenger.buildlogic.InlyFirebasePlugin"
        }
        register("inlyQuality") {
            id = "inly.quality"
            implementationClass = "chat.inly.messenger.buildlogic.InlyQualityPlugin"
        }
    }
}
