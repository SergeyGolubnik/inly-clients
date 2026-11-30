/*
 * InlyKitGalleryActivity.kt
 * Inly Android · App · Отладка · Каталог кита
 *
 * Что делает: открывает каталог кита «Sova» — все токены и компоненты — в теме приложения.
 * Зачем: кит проверяется на эмуляторе и телефоне в обеих темах и на разных языках; в магазинную сборку экран не
 * попадает.
 * Связи: объявлен в отладочном манифесте; показывает InlyKitGallery из :designsystem. Запуск с компьютера:
 * `adb shell am start -n chat.inly.messenger/chat.inly.messenger.app.debug.gallery.InlyKitGalleryActivity`.
 */

package chat.inly.messenger.app.debug.gallery

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import chat.inly.messenger.designsystem.gallery.InlyKitGallery
import chat.inly.messenger.designsystem.theme.InlyTheme

/** Экран-вход каталога кита в отладочной сборке. */
internal class InlyKitGalleryActivity : ComponentActivity() {
    /** Показывает каталог в теме приложения; тема следует за темой системы. */
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Экран рисуется под системными панелями: при targetSdk 36 это обязательно; отступы делает каркас кита.
        enableEdgeToEdge()
        setContent {
            InlyTheme {
                InlyKitGallery()
            }
        }
    }
}
