package chat.inly.desktop

import org.junit.Test
import java.io.File

/** Кадры стартового экрана в тёмной и светлой теме без окна: build/snapshots, PNG (C-0027 Ф1). */
class StartScreenSnapshotTest {
    @Test fun rendersBothThemes() {
        val out = File("build/snapshots").apply { mkdirs() }
        for (dark in listOf(true, false)) {
            val file = File(out, if (dark) "start-dark.png" else "start-light.png")
            renderSnapshot(file, 960, 680, dark) { StartScreen() }
        }
    }
}
