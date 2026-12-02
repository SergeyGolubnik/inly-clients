/*
 * CallPane.kt
 * Inly · Десктоп · Звонок
 *
 * Что делает: экран звонка поверх окна десктопа — имя собеседника, статус по фазе (вызов, входящий, таймер
 * разговора mm:ss, переподключение, конец звонка с причиной) и кнопки: «Ответить»/«Отклонить» на входящий,
 * «Микрофон»/«Камера»/«Завершить» в остальных фазах, «Закрыть» на конце. Видео: кадр собеседника на всё окно,
 * своё превью в углу (зеркальное, когда камера фронтальная).
 * Зачем: звонок живёт слоем над панелями, а не отдельным окном, как на телефоне (CallActivity): на десктопе окно
 * и так одно, и «Завершить» всегда на виду.
 * Связи: панель без состояния — состояние звонка и колбэки приходят из DesktopApp (AppState), кадры — из
 * CallVideoSurfaces движка (C-0027 Ф4); образец вёрстки — Android CallScreen и views/CallActiveView.
 */
package chat.inly.desktop.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.TextButton
import androidx.compose.material3.IconButton
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import chat.inly.messenger.models.communication.AvatarPhoto
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import chat.inly.desktop.InlyDesktop
import chat.inly.messenger.designsystem.tokens.InlyOpacity
import chat.inly.messenger.designsystem.tokens.InlyRadius
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.designsystem.tokens.InlyTextStyle
import chat.inly.messenger.models.call.CallEndReason
import chat.inly.messenger.models.call.CallPhase
import chat.inly.messenger.services.call.CallState
import chat.inly.messenger.services.call.video.CallVideoSurface
import chat.inly.messenger.services.call.video.CallVideoSurfaces
import java.util.Locale

/** Секунд в минуте: таймер разговора «mm:ss». */
private const val SECONDS_IN_MINUTE = 60

/** Разделитель статуса и причины конца звонка одной строкой. */
private const val STATUS_SEPARATOR = " · "

/** Отражающее преобразование кадра: своя фронтальная камера смотрит на себя, как в зеркало. */
private const val MIRRORED = -1f

/** Кадр без отражения: тыловая камера показывает мир как есть. */
private const val UNMIRRORED = 1f

/**
 * Экран звонка: [peerName] — имя собеседника, [state] — состояние звонка из AppState, [nowMillis] — «сейчас»
 * на монотонной шкале движка (по нему считается таймер), [surfaces] — экраны видео текущего звонка (`null` —
 * видео нет). Колбэки: [onAnswer] — «Ответить», [onHangUp] — «Отклонить» и «Завершить», [onToggleMute] —
 * микрофон, [onToggleCamera] — камера, [onDismiss] — «Закрыть» на конце звонка; [photo] — фото собеседника для
 * большой аватарки (`null` — буквы).
 */
@Composable
fun CallPane(
    peerName: String,
    state: CallState,
    nowMillis: Long,
    surfaces: CallVideoSurfaces?,
    onAnswer: () -> Unit,
    onHangUp: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleCamera: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    photo: AvatarPhoto? = null,
) {
    // Палитра кита.
    val colors = InlyDesktop.colors
    // Кадры: собеседник на всё окно, своё превью в углу; пока кадров нет — только имя, статус и кнопки.
    val frames = surfaces?.frames()
    Box(modifier = modifier.fillMaxSize().background(colors.screenBackground)) {
        if (frames?.remote != null) {
            Image(
                bitmap = frames.remote,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Column(
            modifier = Modifier.fillMaxSize().padding(InlySpacing.l),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Имя и статус — в середине свободной части окна: так экран звонка читается сразу, а не двумя углами.
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(InlySpacing.s),
                    modifier = if (frames?.remote != null) {
                        // На видео подпись читается поверх кадра: под ней затемнение кита.
                        Modifier
                            .background(colors.screenBackground.copy(alpha = InlyOpacity.videoScrim), InlyRadius.cardShape)
                            .padding(horizontal = InlySpacing.l, vertical = InlySpacing.m)
                    } else {
                        Modifier
                    },
                ) {
                    // Большая аватарка, пока нет видео собеседника (C-0063): как на экране звонка телефона.
                    if (frames?.remote == null) {
                        DesktopAvatar(name = peerName, photo = photo, size = InlySize.callAvatar)
                    }
                    Text(
                        text = peerName,
                        style = InlyDesktop.typography.style(InlyTextStyle.SCREEN_TITLE),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = statusText(state, nowMillis),
                        style = InlyDesktop.typography.style(InlyTextStyle.SUBHEADLINE),
                        color = colors.textSecondary,
                    )
                    // Звонок по ссылке ждёт гостя (C-0027 Ф5): ссылку показать и дать скопировать.
                    val link = state.linkUrl
                    if (link != null && state.phase !is CallPhase.Ended && state.phase != CallPhase.Active) {
                        val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
                        SelectionContainer {
                            Text(text = link, style = InlyDesktop.typography.style(InlyTextStyle.SUBHEADLINE), color = colors.accent)
                        }
                        TextButton(onClick = { clipboard.setText(androidx.compose.ui.text.AnnotatedString(link)) }) {
                            Text(DesktopStrings.copy, color = colors.accent)
                        }
                    }
                }
            }
            CallControls(
                state = state,
                onAnswer = onAnswer,
                onHangUp = onHangUp,
                onToggleMute = onToggleMute,
                onToggleCamera = onToggleCamera,
                onDismiss = onDismiss,
            )
        }
        if (frames?.local != null) {
            // Своё превью в углу: размер плитки кита, отражено, если камера фронтальная.
            Image(
                bitmap = frames.local,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(InlySpacing.l)
                    .size(width = InlySize.videoTileWidth, height = InlySize.videoTileHeight)
                    .graphicsLayer(scaleX = if (frames.localMirror) MIRRORED else UNMIRRORED)
                    .clip(InlyRadius.captureShape),
            )
        }
    }
}

/**
 * Кадры звонка в виде картинок Compose: последний кадр каждой поверхности.
 *
 * @property remote кадр собеседника; `null` — его видео не идёт.
 * @property local своё превью; `null` — камера не включена.
 * @property localMirror своё превью отражается по горизонтали (фронтальная камера).
 */
private data class CallFrames(
    val remote: ImageBitmap?,
    val local: ImageBitmap?,
    val localMirror: Boolean,
)

/** Последние кадры экранов видео звонка: потоки поверхностей читаются здесь, панель остаётся без состояния. */
@Composable
private fun CallVideoSurfaces.frames(): CallFrames = CallFrames(
    remote = remote.bitmap(),
    local = local.bitmap(),
    localMirror = local.mirror,
)

/** Последний кадр поверхности картинкой Compose; `null` — кадра ещё нет. */
@Composable
private fun CallVideoSurface.bitmap(): ImageBitmap? {
    // Кадр из потока поверхности: движок кладёт новый BufferedImage на каждый присланный кадр.
    val frame by frame.collectAsState()
    return frame?.let { image -> remember(image) { image.toComposeImageBitmap() } }
}

/** Ряд круглых кнопок звонка (C-0063, как InlyCallControlBar кита): иконка в круге, подпись под ним. */
@Composable
private fun CallControls(
    state: CallState,
    onAnswer: () -> Unit,
    onHangUp: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleCamera: () -> Unit,
    onDismiss: () -> Unit,
) {
    // Палитра кита.
    val colors = InlyDesktop.colors
    Row(
        horizontalArrangement = Arrangement.spacedBy(InlySpacing.screen),
        verticalAlignment = Alignment.Top,
    ) {
        when {
            state.phase == CallPhase.Incoming -> {
                CallButton(DesktopIcon.CALL_END, DesktopStrings.decline, colors.error, colors.onAccent, onHangUp)
                CallButton(DesktopIcon.CALL, DesktopStrings.answer, colors.accent, colors.onAccent, onAnswer)
            }
            state.phase is CallPhase.Ended -> CallButton(DesktopIcon.CLOSE, DesktopStrings.close, colors.controlFill, colors.textPrimary, onDismiss)
            else -> {
                // Микрофон выключен — кнопка светлая с перечёркнутым значком, включён — приглушённая заливка.
                CallButton(
                    icon = if (state.isMuted) DesktopIcon.MIC_OFF else DesktopIcon.MIC,
                    label = DesktopStrings.microphone,
                    fill = if (state.isMuted) colors.textPrimary else colors.controlFill,
                    tint = if (state.isMuted) colors.screenBackground else colors.textPrimary,
                    onClick = onToggleMute,
                )
                if (state.video.available) {
                    CallButton(
                        icon = DesktopIcon.VIDEO,
                        label = DesktopStrings.camera,
                        fill = if (state.video.cameraOn) colors.textPrimary else colors.controlFill,
                        tint = if (state.video.cameraOn) colors.screenBackground else colors.textPrimary,
                        onClick = onToggleCamera,
                    )
                }
                CallButton(DesktopIcon.CALL_END, DesktopStrings.endCall, colors.error, colors.onAccent, onHangUp)
            }
        }
    }
}

/** Круглая кнопка звонка [InlySize.callButton] с иконкой и подписью под кругом. */
@Composable
private fun CallButton(icon: DesktopIcon, label: String, fill: Color, tint: Color, onClick: () -> Unit) {
    // Палитра кита.
    val colors = InlyDesktop.colors
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(InlySpacing.xs)) {
        IconButton(
            onClick = onClick,
            modifier = Modifier.size(InlySize.callButton).background(fill, InlyRadius.circle)
                .semantics { contentDescription = label },
        ) {
            DesktopIconImage(icon = icon, tint = tint, size = InlySize.iconLarge + InlySpacing.xxs)
        }
        Text(text = label, style = InlyDesktop.typography.style(InlyTextStyle.CAPTION), color = colors.textSecondary, maxLines = 1)
    }
}

/** Статус звонка одной строкой: что происходит и, на конце, почему закончился. */
private fun statusText(state: CallState, nowMillis: Long): String = when (val phase = state.phase) {
    CallPhase.Idle, CallPhase.Starting, CallPhase.Ringing -> DesktopStrings.calling
    CallPhase.Incoming -> DesktopStrings.incomingCall
    // Таймер идёт от ответа: до ответа времени разговора нет, показываем «Вызов…».
    CallPhase.Active -> clockText(state.elapsedSeconds(nowMillis)) ?: DesktopStrings.calling
    CallPhase.Reconnecting -> DesktopStrings.reconnecting
    is CallPhase.Ended -> DesktopStrings.callEnded + reasonSuffix(phase.reason)
}

/** Причина конца звонка короткой строкой; пусто — причина без отдельного текста (положили трубку). */
private fun reasonSuffix(reason: CallEndReason): String = when (reason) {
    CallEndReason.DECLINED -> STATUS_SEPARATOR + DesktopStrings.callDeclined
    CallEndReason.BUSY -> STATUS_SEPARATOR + DesktopStrings.callBusy
    CallEndReason.RING_TIMEOUT, CallEndReason.WAIT_TIMEOUT -> STATUS_SEPARATOR + DesktopStrings.callNoAnswer
    CallEndReason.LOST_CONNECTION -> STATUS_SEPARATOR + DesktopStrings.callLostConnection
    CallEndReason.MAX_DURATION -> STATUS_SEPARATOR + DesktopStrings.callMaxDuration
    CallEndReason.BALANCE_EMPTY -> STATUS_SEPARATOR + DesktopStrings.callBalanceEmpty
    CallEndReason.SERVER_SHUTDOWN -> STATUS_SEPARATOR + DesktopStrings.callServerShutdown
    else -> ""
}

/** Секунды разговора как «mm:ss»; `null` — на звонок не ответили. */
private fun clockText(seconds: Int?): String? = seconds?.let { value ->
    String.format(Locale.ROOT, "%02d:%02d", value / SECONDS_IN_MINUTE, value % SECONDS_IN_MINUTE)
}
