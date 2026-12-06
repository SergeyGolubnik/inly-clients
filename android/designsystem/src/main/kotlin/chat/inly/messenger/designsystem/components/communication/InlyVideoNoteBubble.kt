/*
 * InlyVideoNoteBubble.kt
 * Inly Android · Кит «Sova» · Компоненты · Общение
 *
 * Что делает: рисует видеокружок в ленте (C-0054): круг 220 dp с первым кадром и длительностью; касание — проигрывание
 * со звуком прямо в круге с кольцом прогресса по краю, повторное касание — пауза; не скачано — значок загрузки,
 * идёт передача — кольцо, файл стёрт — значок ошибки.
 * Зачем: кружок как в Telegram: без рамки пузыря и без полноэкранного просмотра, кадр играет на месте. Кадр —
 * TextureView (его можно обрезать кругом, SurfaceView нельзя), звук — MediaPlayer; одновременно играет один кружок.
 * Связи: InlyAttachmentState, InlyIcon, InlyHintText; рисует ChatBubbleItem в :features. Аналог на iOS —
 * InlyVideoNoteBubble.swift.
 */

package chat.inly.messenger.designsystem.components.communication

import android.graphics.SurfaceTexture
import android.view.TextureView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import chat.inly.messenger.designsystem.components.content.InlyIconImage
import chat.inly.messenger.designsystem.components.text.InlyHintText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlyRadius
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing
import kotlinx.coroutines.delay
import java.io.File

/** Сторона круга: как у кружков Telegram, но не шире пузыря. */
private val videoNoteSize = 220.dp

/** Толщина кольца проигрывания и передачи по краю круга. */
private val videoNoteRingStroke = 4.dp

/** Прозрачность подложки круглого значка, чтобы кадр под ним был виден. */
private const val NOTE_PLATE_ALPHA = 0.7f

/** Наименьшая доля кольца передачи: старт загрузки виден сразу. */
private const val MIN_RING = 0.04f

/** Начало кольца прогресса: сверху круга. */
private const val RING_START = -90f

/** Полный оборот кольца прогресса, градусов. */
private const val RING_TURN = 360f

/** Как часто обновляется кольцо прогресса, мс. */
private const val NOTE_TICK_MS = 50L

/**
 * Видеокружок в ленте.
 *
 * @param file файл кружка на телефоне; `null` — файла нет.
 * @param thumbnail первый кадр для круга; `null` — серый круг.
 * @param state состояние файла: готов, можно скачать, идёт передача, недоступен.
 * @param duration длительность словами («0:07»).
 * @param playLabel подпись «Воспроизвести» для TalkBack.
 * @param pauseLabel подпись «Пауза» для TalkBack.
 * @param onDownload касание значка загрузки.
 * @param modifier внешний модификатор.
 * @param onLongClick долгое касание — меню сообщения; `null` — меню нет.
 */
@Composable
public fun InlyVideoNoteBubble(
    file: File?,
    thumbnail: ImageBitmap?,
    state: InlyAttachmentState,
    duration: String,
    playLabel: String,
    pauseLabel: String,
    onDownload: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
) {
    // Палитра кита: подложка круга.
    val colors = InlyTheme.colors
    // Проигрывание этого кружка: новое на каждый файл.
    val playback = remember(file) { file?.let(::InlyVideoNotePlayback) }
    // Уход из ленты: звук и поверхность освобождаются.
    DisposableEffect(playback) { onDispose { playback?.stop() } }
    // Кольцо прогресса: место проигрывания раз в 50 мс, пока звук идёт.
    val playing = playback?.playing?.value == true
    LaunchedEffect(playback, playing) {
        while (playing) {
            playback.tick()
            delay(NOTE_TICK_MS)
        }
    }
    // Кадр проигрывания показан вместо миниатюры.
    val started = playback?.started?.value == true
    // Касание: скачать файл, начать или приостановить проигрывание.
    val onTap: () -> Unit = {
        when (state) {
            InlyAttachmentState.Download -> onDownload()
            InlyAttachmentState.Ready -> playback?.toggle()
            else -> Unit
        }
    }
    NoteCircle(
        state = state,
        playing = playing,
        duration = duration,
        playLabel = playLabel,
        pauseLabel = pauseLabel,
        onTap = onTap,
        onLongClick = onLongClick,
        modifier = modifier,
    ) {
        // Кадр проигрывания вместо миниатюры.
        NotePicture(playback = playback, started = started, thumbnail = thumbnail)
        // Состояние файла поверх кадра: загрузка, передача или «недоступно».
        NoteFileState(state)
        // Кольцо проигрывания по краю круга.
        NoteProgressRing(progress = playback?.progress?.value ?: 0f, visible = started)
        // Длительность снизу: подпись, пока кружок не играет.
        NoteDuration(duration = duration, visible = !started)
    }
}

/** Круг с размером, обрезкой и касаниями: играть, скачать, открыть меню. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NoteCircle(
    state: InlyAttachmentState,
    playing: Boolean,
    duration: String,
    playLabel: String,
    pauseLabel: String,
    onTap: () -> Unit,
    onLongClick: (() -> Unit)?,
    modifier: Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    // Палитра кита: подложка круга.
    val colors = InlyTheme.colors
    Box(
        modifier = modifier
            .size(videoNoteSize)
            .clip(InlyRadius.circle)
            .background(colors.controlFill)
            .combinedClickable(
                onClickLabel = when {
                    state != InlyAttachmentState.Ready -> null
                    playing -> pauseLabel
                    else -> playLabel
                },
                role = Role.Button,
                onLongClick = onLongClick,
                onClick = onTap,
            )
            .semantics {
                contentDescription = listOf(if (playing) pauseLabel else playLabel, duration)
                    .filter(String::isNotEmpty)
                    .joinToString(", ")
            },
        contentAlignment = Alignment.Center,
        content = content,
    )
}

/** Кадр кружка: TextureView с проигрыванием или первый кадр миниатюрой. */
@Composable
private fun NotePicture(playback: InlyVideoNotePlayback?, started: Boolean, thumbnail: ImageBitmap?) {
    if (playback != null && started) {
        AndroidView(
            factory = { context ->
                // Кадр видео: TextureView обрезается кругом, SurfaceView — нет.
                TextureView(context).apply {
                    surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                        override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) {
                            playback.attach(texture)
                        }

                        override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, w: Int, h: Int) = Unit

                        override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
                            playback.stop()
                            return true
                        }

                        override fun onSurfaceTextureUpdated(texture: SurfaceTexture) = Unit
                    }
                }
            },
            modifier = Modifier.fillMaxSize(),
        )
    } else {
        thumbnail?.let { picture ->
            Image(
                bitmap = picture,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        }
    }
}

/** Состояние файла в центре круга: значок загрузки, кольцо передачи или значок ошибки. */
@Composable
private fun NoteFileState(state: InlyAttachmentState) {
    when (state) {
        InlyAttachmentState.Ready -> Unit
        InlyAttachmentState.Download -> Box(
            modifier = Modifier
                .size(InlySize.roundButton)
                .background(
                    InlyTheme.colors.screenBackground.copy(alpha = NOTE_PLATE_ALPHA),
                    InlyRadius.circle,
                ),
            contentAlignment = Alignment.Center,
        ) {
            InlyIconImage(
                icon = InlyIcon.DOWNLOAD,
                contentDescription = null,
                tint = InlyTheme.colors.textPrimary,
            )
        }
        is InlyAttachmentState.Loading -> CircularProgressIndicator(
            progress = { state.progress.coerceIn(MIN_RING, 1f) },
            modifier = Modifier.size(InlySize.roundButton),
            color = InlyTheme.colors.accent,
            trackColor = InlyTheme.colors.progressTrack,
            strokeWidth = InlySize.progressIndicatorStroke,
        )
        InlyAttachmentState.Gone -> InlyIconImage(
            icon = InlyIcon.ERROR_CIRCLE,
            contentDescription = null,
            tint = InlyTheme.colors.textSecondary,
            size = InlySize.iconLarge,
        )
    }
}

/** Кольцо проигрывания по краю круга: цветом акцента, от верха по часовой. */
@Composable
private fun NoteProgressRing(progress: Float, visible: Boolean) {
    if (!visible) return
    // Цвет кольца — акцент кита.
    val accent = InlyTheme.colors.accent
    Canvas(modifier = Modifier.fillMaxSize()) {
        // Толщина линии и место под неё внутри круга.
        val stroke = videoNoteRingStroke.toPx()
        drawArc(
            color = accent,
            startAngle = RING_START,
            sweepAngle = RING_TURN * progress.coerceIn(0f, 1f),
            useCenter = false,
            topLeft = Offset(stroke / 2f, stroke / 2f),
            size = Size(size.width - stroke, size.height - stroke),
            style = Stroke(width = stroke),
        )
    }
}

/** Длительность снизу круга: подпись, пока кружок не играет. */
@Composable
private fun BoxScope.NoteDuration(duration: String, visible: Boolean) {
    if (!visible || duration.isEmpty()) return
    InlyHintText(
        text = duration,
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(InlySpacing.s),
    )
}

@InlyPreviews
@Composable
private fun InlyVideoNoteBubblePreview() {
    InlyPreviewSurface {
        InlyVideoNoteBubble(
            file = null,
            thumbnail = null,
            state = InlyAttachmentState.Ready,
            duration = "0:07",
            playLabel = "Play video message",
            pauseLabel = "Pause video message",
            onDownload = {},
        )
        InlyVideoNoteBubble(
            file = null,
            thumbnail = null,
            state = InlyAttachmentState.Download,
            duration = "0:07",
            playLabel = "Play video message",
            pauseLabel = "Pause video message",
            onDownload = {},
        )
        InlyVideoNoteBubble(
            file = null,
            thumbnail = null,
            state = InlyAttachmentState.Loading(0.4f),
            duration = "0:07",
            playLabel = "Play video message",
            pauseLabel = "Pause video message",
            onDownload = {},
        )
        InlyVideoNoteBubble(
            file = null,
            thumbnail = null,
            state = InlyAttachmentState.Gone,
            duration = "0:07",
            playLabel = "Play video message",
            pauseLabel = "Pause video message",
            onDownload = {},
        )
    }
}
