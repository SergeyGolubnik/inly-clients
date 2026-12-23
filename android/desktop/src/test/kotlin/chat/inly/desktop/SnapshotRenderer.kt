/*
 * SnapshotRenderer.kt
 * Inly Android · Десктоп · Тестовые снимки
 *
 * Что делает: рисует статичный кадр Compose в теме приложения и сохраняет PNG.
 * Зачем: исключить одновременную отрисовку и обновление состояния сцены из разных потоков.
 * Связи: DesktopScreensSnapshotTest, StartScreenSnapshotTest, WindowSnapshotTest.
 */
package chat.inly.desktop

import androidx.compose.runtime.Composable
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.swing.Swing
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Assert.assertTrue
import java.io.File

/** Вызов из JUnit. Создание сцены, эффекты Compose и отрисовка должны работать на одном потоке. */
internal fun renderSnapshot(
    file: File,
    width: Int,
    height: Int,
    dark: Boolean,
    inspect: (ImageComposeScene) -> Unit = {},
    settleMs: Long = 0,
    content: @Composable () -> Unit,
) {
    val png = runBlocking(Dispatchers.Swing) { // Возвращаем байты в поток теста для записи на диск.
        val scene = ImageComposeScene(width, height, Density(1f), coroutineContext = Dispatchers.Swing) { // Эффекты на том же потоке.
            InlyDesktopTheme(darkTheme = dark) { content() }
        }
        try {
            // Фоновая загрузка картинок успевает до снимка.
            if (settleMs > 0) {
                scene.render().close()
                delay(settleMs)
            }
            scene.render().use { image ->
                inspect(scene)
                checkNotNull(image.encodeToData(EncodedImageFormat.PNG)) { file.name }.use { it.bytes }
            }
        } finally {
            scene.close()
        }
    }
    // В свежей копии проекта папки снимков ещё нет.
    file.absoluteFile.parentFile.mkdirs()
    file.writeBytes(png)
    assertTrue("${file.name}: кадр пустой", file.length() > 1000)
}
