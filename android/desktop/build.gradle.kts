// Десктоп Inly (macOS, Windows) на Compose Multiplatform — C-0027, ADR-054.
// Общее с Android: :models целиком и токены кита (цвета, размеры, шрифты) исходниками из :designsystem —
// без иконок (у них Android R). Сервисы и экраны десктопа — свои.
import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    id("inly.desktop")
    alias(libs.plugins.compose.multiplatform)
}

kotlin {
    jvmToolchain(21)
    sourceSets.named("main") {
        kotlin.srcDir("../designsystem/src/main/kotlin/chat/inly/messenger/designsystem/tokens")
        // Общий с Android код без Android API (Ф2): сеть, DTO, сообщения, контакты — исходниками.
        kotlin.srcDir("../core/src/main/kotlin")
        kotlin.srcDir("../services/src/main/kotlin")
    }
}

// Файлы с Android API и их зависимые десктоп не компилирует — вместо них свои реализации в services.desktop.
// Набор путей считается при конфигурации: лямбда exclude держит только Set<String> (configuration cache).
val sharedExcluded: Set<String> = run {
    val names = file("shared-excludes.txt").readLines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
    fun usesAndroid(f: File) = f.readLines().any {
        it.startsWith("import android.") ||
            it.startsWith("import androidx.") && !it.startsWith("import androidx.compose") && !it.startsWith("import androidx.datastore")
    }
    listOf("../core/src/main/kotlin", "../services/src/main/kotlin").flatMap { dir ->
        file(dir).walkTopDown().filter { it.isFile && it.extension == "kt" }.filter { f ->
            usesAndroid(f) || f.name in names || names.any { it.endsWith("/") && f.invariantSeparatorsPath.contains(it) }
        }.map { it.absolutePath }.toList()
    }.toSet() + file("../designsystem/src/main/kotlin/chat/inly/messenger/designsystem/tokens/InlyIcon.kt").absolutePath
}

tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
    val excluded = sharedExcluded
    exclude { e -> e.file.absolutePath in excluded }
}

dependencies {
    implementation(project(":models"))
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.okhttp)
    // Сквозное шифрование (C-0049, ADR-059).
    implementation(libs.libsignal.client)
    implementation(libs.zxing.core)
    implementation(libs.androidx.datastore.preferences.core)
    implementation(libs.kotlinx.coroutines.swing)
    // WebRTC для JVM (C-0027 Ф4): общий jar + нативная библиотека текущей ОС сборки (dmg собирается на Mac, msi — на Windows).
    implementation(libs.webrtc.java)
    implementation(variantOf(libs.webrtc.java) { classifier(webrtcClassifier()) })
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    testImplementation(libs.junit)
}

/** Классификатор нативной части webrtc-java под ОС и процессор сборки. */
fun webrtcClassifier(): String {
    val os = System.getProperty("os.name").lowercase()
    val arch = if (System.getProperty("os.arch").let { it == "aarch64" || it == "arm64" }) "aarch64" else "x86_64"
    return when {
        os.contains("mac") -> "macos-$arch"
        os.contains("win") -> "windows-$arch"
        else -> "linux-$arch"
    }
}

// Адрес сервера сквозного теста — вход задачи test, иначе Gradle берёт прошлый результат.
tasks.named<Test>("test") {
    inputs.property("inlyTestServer", providers.environmentVariable("INLY_TEST_SERVER").orElse(""))
}

compose.desktop {
    application {
        mainClass = "chat.inly.desktop.MainKt"
        // Версия — одна на сборку и запуск: -Pinly.desktopVersion=1.2.0 (scripts/desktop-release.sh), иначе 1.0.0.
        val desktopVersion = providers.gradleProperty("inly.desktopVersion").getOrElse("1.0.0")
        jvmArgs += "-Dinly.version=$desktopVersion"
        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi)
            // suggestRuntimeModules + jdk.crypto.ec (ключ устройства EC P-256) и java.sql (sqlite при переезде на Room KMP).
            modules("java.instrument", "java.net.http", "jdk.unsupported", "jdk.crypto.ec", "java.sql")
            packageName = "Inly"
            packageVersion = desktopVersion
            vendor = "Inly"
            macOS {
                bundleID = "chat.inly.desktop"
                // Значок приложения: из иконки iOS, со скруглением и полями по сетке macOS.
                iconFile.set(project.file("icons/Inly.icns"))
                // Права hardened runtime для подписи Developer ID и тексты запроса микрофона/камеры (C-0027 Ф6).
                entitlementsFile.set(project.file("entitlements.plist"))
                runtimeEntitlementsFile.set(project.file("entitlements.plist"))
                infoPlist {
                    extraKeysRawXml = """
                        <key>NSMicrophoneUsageDescription</key><string>Inly uses the microphone for calls.</string>
                        <key>NSCameraUsageDescription</key><string>Inly uses the camera for video calls.</string>
                    """.trimIndent()
                }
            }
            windows { iconFile.set(project.file("icons/Inly.ico")); menuGroup = "Inly"; upgradeUuid = "6f7c2d5e-8a41-4b8e-9c3a-2d1f0e7b5a91" }
        }
    }
}
