// :features — экраны: Screen + ViewModel + UiState (iOS: Features). Фича не импортирует другую фичу.

plugins {
    id("inly.android.library")
    id("inly.compose")
}

android {
    namespace = "chat.inly.messenger.features"
}

dependencies {
    // Экраны собираются из кита и говорят с сервисами через их интерфейсы.
    implementation(project(":designsystem"))
    implementation(project(":services"))
    implementation(project(":models"))
    implementation(project(":core"))

    // ViewModel экранов и сбор их состояния с учётом жизненного цикла (collectAsStateWithLifecycle).
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    // Системная кнопка «Назад» на экранах, которые закрываются только решением (BackHandler).
    implementation(libs.androidx.activity.compose)
    // Списки в UiState — ImmutableList; тип стоит в публичном состоянии экранов.
    api(libs.kotlinx.collections.immutable)

    // Групповые звонки (C-0071): рендерер видео LiveKit в GroupCallVideo; дорожки — от GroupCalls.
    implementation(libs.livekit.android)

    // Окно камеры кружка (C-0054): поверхность предпросмотра в сигнатуре кита и AndroidVideoNoteHost.
    implementation(libs.androidx.camera.core)

    // Тесты ViewModel: тестовый диспетчер, проверка потоков и общие фейки сервисов.
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)
    testImplementation(testFixtures(project(":services")))
}
