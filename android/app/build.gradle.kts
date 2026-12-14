// :app — вход в приложение, корень композиции, навигация (iOS: App). Видит все модули.

import java.util.Properties

plugins {
    id("inly.android.application")
    id("inly.compose")
    // Маршруты навигации — классы с @Serializable.
    id("inly.serialization")
    // Настройки Firebase из google-services.json (вне git): пуши FCM и аналитика (Фаза 6).
    id("inly.firebase")
}

// Ключ загрузки Google Play (Фаза 3а): UPLOAD_* лежат в local.properties — файл вне git, пароли знает только владелец
// (scripts/new-upload-key.sh). scripts/release.sh собирает чистую копию HEAD и передаёт путь к этому файлу свойством
// sova.uploadProperties. Файл читается через providers — кэш конфигурации видит его изменения.
val uploadPropertiesFile: File =
    providers.gradleProperty("sova.uploadProperties").map(::File).getOrElse(rootProject.file("local.properties"))
val uploadProperties = Properties().apply {
    // Нет файла — пустой набор: release подпишется debug-ключом, а release.sh не пустит такой AAB в Play.
    providers.fileContents(layout.projectDirectory.file(uploadPropertiesFile.absolutePath)).asText.orNull
        ?.let { load(it.reader()) }
}
// Ключ задан, если есть и keystore, и его пароль; алиас и пароль ключа — по умолчанию «upload» и пароль хранилища.
val hasUploadKey = listOf("UPLOAD_STORE_FILE", "UPLOAD_STORE_PASSWORD").all { !uploadProperties.getProperty(it).isNullOrBlank() }

android {
    namespace = "chat.inly.messenger.app"

    defaultConfig {
        // Идентификатор как у iOS; после публикации его не поменять (ADR-A06).
        applicationId = "chat.inly.messenger"
        // Первая версия в магазине — сразу 1.1 (ADR-A12), затем 2.1 — метка iOS (паритет, блок L); versionCode растёт на 1 перед каждой загрузкой в Play.
        versionCode = 45
        versionName = "2.2.15"
        // Только для проверок на эмуляторе: `-Psova.abi=arm64-v8a` оставляет в APK один ABI — libwebrtc с четырьмя ABI
        // весит 108 МБ и не лезет на память эмулятора (блок G). Магазинные сборки без свойства — все ABI, Play режет сам.
        providers.gradleProperty("sova.abi").orNull?.let { abi -> ndk { abiFilters += abi } }
    }

    // В пакет идут только три языка приложения — английский (базовый), русский и немецкий (ADR-033, H-0033): чужие
    // переводы библиотек отбрасываются (.tech/conventions.md §7). Новый язык добавляется здесь, в locales_config.xml
    // и папкой values-<код>.
    androidResources {
        localeFilters += listOf(
            "en", "ru", "de",
        )
    }

    // Вкус store (ADR-A07 Совы). Вкус glasses и модуль :glasses в Inly не переносились (ADR-011 Inly).
    flavorDimensions += "distribution"
    productFlavors {
        create("store") {
            dimension = "distribution"
            isDefault = true
        }
    }

    signingConfigs {
        if (hasUploadKey) {
            create("upload") {
                storeFile = file(uploadProperties.getProperty("UPLOAD_STORE_FILE"))
                storePassword = uploadProperties.getProperty("UPLOAD_STORE_PASSWORD")
                keyAlias = uploadProperties.getProperty("UPLOAD_KEY_ALIAS") ?: "upload"
                keyPassword = uploadProperties.getProperty("UPLOAD_KEY_PASSWORD") ?: storePassword
            }
        }
    }

    // NDK нужен AGP, чтобы срезать отладочные символы нативных библиотек (libsignal: 74 → 7 МБ).
    ndkVersion = "27.1.12297006"

    // libsignal-android (C-0049) требует core library desugaring.
    compileOptions {
        isCoreLibraryDesugaringEnabled = true
    }

    // Нативные библиотеки libsignal-client для macOS/Windows/Linux (тянутся транзитивно) в APK не нужны.
    packaging {
        resources {
            excludes += setOf("/libsignal_jni*.dylib", "/libsignal_jni*.so", "/signal_jni*.dll", "assets/acknowledgments/libsignal-testing.md")
        }
        // Тестовая сборка libsignal (для его собственных тестов) приложению не нужна.
        jniLibs {
            excludes += setOf("**/libsignal_jni_testing.so")
        }
    }

    buildTypes {
        // Релиз: R8 сжимает код и ресурсы; свои правила — в proguard-rules.pro. Подпись — ключом загрузки Play,
        // без него — debug-ключом (APK ставится для проверки R8; release.sh сверяет SHA-256 и такой AAB не загрузит).
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("upload") ?: signingConfigs.getByName("debug")
        }
    }
}

dependencies {
    // Приложение — корень композиции: видит все модули.
    implementation(project(":features"))
    implementation(project(":designsystem"))
    implementation(project(":services"))
    implementation(project(":models"))
    implementation(project(":core"))
    coreLibraryDesugaring(libs.desugar.jdk.libs)

    // Главный поток Android для корутин.
    implementation(libs.kotlinx.coroutines.android)
    // MainActivity на Compose, ViewModel корня и сбор состояния с учётом жизненного цикла.
    implementation(libs.androidx.activity.compose)
    // camera-view тянет fragment 1.1.0 (Play: «SDK устарел») — поднимаем явно
    implementation(libs.androidx.fragment)
    // Отпечаток или лицо на экране блокировки (C-0047): BiometricPrompt.
    implementation(libs.androidx.biometric)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    // Навигация между вкладками и экранами: маршруты — типы с @Serializable.
    implementation(libs.androidx.navigation.compose)
    // Списки в параметрах кита (вкладки нижней панели) и в состоянии экранов.
    implementation(libs.kotlinx.collections.immutable)
    // Пуши (Фаза 6): InlyMessagingService наследует FirebaseMessagingService; версию задаёт BOM Firebase.
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.messaging)

    // Отладочные экраны (только debug): написаны до кита, поэтому Material 3 напрямую.
    debugImplementation(libs.androidx.compose.material3)

    // Тесты ViewModel корня: тестовый диспетчер, проверка потоков и общие фейки сервисов.
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)
    testImplementation(testFixtures(project(":services")))

    // Тесты на устройстве: foreground-сервис сессии на настоящем Android (только эмулятор, ANDROID_SERIAL).
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.rules)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.uiautomator)
    // Спайк C-0071 Ф0: LiveKitSpikeTest (вход через TURN, E2EE по участнику).
    androidTestImplementation(libs.livekit.android)
}

// Базовый набор стикеров (C-0072, ADR-079): manifest.json и WebP из design/stickers/inly — в assets `stickers/inly/`
// (StickerService читает их без сети). Источник один на Android, десктоп и iOS.
abstract class StickerAssetsTask : DefaultTask() {
    /** manifest.json и *.webp набора. */
    @get:InputFiles
    abstract val source: ConfigurableFileCollection

    /** Корень assets: файлы ложатся в `stickers/inly/`. */
    @get:OutputDirectory
    abstract val output: DirectoryProperty

    @TaskAction
    fun copy() {
        val root = output.get().asFile
        root.deleteRecursively()
        val target = File(root, "stickers/inly").apply { mkdirs() }
        source.files.filter { it.isFile }.forEach { it.copyTo(File(target, it.name), overwrite = true) }
    }
}

val stickerAssets = tasks.register<StickerAssetsTask>("stickerAssets") {
    source.from(rootProject.fileTree("../design/stickers/inly") { include("manifest.json", "*.webp") })
}
androidComponents.onVariants { variant ->
    variant.sources.assets?.addGeneratedSourceDirectory(stickerAssets, StickerAssetsTask::output)
}
