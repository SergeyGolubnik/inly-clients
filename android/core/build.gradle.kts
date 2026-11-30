// :core — журнал, константы, строки, общие утилиты (iOS: Core, Contracts). Зависит только от :models.

plugins {
    id("inly.android.library")
}

android {
    namespace = "chat.inly.messenger.core"
}

dependencies {
    // Единственная зависимость от проекта — модели.
    implementation(project(":models"))
    // DispatcherProvider отдаёт наружу CoroutineDispatcher, поэтому корутины — часть API модуля.
    api(libs.kotlinx.coroutines.core)
    // UiText несёт идентификаторы ресурсов: @StringRes и @PluralsRes — часть его публичного API.
    api(libs.androidx.annotation)
}
