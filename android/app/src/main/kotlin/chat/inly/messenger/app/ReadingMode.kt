/*
 * ReadingMode.kt
 * Inly Android · Оболочка
 *
 * Что делает: режим чтения темы (C-0126, ADR-116) — выбор в Настройках поверх системных настроек телефона.
 * Зачем: главное окно и окна звонков обязаны выглядеть одинаково; системный «Высокий контраст» (Android 14+) включает
 *   контрастную палитру сам, без переключателя в приложении.
 * Связи: AppearanceSettings.reading, InlyTheme; крупный и жирный шрифт системы Compose учитывает без нас.
 */

package chat.inly.messenger.app

import android.app.UiModeManager
import android.content.Context
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import chat.inly.messenger.designsystem.theme.InlyReading
import chat.inly.messenger.services.settings.AppearanceSettings

/** Режим чтения из [settings] и системы. */
@Composable
internal fun rememberReading(settings: AppearanceSettings): InlyReading {
    val reading by settings.reading.collectAsState()
    return InlyReading(
        textScale = reading.textSize.scale,
        highContrast = reading.highContrast || systemHighContrast(),
        boldText = reading.boldText,
    )
}

/** В телефоне выбран высокий контраст; до Android 14 такой настройки нет. */
@Composable
private fun systemHighContrast(): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return false
    val context = LocalContext.current
    val manager = remember(context) { context.getSystemService(Context.UI_MODE_SERVICE) as UiModeManager }
    var contrast by remember { mutableStateOf(manager.contrast) }
    DisposableEffect(manager) {
        val listener = UiModeManager.ContrastChangeListener { contrast = it }
        manager.addContrastChangeListener(context.mainExecutor, listener)
        onDispose { manager.removeContrastChangeListener(listener) }
    }
    return contrast >= HIGH_CONTRAST
}

/** «Высокий» в системной шкале: 0 — обычный, 0.5 — средний, 1 — высокий. */
private const val HIGH_CONTRAST = 1f
