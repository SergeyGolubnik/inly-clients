/*
 * InlyContactRow.kt
 * Inly Android · Кит «Sova» · Компоненты · Содержимое
 *
 * Что делает: строка человека: аватар, имя (или «Контакт Inly»), вторая строка (язык, «был в сети»,
 * «Заблокирован», начало последнего сообщения), справа — стрелка или время, число непрочитанных, значок «@»
 * (меня упомянули, C-0052) и булавка закрепа.
 * Вся строка нажимаема, высота не меньше 56 dp (цель касания ≥ 48 dp, ERR-0216 iOS).
 * Зачем: список «Чатов», «Заблокированные» и карточка контакта показывают людей одинаково (iOS 2.0).
 * Связи: используют экраны :features; аватар — InlyAvatar.
 */

package chat.inly.messenger.designsystem.components.content

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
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
import chat.inly.messenger.designsystem.tokens.InlyRadius
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.models.communication.AvatarPhoto

/**
 * Строка человека. [title] — имя, [subtitle] — вторая строка (пустая не показывается), [initials] и [photo] — аватар.
 * [onClick] = `null` — строка не нажимается; иначе справа стрелка, а с [time], [unread] или [isPinned] — они. Долгое
 * касание — [onLongClick]; [isMuted] — значок «Без звука»; [mention] — знак упоминания меня («@»), [mentionLabel] —
 * его описание для TalkBack. Для TalkBack строка читается как «имя, подпись».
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
    mention: String? = null,
    mentionLabel: String? = null,
    onLongClick: (() -> Unit)? = null,
) {
    // Читаемая подпись строки для TalkBack: имя, вторая строка и упоминание.
    val description = listOfNotNull(title, subtitle.ifEmpty { null }, mentionLabel?.takeIf { mention != null })
        .joinToString(", ")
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
        if (time != null || hasBadges(unread, isPinned, isMuted, mention)) {
            Trailing(time = time, unread = unread, isPinned = isPinned, isMuted = isMuted, mention = mention)
        } else if (onClick != null) {
            InlyIconImage(icon = InlyIcon.CHEVRON, contentDescription = null, tint = InlyTheme.colors.textSecondary)
        }
    }
}

/** Есть что показать справа, кроме времени. */
private fun hasBadges(unread: Int, isPinned: Boolean, isMuted: Boolean, mention: String?): Boolean =
    unread > 0 || isPinned || isMuted || mention != null

/** Правая часть строки: время, счётчик непрочитанных, значок «@», булавка закрепа и «Без звука». */
@Composable
private fun Trailing(time: String?, unread: Int, isPinned: Boolean, isMuted: Boolean, mention: String?) {
    // Палитра темы.
    val colors = InlyTheme.colors
    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(InlySpacing.xxs)) {
        if (time != null) InlyHintText(text = time)
        if (unread > 0) InlyUnreadBadge(count = unread)
        mention?.let { sign -> MentionBadge(sign) }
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
}

/** Знак упоминания меня: капсула на акценте, как счётчик непрочитанных, но со знаком [sign] («@», C-0052). */
@Composable
private fun MentionBadge(sign: String) {
    // Палитра темы.
    val colors = InlyTheme.colors
    Box(
        modifier = Modifier
            .defaultMinSize(minWidth = InlySize.unreadBadge, minHeight = InlySize.unreadBadge)
            .background(colors.accent, InlyRadius.capsule)
            .padding(horizontal = InlySpacing.badgeHorizontal),
        contentAlignment = Alignment.Center,
    ) {
        InlyText(text = sign, style = InlyTheme.typography.caption2Bold, color = colors.onAccent, maxLines = 1)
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
