package chat.inly.desktop

import chat.inly.messenger.designsystem.tokens.InlyColors
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Токены кита доступны десктопу и различают темы. */
class ThemeTokensTest {
    @Test fun darkAndLightDiffer() = assertNotEquals(InlyColors.dark.screenBackground, InlyColors.light.screenBackground)
    @Test fun windowIsDesktopSized() = assertTrue(DefaultWindowSize.width.value >= 800f)
}
