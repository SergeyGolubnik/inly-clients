/*
 * GroupCallGrid.kt
 * Inly Android · Features · Групповой звонок · Вид
 *
 * Что делает: сетка плиток звонка (C-0071): 1 участник — на весь экран, 2 — столбец, 3–4 — 2×2, 5–6 — 2×3. Плитка —
 * видео участника (GroupCallVideo), а без камеры круг с инициалами и имя; говорит — рамка акцентного цвета; микрофон
 * выключен — значок MIC_OFF; ключ кадров не получен — «Подключается…».
 * Зачем: до шести человек видны одновременно (ADR-078 п.8); раскладка — одно правило, а не шесть веток по числу людей.
 * Связи: GroupCallUiState.Tile, GroupCallScreen; видео — GroupCallVideo (:features, готовый composable);
 * кит — InlyAvatar, InlyText, InlyIconImage.
 */

package chat.inly.messenger.features.communication.groupcall

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.designsystem.components.content.InlyAvatar
import chat.inly.messenger.designsystem.components.content.InlyIconImage
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.text.resolve
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlyRadius
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/** Видео одной плитки: identity (`null` — моё), камера включена, место. */
internal typealias GroupCallVideoSlot = @Composable (identity: String?, cameraOn: Boolean, modifier: Modifier) -> Unit

/** Сетка плиток [tiles]: раскладка зависит только от их числа. */
@Composable
internal fun GroupCallGrid(
    tiles: ImmutableList<GroupCallUiState.Tile>,
    video: GroupCallVideoSlot,
    modifier: Modifier = Modifier,
) {
    // Один-два человека — столбец, дальше две колонки (2×2 и 2×3, ADR-078 п.8).
    val columns = if (tiles.size <= 2) 1 else 2
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(InlySpacing.s)) {
        tiles.chunked(columns).forEach { line ->
            Row(
                modifier = Modifier.fillMaxWidth().weight(1f),
                horizontalArrangement = Arrangement.spacedBy(InlySpacing.s),
            ) {
                line.forEach { tile ->
                    GroupCallTile(tile = tile, video = video, modifier = Modifier.weight(1f).fillMaxHeight())
                }
                // Неполная строка: пустые места, чтобы плитка не растягивалась на всю ширину.
                repeat(columns - line.size) { Spacer(modifier = Modifier.weight(1f)) }
            }
        }
    }
}

/** Плитка участника: видео или круг с инициалами, имя, значки микрофона и подключения. */
@Composable
private fun GroupCallTile(tile: GroupCallUiState.Tile, video: GroupCallVideoSlot, modifier: Modifier = Modifier) {
    // Палитра темы: подложка плитки и рамка говорящего.
    val colors = InlyTheme.colors
    Box(
        modifier = modifier
            .clip(InlyRadius.cardShape)
            .background(colors.surfaceCard)
            .then(speakingFrame(tile.speaking)),
        contentAlignment = Alignment.Center,
    ) {
        // Камера включена — видео, иначе круг с инициалами и имя под ним.
        if (tile.video) {
            video(tile.identity, true, Modifier.fillMaxSize())
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                InlyAvatar(initials = tile.initials, size = InlySize.avatarLarge)
                InlyText(
                    text = tile.name.resolve(),
                    modifier = Modifier.padding(top = InlySpacing.s),
                    style = InlyTheme.typography.subheadline,
                    maxLines = 1,
                )
            }
        }
        // Имя поверх видео: у видео нет подписи снизу, а лица не всегда узнаются.
        if (tile.video) {
            InlyText(
                text = tile.name.resolve(),
                modifier = Modifier.align(Alignment.BottomStart).padding(InlySpacing.s),
                style = InlyTheme.typography.footnote,
                maxLines = 1,
            )
        }
        if (!tile.micOn) {
            InlyIconImage(
                icon = InlyIcon.MIC_OFF,
                contentDescription = null,
                modifier = Modifier.align(Alignment.TopEnd).padding(InlySpacing.s),
                tint = colors.textPrimary,
            )
        }
        // Ключ кадров участника ещё не пришёл: его видео и звук расшифруются через миг.
        if (!tile.secured) {
            InlyText(
                text = stringResource(R.string.groupCall_connectingMemberAndroid),
                modifier = Modifier.align(Alignment.BottomEnd).padding(InlySpacing.s),
                style = InlyTheme.typography.caption,
                color = colors.textSecondary,
                maxLines = 1,
            )
        }
    }
}

/** Рамка говорящего: акцентный цвет и скругление плитки; молчит — рамки нет. */
@Composable
private fun speakingFrame(speaking: Boolean): Modifier =
    if (speaking) Modifier.border(InlySize.selectionStroke, InlyTheme.colors.accent, InlyRadius.cardShape) else Modifier

@InlyPreviews
@Composable
private fun GroupCallGridPreview() {
    InlyPreviewSurface {
        GroupCallGrid(
            tiles = persistentListOf(
                GroupCallUiState.Tile(identity = null, name = UiText.Raw("Вы"), micOn = true),
                GroupCallUiState.Tile(identity = "m2:1", name = UiText.Raw("Боб"), "Б", speaking = true),
                GroupCallUiState.Tile(identity = "m3:1", name = UiText.Raw("Аня"), "А", micOn = false),
            ),
            video = { _, _, _ -> },
        )
    }
}
