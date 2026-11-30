/*
 * InlyContactRow.kt
 * Inly Android · Кит «Sova» · Компоненты · Содержимое
 *
 * Что делает: строка человека: аватар, имя (или «Контакт Inly»), вторая строка (язык, «был в сети»,
 * «Заблокирован», начало последнего сообщения), справа — стрелка или время, число непрочитанных и булавка закрепа.
 * Вся строка нажимаема, высота не меньше 56 dp (цель касания ≥ 48 dp, ERR-0216 iOS).
 * Зачем: список «Чатов», «Заблокированные» и карточка контакта показывают людей одинаково (iOS 2.0).
 * Связи: используют экраны :features; аватар — InlyAvatar.
 */

package chat.inly.messenger.designsystem.components.content

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import chat.inly.messenger.designsystem.components.communication.InlyUnreadBadge
import chat.inly.messenger.designsystem.components.text.InlyHintText
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.models.communication.AvatarPhoto

/**
 * Строка человека. [title] — имя, [subtitle] — вторая строка (пустая не показывается), [initials] и [photo] — аватар.
 * [onClick] = `null` — строка не нажимается; иначе справа стрелка, а с [time], [unread] или [isPinned] — они. Долгое
 * касание — [onLongClick]; [isMuted] — значок «Без звука». Для TalkBack строка читается как «имя, подпись».
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
public fun InlyContactRow(
    title: String,
    subtitle: String,
    initials: String,
    modifier: Modifier = Modifier,
    photo: AvatarPhoto? = null,
    onClick: (() -> Unit)? = null,
    time: String? = null,
    unread: Int = 0,
    isPinned: Boolean = false,
    isMuted: Boolean = false,
    onLongClick: (() -> Unit)? = null,
) {
    // Палитра темы.
    val colors = InlyTheme.colors
    // Читаемая подпись строки для TalkBack: имя и вторая строка.
    val description = if (subtitle.isEmpty()) title else "$title, $subtitle"
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = InlySize.contactRow)
            .then(
                if (onClick != null) {
                    Modifier.combinedClickable(role = Role.Button, onLongClick = onLongClick, onClick = onClick)
                } else {
                    Modifier
                },
            )
            .padding(vertical = InlySpacing.xxs)
            .semantics(mergeDescendants = true) { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(InlySpacing.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        InlyAvatar(initials = initials, photo = photo)
        Column(modifier = Modifier.weight(1f).clearAndSetSemantics { }) {
            InlyText(text = title, style = InlyTheme.typography.body, maxLines = 1)
            if (subtitle.isNotEmpty()) InlyHintText(text = subtitle)
        }
        // Есть что показать справа, кроме времени.
        val hasBadge = unread > 0 || isPinned || isMuted
        if (time != null || hasBadge) {
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(InlySpacing.xxs)) {
                if (time != null) InlyHintText(text = time)
                if (unread > 0) InlyUnreadBadge(count = unread)
                if (isPinned && unread == 0) {
                    InlyIconImage(icon = InlyIcon.PIN, contentDescription = null, tint = colors.textSecondary)
                }
                if (isMuted) {
                    InlyIconImage(
                        icon = InlyIcon.NOTIFICATIONS_OFF,
                        contentDescription = null,
                        tint = colors.textSecondary,
                    )
                }
            }
        } else if (onClick != null) {
            InlyIconImage(icon = InlyIcon.CHEVRON, contentDescription = null, tint = colors.textSecondary)
        }
    }
}

@InlyPreviews
@Composable
private fun InlyContactRowPreview() {
    InlyPreviewSurface {
        InlyContactRow(title = "Anna", subtitle = "es", initials = "A", onClick = {})
        InlyContactRow(title = "Mama", subtitle = "…", initials = "M", onClick = {}, time = "12:40", unread = 3)
        InlyContactRow(title = "Boris", subtitle = "…", initials = "B", onClick = {}, time = "9:05", isPinned = true)
        InlyContactRow(title = "Dasha", subtitle = "…", initials = "D", onClick = {}, time = "8:15", isMuted = true)
        InlyContactRow(title = "Inly", subtitle = "", initials = "")
    }
}
