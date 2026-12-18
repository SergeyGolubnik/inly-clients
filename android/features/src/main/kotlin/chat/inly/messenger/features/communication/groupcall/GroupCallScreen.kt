/*
 * GroupCallScreen.kt
 * Inly Android · Features · Групповой звонок · Экран
 *
 * Что делает: экран группового звонка (C-0071): сверху название группы и «N участников» (при входе — «Подключение…»),
 * в середине сетка плиток до шести человек, снизу кнопки «Микрофон», «Динамик», «Камера», «Сменить камеру»
 * (при видео) и красная «Выйти». Отказ сервера — тост: «В звонке уже 6 человек» или «Не удалось подключиться к звонку».
 * Звонок кончился — окно закрывается.
 * Зачем: один экран на все групповые звонки — и начатый из чата, и принятый из уведомления; он живёт в отдельном окне
 * (GroupCallActivity), чтобы «Выйти» было видно и на заблокированном телефоне.
 * Связи: GroupCallViewModel, GroupCallGrid, GroupCallVideo (готовый composable видео участника); кит —
 * InlyCallControlButton. Аналог на iOS — GroupCallScreen.swift (C-0071 Ф6).
 */

package chat.inly.messenger.features.communication.groupcall

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.designsystem.components.call.InlyCallControlButton
import chat.inly.messenger.designsystem.components.call.InlyCallControlStyle
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.text.resolve
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.features.communication.call.rememberCameraGate
import chat.inly.messenger.features.communication.groups.memberCountText
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.launch

/** Экран группового звонка; [onClose] зовётся, когда звонка больше нет: окно пора закрыть. */
@Composable
public fun GroupCallScreen(viewModel: GroupCallViewModel, onClose: () -> Unit, modifier: Modifier = Modifier) {
    // Состояние экрана; сбор останавливается, когда окно не видно.
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // Отказ сервера — тост: окно короткое, плашку читать некогда.
    val context = LocalContext.current
    val errorText = state.error?.resolve()
    LaunchedEffect(state.closed) { if (state.closed) onClose() }
    LaunchedEffect(errorText) { errorText?.let { Toast.makeText(context, it, Toast.LENGTH_LONG).show() } }
    // Камера включается после разрешения: одноразовое разрешение могло истечь с прошлого звонка (C-0071 Ф8).
    val camera = rememberCameraGate()
    // Ожидание маршрута отменяется вместе с экраном.
    val scope = rememberCoroutineScope()
    GroupCallContent(
        state = state,
        video = { identity, cameraOn, tileModifier ->
            GroupCallVideo(viewModel.groupCalls, identity, cameraOn, tileModifier)
        },
        onToggleMicrophone = viewModel::onToggleMicrophone,
        onToggleSpeaker = {
            scope.launch {
                if (!viewModel.onToggleSpeaker()) {
                    Toast.makeText(context, R.string.groupCall_routeFailedAndroid, Toast.LENGTH_SHORT).show()
                }
            }
        },
        onToggleCamera = {
            if (state.cameraOn) viewModel.onToggleCamera() else camera(viewModel::onToggleCamera) {}
        },
        onSwitchCamera = viewModel::onSwitchCamera,
        onLeave = viewModel::onLeave,
        modifier = modifier,
    )
}

/** Экран без ViewModel: состояние [state] и лямбды намерений; видео приходит слотом — так экран превьюится без SDK. */
@Composable
@Suppress("LongParameterList") // одно намерение экрана — одна лямбда: так видно, что экран умеет
internal fun GroupCallContent(
    state: GroupCallUiState,
    video: GroupCallVideoSlot,
    onToggleMicrophone: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onToggleCamera: () -> Unit,
    onSwitchCamera: () -> Unit,
    onLeave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Поверх видео — всегда тёмная тема: имена и кнопки читаются на любом кадре.
    InlyTheme(darkTheme = true) {
        Box(modifier = modifier.fillMaxSize().background(InlyTheme.colors.screenBackground)) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = InlySpacing.l, vertical = InlySpacing.m),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(InlySpacing.m),
            ) {
                GroupCallHeader(state)
                GroupCallGrid(tiles = state.tiles, video = video, modifier = Modifier.fillMaxSize().weight(1f))
                GroupCallControls(
                    state = state,
                    onToggleMicrophone = onToggleMicrophone,
                    onToggleSpeaker = onToggleSpeaker,
                    onToggleCamera = onToggleCamera,
                    onSwitchCamera = onSwitchCamera,
                    onLeave = onLeave,
                )
            }
        }
    }
}

/** Шапка: название группы и «N участников»; при входе — «Подключение…». */
@Composable
private fun GroupCallHeader(state: GroupCallUiState) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(InlySpacing.xs),
    ) {
        InlyText(
            text = state.groupName.resolve(),
            modifier = Modifier.semantics { heading() },
            style = InlyTheme.typography.screenTitle,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
        InlyText(
            text = if (state.connecting) {
                stringResource(R.string.call_state_connecting)
            } else {
                memberCountText(state.memberCount).resolve()
            },
            style = InlyTheme.typography.callout,
            color = InlyTheme.colors.textSecondary,
            maxLines = 1,
        )
    }
}

/** На узком экране пять кнопок видео раскладываем в два ряда, не уменьшая область нажатия. */
@Composable
private fun GroupCallControls(
    state: GroupCallUiState,
    onToggleMicrophone: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onToggleCamera: () -> Unit,
    onSwitchCamera: () -> Unit,
    onLeave: () -> Unit,
) {
    BoxWithConstraints {
        // Четыре кнопки аудио помещаются даже при ширине экрана 320 dp.
        val gap = InlySpacing.s
        val count = if (state.cameraOn) VIDEO_BUTTONS else AUDIO_BUTTONS
        val perRow = if (maxWidth < (InlySize.callButton + gap) * count - gap) NARROW_ROW else count
        val width = minOf((maxWidth + gap) / perRow - gap, InlySize.callButton + InlySpacing.l)
        val button = Modifier.width(width)
        FlowRow(
            maxItemsInEachRow = perRow,
            horizontalArrangement = Arrangement.spacedBy(gap, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(gap),
        ) {
            // Как в личном звонке: перечёркнутый микрофон «Звук выкл.» подсвечен, только когда звук выключен (C-0074).
            InlyCallControlButton(
                modifier = button,
                icon = InlyIcon.MIC_OFF,
                title = stringResource(R.string.call_control_mute),
                onClick = onToggleMicrophone,
                style = if (state.micOn) InlyCallControlStyle.NORMAL else InlyCallControlStyle.ON,
            )
            InlyCallControlButton(
                modifier = button.semantics { toggleableState = ToggleableState(state.speakerOn) },
                icon = InlyIcon.SPEAKER,
                title = stringResource(R.string.call_route_speaker),
                onClick = onToggleSpeaker,
                style = if (state.speakerOn) InlyCallControlStyle.ON else InlyCallControlStyle.NORMAL,
            )
            InlyCallControlButton(
                modifier = button,
                icon = InlyIcon.VIDEO,
                title = stringResource(R.string.groupCall_cameraAndroid),
                onClick = onToggleCamera,
                style = if (state.cameraOn) InlyCallControlStyle.ON else InlyCallControlStyle.NORMAL,
            )
            // Менять камеру можно только когда она включена: иначе менять нечего.
            if (state.cameraOn) {
                InlyCallControlButton(
                    modifier = button,
                    icon = InlyIcon.SWAP_LANGUAGES,
                    title = stringResource(R.string.groupCall_switchCameraAndroid),
                    onClick = onSwitchCamera,
                )
            }
            InlyCallControlButton(
                modifier = button,
                icon = InlyIcon.CALL_END,
                title = stringResource(R.string.groupCall_leaveAndroid),
                onClick = onLeave,
                style = InlyCallControlStyle.END,
            )
        }
    }
}

/** Постоянные действия звонка. */
private const val AUDIO_BUTTONS = 4

/** При видео добавляется смена камеры. */
private const val VIDEO_BUTTONS = 5

/** В первом ряду остаются микрофон, динамик и камера. */
private const val NARROW_ROW = 3

@InlyPreviews
@Composable
private fun GroupCallContentPreview() {
    GroupCallContent(
        state = GroupCallUiState(
            groupName = UiText.Raw("Семья"),
            memberCount = 3,
            micOn = true,
            cameraOn = true,
            tiles = persistentListOf(
                GroupCallUiState.Tile(identity = null, name = UiText.Raw("Вы"), video = true),
                GroupCallUiState.Tile(identity = "m2:1", name = UiText.Raw("Боб"), "Б", speaking = true),
                GroupCallUiState.Tile(identity = "m3:1", name = UiText.Raw("Аня"), "А", micOn = false, secured = false),
            ),
        ),
        video = { _, _, _ -> },
        onToggleMicrophone = {},
        onToggleSpeaker = {},
        onToggleCamera = {},
        onSwitchCamera = {},
        onLeave = {},
    )
}
