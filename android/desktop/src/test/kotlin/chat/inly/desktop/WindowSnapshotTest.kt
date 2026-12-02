package chat.inly.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import chat.inly.desktop.ui.ChatListPane
import chat.inly.desktop.ui.ChatListRow
import chat.inly.desktop.ui.ChatPane
import chat.inly.desktop.ui.LinkScreen
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.models.messages.ChatMessage
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Кадры окна целиком (C-0063): список чатов + переписка и экран привязки по QR, обе темы, 1100 × 720. */
class WindowSnapshotTest {
    /** «Сейчас» кадра, секунды Unix: лента — вчера и сегодня, чтобы были видны разделители дней. */
    private val now = System.currentTimeMillis() / 1000

    private val rows = listOf(
        ChatListRow(id = "c1", title = "Аня", preview = "Вы: Увидимся завтра", time = "21:14"),
        ChatListRow(id = "c2", title = "Костя", preview = "Привет! Как дела?", unread = 2, time = "20:02"),
        ChatListRow(id = "c3", title = "Мама", preview = "Позвони, как освободишься", time = "вчера", draft = "Хорошо, вечером"),
        ChatListRow(id = "c4", title = "Дача · соседи", preview = "Вода будет с понедельника", unread = 128, time = "пн"),
    )

    private val messages = listOf(
        message("m1", false, "Привет! Как дела?", now - 86_400),
        message("m2", true, "Привет, всё хорошо. Ты как?", now - 86_000, delivered = true),
        message("m3", false, "Тоже нормально. Давай созвонимся вечером, расскажу про поездку — там много всего", now - 600),
        message("m4", true, "Давай, после восьми свободен", now - 300, delivered = true),
        message("m5", true, "Увидимся завтра", now - 60),
    )

    @Test fun rendersWindow() {
        val out = File("build/snapshots").apply { mkdirs() }
        for (dark in listOf(true, false)) {
            val theme = if (dark) "dark" else "light"
            render(File(out, "window-$theme.png"), dark) {
                Row(Modifier.fillMaxSize().background(InlyDesktop.colors.screenBackground)) {
                    ChatListPane(rows = rows, selectedId = "c1", onSelect = {}, onInvite = {}, onCode = {}, onSettings = {})
                    VerticalDivider(thickness = InlySize.hairline, color = InlyDesktop.colors.surfaceCardStroke)
                    ChatPane(title = "Аня", messages = messages, onSend = {}, modifier = Modifier.weight(1f))
                }
            }
            render(File(out, "window-empty-$theme.png"), dark) {
                Row(Modifier.fillMaxSize().background(InlyDesktop.colors.screenBackground)) {
                    ChatListPane(rows = rows, selectedId = null, onSelect = {}, onInvite = {}, onCode = {}, onSettings = {})
                    VerticalDivider(thickness = InlySize.hairline, color = InlyDesktop.colors.surfaceCardStroke)
                    ChatPane(title = null, messages = emptyList(), onSend = {}, modifier = Modifier.weight(1f))
                }
            }
            render(File(out, "link-$theme.png"), dark) {
                LinkScreen(qr = "https://inly.chat/link/ABCDEFGH12345678", offline = false, modifier = Modifier.fillMaxSize())
            }
        }
    }

    private fun render(file: File, dark: Boolean, content: @Composable () -> Unit) {
        val scene = ImageComposeScene(1100, 720, Density(1f)) { InlyDesktopTheme(darkTheme = dark) { content() } }
        file.writeBytes(scene.render().encodeToData(EncodedImageFormat.PNG)!!.bytes)
        scene.close()
        assertTrue("${file.name}: кадр пустой", file.length() > 1000)
    }

    private fun message(id: String, outgoing: Boolean, text: String, at: Long, delivered: Boolean = false) = ChatMessage(
        id = id, clientId = null, contactId = "c1", outgoing = outgoing, text = text, createdAt = at,
        deliveredAt = if (delivered) at + 5 else null,
    )
}
