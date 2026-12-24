/*
 * InlyKeyboardDismiss.kt
 * Inly Android · Кит «Sova» · Компоненты · Раскладка
 *
 * Что делает: убирает клавиатуру, когда палец листает экран или касается места без кнопок и полей.
 * Зачем: клавиатура закрывала нижнюю половину настроек и форм, а закрыть её было нечем (ERR-0392).
 * Связи: InlyScreenScaffold, InlySheetScaffold, InlyBottomSheet; на iOS то же делает scrollDismissesKeyboard.
 */

package chat.inly.messenger.designsystem.components.layout

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager

/**
 * Прокрутка пальцем и касание пустого места снимают фокус с поля, и клавиатура закрывается. Ставить снаружи прокрутки.
 */
@Composable
public fun Modifier.dismissesKeyboard(): Modifier {
    val focus = LocalFocusManager.current
    val connection = remember(focus) { KeyboardDismissConnection(focus) }
    return nestedScroll(connection)
        .pointerInput(connection) {
            awaitPointerEventScope {
                while (true) {
                    // Начальный проход: палец виден раньше, чем его заберёт прокрутка; события не поглощаем.
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    connection.touching = event.changes.any { it.pressed }
                }
            }
        }
        .pointerInput(focus) { detectTapGestures { focus.clearFocus() } }
}

/**
 * Прокрутка самим приложением (поле поднимается над клавиатурой) сюда не относится: только палец. По [NestedScrollSource]
 * их не различить, Compose помечает обе как `UserInput`, и фокус пропадал у полей внизу экрана (ERR-0395).
 */
private class KeyboardDismissConnection(private val focus: FocusManager) : NestedScrollConnection {
    /** Палец сейчас на экране. */
    var touching: Boolean = false

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (touching && source == NestedScrollSource.UserInput && available.y != 0f) focus.clearFocus()
        return Offset.Zero
    }
}
