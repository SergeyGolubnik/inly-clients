/*
 * InlyVideoNoteRecorderView.kt
 * Inly Android · Кит «Sova» · Компоненты · Общение
 *
 * Что делает: круг предпросмотра записи видеокружка (C-0054, ADR-074): кадр фронтальной камеры в круге, по краю —
 * кольцо прогресса до предела записи, под кругом — сколько записано и кнопка смены камеры.
 * Зачем: кружок пишется «на месте», как в Telegram: человек видит себя, пока держит кнопку, и понимает, сколько
 * осталось до автоматической отправки. Окно камеры отдаётся наружу готовым: кит не знает ни ViewModel, ни записи.
 * Связи: рисует ChatComposerView; окно отдаёт AndroidVideoNoteHost (:services); данные — ChatUiState.VideoNote.
 */

package chat.inly.messenger.designsystem.components.communication

import androidx.camera.core.Preview
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import chat.inly.messenger.designsystem.components.buttons.InlyIconButton
import chat.inly.messenger.designsystem.components.buttons.InlyIconButtonStyle
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlyRadius
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing

/** Толщина кольца прогресса, dp. */
private val ringThickness = 4.dp

/** Полный круг кольца, градусов. */
private const val FULL_TURN = 360f

/** Начало кольца: сверху круга, градусов. */
private const val RING_START = -90f

/**
 * Круг предпросмотра записи видеокружка: [progress] 0…1 — сколько записано до предела, [elapsed] — то же словами
 * («0:07»), [flipLabel] и [onFlip] — кнопка смены камеры, [onHost] получает окно камеры один раз после его создания
 * (жизненный цикл экрана и поверхность PreviewView).
 */
@Composable
public fun InlyVideoNoteRecorderView(
    progress: Float,
    elapsed: String,
    flipLabel: String,
    onFlip: () -> Unit,
    onHost: (LifecycleOwner, Preview.SurfaceProvider) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Палитра темы: подложка под кадр и цвета кольца.
    val colors = InlyTheme.colors
    Column(
        modifier = modifier.padding(vertical = InlySpacing.xs),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(InlySpacing.xs),
    ) {
        Box(modifier = Modifier.size(InlySize.mediaWidth), contentAlignment = Alignment.Center) {
            if (LocalInspectionMode.current) {
                // В превью камеры нет: серый круг того же размера.
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .clip(InlyRadius.circle)
                        .background(colors.controlFill),
                )
            } else {
                PreviewWindow(onHost)
            }
            // Кольцо прогресса по краю круга: приглушённая дорожка и дуга записи.
            Canvas(modifier = Modifier.matchParentSize()) {
                // Толщина кольца и его радиус по внешнему краю круга.
                val stroke = ringThickness.toPx()
                val inset = stroke / 2
                val ring = Size(size.width - stroke, size.height - stroke)
                drawArc(
                    color = colors.progressTrack,
                    startAngle = 0f,
                    sweepAngle = FULL_TURN,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = ring,
                    style = Stroke(width = stroke),
                )
                drawArc(
                    color = colors.accent,
                    startAngle = RING_START,
                    sweepAngle = FULL_TURN * progress.coerceIn(0f, 1f),
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = ring,
                    style = Stroke(width = stroke),
                )
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(InlySpacing.s),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            InlyText(text = elapsed, style = InlyTheme.typography.bodyEmphasized, maxLines = 1)
            InlyIconButton(
                icon = InlyIcon.SWAP_LANGUAGES,
                contentDescription = flipLabel,
                onClick = onFlip,
                style = InlyIconButtonStyle.MUTED,
            )
        }
    }
}

/**
 * Кадр камеры в круге: предпросмотр CameraX обрезается формой круга.
 *
 * Только [PreviewView.ImplementationMode.COMPATIBLE]: он рисует в TextureView, а обычный SurfaceView формой не
 * обрезается — круг остался бы квадратом.
 */
@Composable
private fun PreviewWindow(onHost: (LifecycleOwner, Preview.SurfaceProvider) -> Unit) {
    // Контекст, жизненный цикл экрана и последний обработчик окна.
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnHost by rememberUpdatedState(onHost)
    // Окно камеры живёт, пока в композиции этот элемент.
    val previewView = remember {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }
    AndroidView(
        factory = { previewView },
        modifier = Modifier
            .fillMaxSize()
            .clip(InlyRadius.circle)
            .background(InlyTheme.colors.controlFill),
    )
    // Окно отдаётся один раз — после создания PreviewView, а не на каждой перекомпоновке.
    LaunchedEffect(previewView) { currentOnHost(lifecycleOwner, previewView.surfaceProvider) }
}

@InlyPreviews
@Composable
private fun InlyVideoNoteRecorderViewPreview() {
    InlyPreviewSurface {
        InlyVideoNoteRecorderView(
            progress = 0.35f,
            elapsed = "0:21",
            flipLabel = "Switch camera",
            onFlip = {},
            onHost = { _, _ -> },
        )
    }
}
