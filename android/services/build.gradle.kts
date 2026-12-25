// :services — движки и ввод-вывод: звук, сеть, покупки, хранилища (iOS: Services). UI не видит.

plugins {
    id("inly.android.library")
    // DTO сервера SovaAI — классы с @Serializable.
    id("inly.serialization")
    // KSP генерирует код Room по интерфейсу HistoryDao (H-0034, ADR-045).
    alias(libs.plugins.ksp)
}

android {
    namespace = "chat.inly.messenger.services"

    // Общие фейки публичных интерфейсов — для тестов этого модуля и тестов ViewModel в :features.
    testFixtures {
        enable = true
    }

    testOptions {
        // Тесты Room идут на JVM через Robolectric: им нужны ресурсы Android из этого модуля.
        unitTests.isIncludeAndroidResources = true
    }
}

// Схема Room экспортируется в репозиторий: миграции версий проверяются по ней, а не по коду.
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    // Типы :models и :core стоят в публичных сигнатурах (CallService, Clock, DispatcherProvider).
    api(project(":models"))
    api(project(":core"))
    // Аннотации @RequiresApi и @RequiresPermission для границы с Android.
    implementation(libs.androidx.annotation)
    implementation(libs.kotlinx.coroutines.android)
    // HTTP к серверу SovaAI; наружу модуль отдаёт только BackendClient.
    implementation(libs.okhttp)
    // Сквозное шифрование (C-0049, ADR-059): Signal Protocol; на десктопе — libsignal-client.
    implementation(libs.libsignal.android)
    // Настройки приложения (аналог UserDefaults): согласие, онбординг, адрес сервера.
    implementation(libs.androidx.datastore.preferences)
    // Код приглашения после установки из Play (C-0044, deferred link); это не аналитика.
    implementation(libs.android.installreferrer)
    // История сообщений в Room (H-0034, ADR-045): построчно, транзакции, переезд из старого JSON.
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    // Генератор кода Room: читает сущности и DAO при сборке.
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.lifecycle.runtime)
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.media3.common)
    implementation(libs.androidx.media3.effect)
    implementation(libs.androidx.media3.transformer)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    // Видеокружки (C-0054): запись с камеры и микрофона в файл.
    implementation(libs.androidx.camera.video)
    // Видеозвонки (блок G, ADR-A47): peer connection, рендер кадров; камера — CameraX, кадры в кодек реле — MediaCodec.
    implementation(libs.webrtc)
    // Групповые звонки (C-0071, ADR-078): LiveKit SFU + E2EE кадров.
    implementation(libs.livekit.android)
    // Firebase (Фаза 6): токен FCM; версии — из BOM. Задачи Google Play services — через `await()`.
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.messaging)
    implementation(libs.kotlinx.coroutines.play.services)
    // Копия переписки в Google Drive (C-0065): AuthorizationClient, scope drive.appdata
    implementation(libs.play.services.auth)
    implementation(libs.play.services.blockstore)

    // Общие фейки отдают те же потоки и модели, что и боевые сервисы.
    testFixturesImplementation(libs.kotlinx.coroutines.core)

    // runTest и тестовый диспетчер для корутин.
    testImplementation(libs.kotlinx.coroutines.test)
    // Фикстуры контракта сервера разбираются тем же JSON, что и в боевом коде.
    testImplementation(libs.kotlinx.serialization.json)
    // Тесты истории в Room на JVM (H-0034): Android-контекст даёт Robolectric, ApplicationProvider — androidx.test:core.
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    // Проверка схемы и запросов Room без устройства.
    testImplementation(libs.androidx.room.testing)

    // Тесты на устройстве: стенд пробы на настоящих AudioRecord и AudioTrack.
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.rules)
    androidTestImplementation(libs.androidx.test.ext.junit)
}
