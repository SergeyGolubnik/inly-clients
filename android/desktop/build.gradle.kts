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
        kotlin.srcDir("../designsystem/src/desktopMain/kotlin")
        // Карта геопозиции (C-0118): без Android API и темы приложения.
        kotlin.srcDir("../designsystem/src/main/kotlin/chat/inly/messenger/designsystem/components/map")
        // Общий с Android код без Android API (Ф2): сеть, DTO, сообщения, контакты — исходниками.
        kotlin.srcDir("../core/src/main/kotlin")
        kotlin.srcDir("../services/src/main/kotlin")
    }
}

// Иконки кита (C-0063): vector XML из designsystem/res/drawable кладутся в ресурсы как kit/*.xml, десктоп читает
// их loadXmlImageVector (DesktopIcons.kt) — те же значки, что у Android, без копий.
tasks.named<ProcessResources>("processResources") {
    from("../designsystem/src/main/res/drawable") { into("kit") }
    // Базовый набор стикеров (C-0072): те же файлы, что в assets Android, — ресурс `stickers/inly/`.
    from("../../design/stickers/inly") { include("manifest.json", "*.webp"); into("stickers/inly") }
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

// Нативные библиотеки внутри .app (C-0062): сборка с сайта и Mac App Store в песочнице не должна распаковывать
// неподписанные .dylib во временную папку — Gatekeeper их блокирует («libsignal_jni_testing… не был открыт»).
// При -Pinly.sandbox/-Pinly.mas: libsignal без нативных файлов в jar + подписанные .dylib в Contents/app/resources,
// java.library.path указывает туда (libsignal и webrtc-java сначала ищут там).
val bundleNatives = providers.gradleProperty("inly.mas").orNull == "true" ||
    providers.gradleProperty("inly.sandbox").orNull == "true"
val signalJar: Configuration by configurations.creating { isTransitive = false }
val webrtcNativeJar: Configuration by configurations.creating { isTransitive = false }
val stripLibsignal by tasks.registering(Jar::class) {
    archiveFileName.set("libsignal-client-nonative.jar")
    destinationDirectory.set(layout.buildDirectory.dir("natives/jar"))
    from({ signalJar.map { zipTree(it) } }) { exclude("*.dylib", "*.so", "*.dll") }
}
val macNatives by tasks.registering(Copy::class) {
    val arch = if (webrtcClassifier().endsWith("aarch64")) "aarch64" else "amd64"
    into(layout.buildDirectory.dir("natives/resources/macos-${if (arch == "aarch64") "arm64" else "x64"}"))
    from({ signalJar.map { zipTree(it) } }) {
        include("libsignal_jni_$arch.dylib")
        rename { "libsignal_jni.dylib" }
    }
    from({ webrtcNativeJar.map { zipTree(it) } }) { include("*.dylib") }
}

dependencies {
    signalJar(libs.libsignal.client)
    webrtcNativeJar(variantOf(libs.webrtc.java) { classifier(webrtcClassifier()) })
    implementation(project(":models"))
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.okhttp)
    // Сквозное шифрование (C-0049, ADR-059).
    if (bundleNatives) implementation(files(stripLibsignal)) else implementation(libs.libsignal.client)
    implementation(libs.zxing.core)
    implementation(libs.androidx.datastore.preferences.core)
    implementation(libs.kotlinx.coroutines.swing)
    // WebRTC для JVM (C-0027 Ф4): общий jar + нативная библиотека текущей ОС сборки (dmg собирается на Mac, msi — на Windows).
    implementation(libs.webrtc.java)
    // В песочнице нативная часть webrtc — подписанный файл в .app (macNatives), jar с .dylib не кладём: его распаковку блокирует Gatekeeper.
    if (!bundleNatives) implementation(variantOf(libs.webrtc.java) { classifier(webrtcClassifier()) })
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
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
        // Mac App Store (C-0062): -Pinly.mas=true — .pkg для стора, без самообновления; профиль -Pinly.masProfile=<путь>.
        val mas = providers.gradleProperty("inly.mas").orNull == "true"
        if (mas) jvmArgs += "-Dinly.store=mas"
        if (bundleNatives) jvmArgs += "-Djava.library.path=\$APPDIR/resources"
        nativeDistributions {
            if (bundleNatives) appResourcesRootDir.set(layout.buildDirectory.dir("natives/resources"))
            if (mas) targetFormats(TargetFormat.Pkg) else targetFormats(TargetFormat.Dmg, TargetFormat.Msi)
            // suggestRuntimeModules + jdk.crypto.ec (ключ устройства EC P-256) и java.sql (sqlite при переезде на Room KMP).
            modules("java.instrument", "java.net.http", "jdk.unsupported", "jdk.crypto.ec", "java.sql")
            packageName = "Inly"
            packageVersion = desktopVersion
            vendor = "Inly"
            macOS {
                // Песочница (C-0062, ADR-065): -Pinly.sandbox=true — bundle ID iOS и общий контейнер с версией из Mac App Store.
                val sandbox = mas || providers.gradleProperty("inly.sandbox").orNull == "true"
                bundleID = if (sandbox) "chat.inly.messenger" else "chat.inly.desktop"
                // Значок приложения: из иконки iOS, со скруглением и полями по сетке macOS.
                iconFile.set(project.file("icons/Inly.icns"))
                // Права hardened runtime для подписи Developer ID и тексты запроса микрофона/камеры (C-0027 Ф6).
                val entitlements = if (mas) "entitlements-mas.plist" else if (sandbox) "entitlements-sandbox.plist" else "entitlements.plist"
                entitlementsFile.set(project.file(entitlements))
                runtimeEntitlementsFile.set(project.file(if (mas) "entitlements-mas-runtime.plist" else entitlements))
                if (mas) {
                    appStore = true
                    appCategory = "public.app-category.social-networking"
                    minimumSystemVersion = "12.0"
                    providers.gradleProperty("inly.buildNumber").orNull?.let { packageBuildVersion = it }
                    providers.gradleProperty("inly.masProfile").orNull?.let { path ->
                        provisioningProfile.set(file(path))
                        runtimeProvisioningProfile.set(file(path))
                    }
                }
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

// Подписанные .dylib кладутся в ресурсы до упаковки.
tasks.matching { it.name == "prepareAppResources" }.configureEach { if (bundleNatives) dependsOn(macNatives) }
