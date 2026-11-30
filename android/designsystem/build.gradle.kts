// :designsystem — кит Sova*: токены, компоненты, тема (iOS: DesignSystem). Единственное место, где живёт Material 3.

plugins {
    id("inly.android.library")
    id("inly.compose")
}

android {
    namespace = "chat.inly.messenger.designsystem"
}

dependencies {
    // Кит знает только модели и общие утилиты: ни сервисов, ни экранов он не видит.
    implementation(project(":models"))
    implementation(project(":core"))

    // Material 3 живёт только в ките: экраны получают его через компоненты Sova* (правило R3).
    implementation(libs.androidx.compose.material3)
    // QR-код: показ и чтение кадров камеры без Google Play services (приглашения «Общения», блок D); камера — CameraX.
    implementation(libs.zxing.core)
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.androidx.lifecycle.runtime)

    // Списки в параметрах компонентов — ImmutableList: Compose не перерисовывает их зря; тип виден экранам.
    api(libs.kotlinx.collections.immutable)
}
