/*
 * GroupCallBar.kt
 * Inly Desktop · Чат группы
 *
 * Что делает: плашка под шапкой чата группы, пока в группе идёт звонок: «Идёт звонок · N — ответьте с телефона».
 * Зачем: в групповой звонок входит только телефон (protocol/group-calls.md); десктоп сообщает о звонке, но кнопки
 * «Войти» у него нет (C-0071 Ф7, parity.md).
 * Связи: AppState.selectedGroupCall, ChatPane (под PinnedBar), DesktopStrings.groupCallBar.
 */

package chat.inly.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import chat.inly.desktop.InlyDesktop
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.designsystem.tokens.InlyTextStyle
import chat.inly.messenger.services.groupcall.GroupCallInfo

/** Плашка идущего звонка группы; [call] `null` — плашки нет. Фон непрозрачный: лента под ней не просвечивает (ERR-0114). */
@Composable
internal fun GroupCallBar(call: GroupCallInfo?) {
    if (call == null) return
    // Палитра кита.
    val colors = InlyDesktop.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surfaceCard)
            .padding(horizontal = InlySpacing.l, vertical = InlySpacing.xs),
        horizontalArrangement = Arrangement.spacedBy(InlySpacing.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DesktopIconImage(if (call.video) DesktopIcon.VIDEO else DesktopIcon.CALL, colors.accent)
        Text(
            text = DesktopStrings.groupCallBar(call.participants.size),
            style = InlyDesktop.typography.style(InlyTextStyle.FOOTNOTE),
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
