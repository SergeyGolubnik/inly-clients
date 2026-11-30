/*
 * InlyAttachmentView.kt
 * Inly Android · Кит «Sova» · Компоненты · Общение
 *
 * Что делает: рисует вложение внутри пузыря: фото и видео — плиткой нужного соотношения сторон с миниатюрой, кнопкой
 * «скачать» и кольцом передачи; документ — строкой с именем и размером; голосовое — кнопкой «играть», полосой хода и
 * скоростью. Файл стёрт — «Файл недоступен».
 * Зачем: пузырь «как в WhatsApp» (ADR-0037 iOS): плитка занимает место ещё до скачивания, поэтому лента не прыгает.
 * Связи: InlyAttachmentModel; используется InlyMessageBubble; строки `chat_attach_*`, `chat_voice_*`. Аналог на iOS —
 * InlyAttachmentView.swift.
 */

package chat.inly.messenger.designsystem.components.communication

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import chat.inly.messenger.designsystem.components.content.InlyIconImage
import chat.inly.messenger.designsystem.components.text.InlyHintText
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlyRadius
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing

/**
 * Вложение в пузыре. [onClick] — открыть или скачать (фото, видео, документ), [onPlay] — играть или пауза голосового,
 * [onSpeed] — следующая скорость голосового.
 */
@Composable
public fun InlyAttachmentView(
    model: InlyAttachmentModel,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {},
    onPlay: () -> Unit = {},
    onSpeed: () -> Unit = {},
) {
    when (model.kind) {
        InlyAttachmentKind.PHOTO, InlyAttachmentKind.VIDEO -> MediaTile(model, modifier, onClick)
        InlyAttachmentKind.FILE -> FileRow(model, modifier, onClick)
        InlyAttachmentKind.VOICE -> VoiceRow(model, modifier, onPlay, onSpeed)
    }
}

/** Плитка фото или видео: миниатюра или заготовка, поверх — состояние передачи. */
@Composable
private fun MediaTile(model: InlyAttachmentModel, modifier: Modifier, onClick: () -> Unit) {
    // Палитра темы и соотношение сторон в пределах, чтобы вертикальные кадры не растягивали ленту.
    val colors = InlyTheme.colors
    val aspect = (model.aspect ?: DEFAULT_ASPECT).coerceIn(InlySize.mediaMinAspect, InlySize.mediaMaxAspect)
    Box(
        modifier = modifier
            .width(InlySize.mediaWidth)
            .aspectRatio(aspect)
            .clip(InlyRadius.bannerShape)
            .background(colors.controlFill)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        model.thumbnail?.let { picture ->
            Image(
                bitmap = picture,
                contentDescription = null,
                modifier = Modifier.matchParentSize(),
                contentScale = ContentScale.Crop,
            )
        }
        TransferOverlay(model)
        if (model.kind == InlyAttachmentKind.VIDEO && model.state == InlyAttachmentState.Ready) {
            RoundBadge(icon = InlyIcon.PLAY, description = model.labels.play)
        }
        if (model.detail.isNotEmpty() && model.kind == InlyAttachmentKind.VIDEO) {
            InlyHintText(
                text = model.detail,
                modifier = Modifier.align(Alignment.BottomStart).padding(InlySpacing.s),
            )
        }
    }
}

/** Состояние передачи поверх плитки: «скачать» с размером, кольцо или «Файл недоступен». */
@Composable
private fun TransferOverlay(model: InlyAttachmentModel) {
    when (val state = model.state) {
        InlyAttachmentState.Ready -> Unit
        InlyAttachmentState.Download -> Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(InlySpacing.xxs),
        ) {
            RoundBadge(icon = InlyIcon.DOWNLOAD, description = model.labels.download)
            if (model.detail.isNotEmpty()) InlyHintText(text = model.detail)
        }
        is InlyAttachmentState.Loading -> LoadingRing(state.progress)
        InlyAttachmentState.Gone -> InlyHintText(
            text = model.labels.gone,
            modifier = Modifier.padding(InlySpacing.m),
        )
    }
}

/** Круглая накладка с иконкой на плитке. */
@Composable
private fun RoundBadge(icon: InlyIcon, description: String) {
    Box(
        modifier = Modifier
            .size(InlySize.roundButton)
            .background(InlyTheme.colors.screenBackground.copy(alpha = PLATE_ALPHA), InlyRadius.circle),
        contentAlignment = Alignment.Center,
    ) {
        InlyIconImage(icon = icon, contentDescription = description, tint = InlyTheme.colors.textPrimary)
    }
}

/** Кольцо передачи с долей [progress]. */
@Composable
private fun LoadingRing(progress: Float) {
    CircularProgressIndicator(
        progress = { progress.coerceIn(MIN_RING, 1f) },
        modifier = Modifier.size(InlySize.roundButton),
        color = InlyTheme.colors.accent,
        trackColor = InlyTheme.colors.progressTrack,
        strokeWidth = InlySize.progressIndicatorStroke,
    )
}

/** Документ: значок или кольцо, имя и размер. */
@Composable
private fun FileRow(model: InlyAttachmentModel, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier = modifier
            .width(InlySize.mediaWidth)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = InlySpacing.xxs),
        horizontalArrangement = Arrangement.spacedBy(InlySpacing.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.size(InlySize.roundButton), contentAlignment = Alignment.Center) {
            StateGlyph(model, ready = InlyIcon.DOCUMENT, readyDescription = null)
        }
        Column(modifier = Modifier.weight(1f)) {
            InlyText(text = model.title.orEmpty(), maxLines = 1)
            InlyHintText(text = detailOf(model))
        }
    }
}

/** Голосовое: кнопка «играть» (или «скачать»), полоса хода, длительность и скорость. */
@Composable
private fun VoiceRow(model: InlyAttachmentModel, modifier: Modifier, onPlay: () -> Unit, onSpeed: () -> Unit) {
    // Палитра темы.
    val colors = InlyTheme.colors
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(InlySpacing.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(InlySize.roundButton)
                .background(colors.accent.copy(alpha = PLATE_ALPHA), InlyRadius.circle)
                .clickable(role = Role.Button, onClick = onPlay),
            contentAlignment = Alignment.Center,
        ) {
            StateGlyph(
                model = model,
                ready = if (model.isPlaying) InlyIcon.CALL_ON_HOLD else InlyIcon.PLAY,
                readyDescription = if (model.isPlaying) model.labels.pause else model.labels.play,
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(InlySpacing.xxs)) {
            ProgressTrack(progress = model.progress)
            InlyHintText(text = detailOf(model))
        }
        model.speedTitle?.let { speed ->
            InlyText(
                text = speed,
                modifier = Modifier
                    .background(colors.controlFill, InlyRadius.capsule)
                    .clickable(role = Role.Button, onClick = onSpeed)
                    .padding(horizontal = InlySpacing.s, vertical = InlySpacing.xxs),
                style = InlyTheme.typography.caption2Bold,
                color = colors.accent,
            )
        }
    }
}

/** Значок состояния файла: кольцо передачи, «скачать» или значок [ready] готового файла. */
@Composable
private fun StateGlyph(model: InlyAttachmentModel, ready: InlyIcon, readyDescription: String?) {
    // Палитра темы.
    val accent = InlyTheme.colors.accent
    when (val state = model.state) {
        is InlyAttachmentState.Loading -> LoadingRing(state.progress)
        InlyAttachmentState.Download -> InlyIconImage(InlyIcon.DOWNLOAD, model.labels.download, tint = accent)
        else -> InlyIconImage(ready, readyDescription, tint = accent)
    }
}

/** Подпись под вложением: размер или длительность, у стёртого файла — «Файл недоступен». */
private fun detailOf(model: InlyAttachmentModel): String =
    if (model.state == InlyAttachmentState.Gone) model.labels.gone else model.detail

/** Полоса хода проигрывания. */
@Composable
private fun ProgressTrack(progress: Float) {
    // Палитра темы.
    val colors = InlyTheme.colors
    Box(
        modifier = Modifier
            .width(InlySize.voiceTrackWidth)
            .size(width = InlySize.voiceTrackWidth, height = InlySize.voiceTrackHeight)
            .clip(InlyRadius.capsule)
            .background(colors.progressTrack),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(progress.coerceIn(0f, 1f))
                .size(width = InlySize.voiceTrackWidth, height = InlySize.voiceTrackHeight)
                .background(colors.accent),
        )
    }
}

/** Подписи образца для превью. */
private val LABELS =
    InlyAttachmentLabels(download = "Download", play = "Play", pause = "Pause", gone = "File unavailable")

/** Соотношение сторон плитки, пока кадр неизвестен: 4 × 3. */
private const val DEFAULT_ASPECT = 4f / 3f

/** Прозрачность подложки круглой кнопки. */
private const val PLATE_ALPHA = 0.7f

/** Наименьшая доля кольца: старт передачи виден сразу. */
private const val MIN_RING = 0.04f

@InlyPreviews
@Composable
private fun InlyAttachmentViewPreview() {
    InlyPreviewSurface {
        // Образцы вложений разных видов.
        val photo = InlyAttachmentModel(InlyAttachmentKind.PHOTO, detail = "1,2 MB", aspect = 1.3f, labels = LABELS)
        InlyAttachmentView(photo.copy(state = InlyAttachmentState.Download))
        InlyAttachmentView(InlyAttachmentModel(InlyAttachmentKind.VIDEO, detail = "0:21", aspect = 0.75f))
        // Документ и голосовое образца.
        val file = InlyAttachmentModel(InlyAttachmentKind.FILE, detail = "240 KB", title = "Report.pdf")
        InlyAttachmentView(file)
        InlyAttachmentView(file.copy(state = InlyAttachmentState.Loading(0.5f)))
        // Голосовое образца.
        val voice = InlyAttachmentModel(InlyAttachmentKind.VOICE, detail = "0:07", speedTitle = "1×")
        InlyAttachmentView(voice.copy(progress = 0.4f, isPlaying = true))
        InlyAttachmentView(photo.copy(state = InlyAttachmentState.Gone))
    }
}
