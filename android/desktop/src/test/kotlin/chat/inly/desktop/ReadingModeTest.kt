/*
 * ReadingModeTest.kt
 * Inly Desktop · Тесты
 *
 * Что проверяет: режим чтения (C-0126, ADR-116) — контраст текста обеих палитр по WCAG и жирный набор; свой стикер из
 *   файла собирается в WebP 512, который принимает хранилище.
 * Связи: InlyColors, InlyTypography (общие с Android), StickerMaker, StickerPicture.
 */

package chat.inly.desktop

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import chat.inly.desktop.ui.SettingsContent
import chat.inly.desktop.ui.StickerMaker
import chat.inly.desktop.ui.StickerPicker
import chat.inly.messenger.designsystem.tokens.InlyColors
import chat.inly.messenger.designsystem.tokens.InlyTypography
import chat.inly.messenger.models.messages.ChatSticker
import chat.inly.messenger.services.settings.AppAppearance
import chat.inly.messenger.services.settings.ReadingSettings
import chat.inly.messenger.services.settings.ReadingTextSize
import chat.inly.messenger.services.stickers.StickerPack
import chat.inly.messenger.services.stickers.StickerPicture
import chat.inly.messenger.services.stickers.StickerStore
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

class ReadingModeTest {
    /** Отношение яркостей WCAG. */
    private fun ratio(a: Color, b: Color): Float {
        val (low, high) = listOf(a.luminance(), b.luminance()).sorted()
        return (high + 0.05f) / (low + 0.05f)
    }

    @Test
    fun `text contrast is AA and AAA in high contrast`() {
        for (dark in listOf(false, true)) for (contrast in listOf(false, true)) {
            val colors = InlyColors.of(dark, contrast)
            val least = if (contrast) 7f else 4.5f
            val texts = listOf(
                colors.textPrimary, colors.textSecondary, colors.accent, colors.warning, colors.error,
                colors.languageUser, colors.languageOther,
            )
            for (back in listOf(colors.screenBackground, colors.surfaceCard)) for (text in texts) {
                assertTrue("dark=$dark contrast=$contrast $text on $back: ${ratio(text, back)}", ratio(text, back) >= least)
            }
            assertTrue(ratio(colors.onAccent, colors.accent) >= least)
            // Границы карточек с высоким контрастом видны (WCAG 1.4.11).
            if (contrast) assertTrue(ratio(colors.surfaceCardStroke, colors.screenBackground) >= 3f)
        }
    }

    @Test
    fun `bold text raises every weight`() {
        assertEquals(FontWeight.SemiBold, InlyTypography(bold = true).body.fontWeight)
        assertEquals(FontWeight.Normal, InlyTypography().body.fontWeight)
    }

    @Test
    fun `photo file becomes a sticker`() {
        val file = File.createTempFile("photo", ".png").apply { deleteOnExit() }
        ImageIO.write(BufferedImage(900, 400, BufferedImage.TYPE_INT_RGB), "png", file)
        val picture = StickerPicture.of(checkNotNull(StickerMaker.webp(file)))
        assertEquals("image/webp", picture?.mime)
        assertEquals(512 to 512, picture?.let { it.width to it.height })
        // Не картинка — отказ, а не падение.
        file.writeText("text")
        assertNull(StickerMaker.webp(file))
    }

    /** Кадры для глаз: `build/snapshots/c0126-*.png`. */
    @Test
    fun `picker and settings render with huge text`() {
        val photo = File.createTempFile("photo", ".png").apply { deleteOnExit() }
        val image = BufferedImage(600, 400, BufferedImage.TYPE_INT_RGB)
        image.createGraphics().apply { color = java.awt.Color.ORANGE; fillOval(150, 50, 300, 300); dispose() }
        ImageIO.write(image, "png", photo)
        val mine = ChatSticker(ChatSticker.OWN_PACK, "0a", "😎")
        val store = Stickers(mine, checkNotNull(StickerMaker.webp(photo)))
        renderSnapshot(File("build/snapshots/c0126-picker.png"), 400, 420, dark = false) {
            StickerPicker(store, onPick = {}, onDismiss = {})
        }
        renderSnapshot(File("build/snapshots/c0126-settings.png"), 520, 1100, dark = false) {
            val reading = ReadingSettings(ReadingTextSize.HUGE, highContrast = true, boldText = true)
            InlyDesktopTheme(darkTheme = false, reading = reading) {
                SettingsContent(
                    displayName = "Anna", onDisplayNameChange = {}, hasPhoto = false, onPickPhoto = {}, onRemovePhoto = {},
                    appearance = AppAppearance.LIGHT, onAppearanceChange = {}, serverUrl = "https://inly.chat",
                    onErase = {}, onClose = {}, reading = reading,
                )
            }
        }
    }

    /** «Мои» с одним стикером, других наборов нет. */
    private class Stickers(private val mine: ChatSticker, private val picture: ByteArray) : StickerStore {
        override val packs = MutableStateFlow(emptyList<StickerPack>())
        override val recent = MutableStateFlow(listOf(mine))
        override val own = MutableStateFlow(listOf(mine))
        override fun image(sticker: ChatSticker): ByteArray? = picture.takeIf { sticker == mine }
        override suspend fun ensure(pack: String): Boolean = false
        override fun used(sticker: ChatSticker) = Unit
        override suspend fun addOwn(image: ByteArray, emoji: String): ChatSticker? = null
        override suspend fun removeOwn(id: String) = Unit
    }
}
