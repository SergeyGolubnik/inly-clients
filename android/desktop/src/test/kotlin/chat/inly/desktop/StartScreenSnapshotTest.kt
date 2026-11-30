package chat.inly.desktop

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Кадры стартового экрана в тёмной и светлой теме без окна: build/snapshots, PNG (C-0027 Ф1). */
class StartScreenSnapshotTest {
    @Test fun rendersBothThemes() {
        val out = File("build/snapshots").apply { mkdirs() }
        for (dark in listOf(true, false)) {
            val scene = ImageComposeScene(960, 680, Density(1f)) { InlyDesktopTheme(darkTheme = dark) { StartScreen() } }
            val png = scene.render().encodeToData(EncodedImageFormat.PNG)!!.bytes
            scene.close()
            val file = File(out, if (dark) "start-dark.png" else "start-light.png")
            file.writeBytes(png)
            assertTrue(file.length() > 1000)
        }
    }
}
