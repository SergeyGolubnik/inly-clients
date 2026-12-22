/*
 * ShoppingSnapshotTest.kt
 * Inly Android · Десктоп · Тесты
 *
 * Связи: ShoppingPane, SnapshotRenderer.
 * Что делает: снимки списка из обычной группы при отложенной отправке.
 * Зачем: видеть обе темы и разделение списка на нужное и купленное.
 */
package chat.inly.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import chat.inly.desktop.ui.ShoppingPane
import chat.inly.messenger.models.messages.ShoppingItem
import chat.inly.messenger.models.messages.ShoppingList
import java.io.File
import org.junit.Test

/** Отрисовка обеих тем с непустой очередью. */
class ShoppingSnapshotTest {
    /** Снимок с покупками разных состояний. */
    @Test fun shoppingThemes() {
        // Локальные тестовые позиции.
        val list = ShoppingList(
            listOf(
                ShoppingItem("milk", "Milk 2 L", false, 1),
                ShoppingItem("tea", "Green tea", false, 2),
                ShoppingItem("bread", "Bread", true, 3),
            ),
            pending = true,
            failedIds = listOf("unsent"),
        )
        for (dark in listOf(false, true)) {
            // Два отдельных файла для сравнения.
            val name = if (dark) "dark" else "light"
            renderSnapshot(File("build/snapshots/shopping-$name.png"), 560, 520, dark) {
                Box(Modifier.background(InlyDesktop.colors.screenBackground)) {
                    ShoppingPane(list, {}, {}, {}, disappearing = true)
                }
            }
        }
    }
}
