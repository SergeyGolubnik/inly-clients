/*
 * InviteScreen.kt
 * Inly Android · Общение · Приглашение · Экран
 *
 * Что делает: экран «Добавить контакт»: переключатель «Мой QR / Сканировать», шаг имени, QR, ссылка и код, «Мои
 * приглашения» (список действующих кодов с отзывом), сканер и ручной ввод, вопрос «Как записать?» после добавления.
 * Камеру просит в момент нужды; «Поделиться ссылкой» открывает системный выбор приложений.
 * Зачем: единственный вход в контакты (iOS 2.0, InviteSheet). Системный выбор приложений не требует разрешения на
 * контакты: номера и адресная книга приложению не нужны (play-policy).
 * Связи: InviteViewModel; кит — InlySheetScaffold, InlySegmentedPicker, InlyInputDialog; открывает AppRoot.
 */

package chat.inly.messenger.features.communication.invite

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.content.InlyInputDialog
import chat.inly.messenger.designsystem.components.controls.InlySegmentedPicker
import chat.inly.messenger.designsystem.components.layout.InlySheetScaffold
import chat.inly.messenger.designsystem.components.text.InlyStatusKind
import chat.inly.messenger.designsystem.components.text.InlyStatusText
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.text.resolve
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.features.communication.invite.views.InviteListSheet
import chat.inly.messenger.features.communication.invite.views.InviteMyQrView
import chat.inly.messenger.features.communication.invite.views.InviteNameStep
import chat.inly.messenger.features.communication.invite.views.InviteScanView
import chat.inly.messenger.features.communication.model.CameraAccess
import chat.inly.messenger.features.communication.model.InviteTab
import chat.inly.messenger.features.communication.presentation.shareLinkText
import chat.inly.messenger.features.communication.preview.CommunicationPreviewData
import kotlinx.collections.immutable.persistentListOf

/** Экран «Добавить контакт»; [onClose] закрывает его. */
@Composable
public fun InviteScreen(viewModel: InviteViewModel, onClose: () -> Unit, modifier: Modifier = Modifier) {
    // Состояние экрана и контекст для камеры и «Поделиться».
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // «Мои приглашения» открыты в этом же экране: закрытие списка возвращает «Мой QR», а не закрывает лист целиком.
    var showsInvites by rememberSaveable { mutableStateOf(false) }
    // Текст «Поделиться» на языке интерфейса: разворачивается здесь, потому что намерение — не композиция.
    val shareText = state.shareText?.resolve()
    // Системный запрос камеры: ответ уходит во ViewModel.
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        viewModel.onCameraPermission(granted)
    }
    DisposableEffect(viewModel) {
        viewModel.onVisibilityChange(visible = true)
        onDispose { viewModel.onVisibilityChange(visible = false) }
    }
    // «Назад» на открытом списке возвращает «Мой QR», не закрывая «Добавить контакт».
    BackHandler(enabled = showsInvites) { showsInvites = false }
    // На вкладке «Сканировать» камера проверяется и, если нужно, запрашивается один раз.
    LaunchedEffect(state.tab, state.cameraAccess) {
        if (state.tab != InviteTab.SCAN || state.cameraAccess != CameraAccess.UNKNOWN) return@LaunchedEffect
        if (hasCamera(context)) viewModel.onCameraPermission(true) else camera.launch(Manifest.permission.CAMERA)
    }
    if (showsInvites) {
        InviteListContent(viewModel = viewModel.inviteList, onClose = { showsInvites = false }, modifier = modifier)
        return
    }
    InviteContent(
        state = state,
        onTabSelect = viewModel::onTabSelect,
        onNameChange = { text -> viewModel.onTextChange(InviteField.NAME, text) },
        onNameConfirm = viewModel::onNameConfirm,
        onShare = { shareText?.let { text -> shareLinkText(context, text) } },
        onOpenInvites = { showsInvites = true },
        onAllowNotifications = viewModel::onAllowNotifications,
        onScanned = viewModel::onScanned,
        onManualCodeChange = { text -> viewModel.onTextChange(InviteField.MANUAL_CODE, text) },
        onAddByCode = viewModel::onAddByCode,
        onNameSaved = viewModel::onNameAnswered,
        onNameSkipped = { viewModel.onNameAnswered(null) },
        onClose = onClose,
        modifier = modifier,
    )
}

/** «Мои приглашения» поверх экрана: список загружается при каждом открытии (заход в композицию). */
@Composable
private fun InviteListContent(viewModel: InviteListViewModel, onClose: () -> Unit, modifier: Modifier = Modifier) {
    // Состояние списка: строки, загрузка, ошибка, вопрос об отзыве.
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) { viewModel.onAppear() }
    InviteListSheet(
        state = state,
        onRevoke = viewModel::onRevokeClick,
        onConfirmRevoke = viewModel::onRevokeConfirm,
        onDismissConfirm = viewModel::onRevokeDismiss,
        onRetry = viewModel::onRetry,
        onClose = onClose,
        modifier = modifier,
    )
}

/** «Добавить контакт» без ViewModel: состояние [state] и лямбды намерений; превьюится отдельно. */
@Composable
internal fun InviteContent(
    state: InviteUiState,
    onTabSelect: (InviteTab) -> Unit,
    onNameChange: (String) -> Unit,
    onNameConfirm: () -> Unit,
    onShare: () -> Unit,
    onOpenInvites: () -> Unit,
    onAllowNotifications: () -> Unit,
    onScanned: (String) -> Unit,
    onManualCodeChange: (String) -> Unit,
    onAddByCode: () -> Unit,
    onNameSaved: (String?) -> Unit,
    onNameSkipped: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    InlySheetScaffold(
        title = stringResource(R.string.invite_title),
        modifier = modifier,
        closeTitle = stringResource(R.string.common_action_done),
        onClose = onClose,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(InlySpacing.l)) {
            if (state.asksName) {
                InviteNameStep(name = state.name, onNameChange = onNameChange, onContinue = onNameConfirm)
            } else if (state.isLoaded) {
                InlySegmentedPicker(
                    title = stringResource(R.string.invite_title),
                    options = persistentListOf(InviteTab.MY_QR, InviteTab.SCAN),
                    selected = state.tab,
                    onSelect = onTabSelect,
                ) { tab ->
                    stringResource(if (tab == InviteTab.MY_QR) R.string.invite_tab_myQR else R.string.invite_tab_scan)
                }
                state.error?.let { InlyStatusText(text = it.resolve(), kind = InlyStatusKind.WARNING) }
                when (state.tab) {
                    InviteTab.MY_QR -> InviteMyQrView(state, onShare, onOpenInvites, onAllowNotifications)
                    InviteTab.SCAN -> InviteScanView(state, onScanned, onManualCodeChange, onAddByCode)
                }
            }
        }
    }
    state.namePrompt?.let { prompt ->
        InlyInputDialog(
            title = stringResource(R.string.contact_name_title),
            footnote = stringResource(R.string.contact_name_footnote),
            placeholder = stringResource(R.string.invite_name_prompt),
            initial = prompt.suggestion,
            confirmTitle = stringResource(R.string.contact_name_save),
            dismissTitle = stringResource(R.string.common_action_cancel),
            onConfirm = onNameSaved,
            onDismiss = onNameSkipped,
        )
    }
}

/** Камера уже разрешена. */
private fun hasCamera(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

@InlyPreviews
@Composable
private fun InviteScreenPreview() {
    InlyTheme {
        InviteScreen(viewModel = viewModel { CommunicationPreviewData.inviteViewModel() }, onClose = {})
    }
}

@InlyPreviews
@Composable
private fun InviteContentPreview() {
    InlyTheme {
        InviteContent(
            state = CommunicationPreviewData.invite,
            onTabSelect = {},
            onNameChange = {},
            onNameConfirm = {},
            onShare = {},
            onOpenInvites = {},
            onAllowNotifications = {},
            onScanned = {},
            onManualCodeChange = {},
            onAddByCode = {},
            onNameSaved = {},
            onNameSkipped = {},
            onClose = {},
        )
    }
}

@InlyPreviews
@Composable
private fun InviteAsksNamePreview() {
    InlyTheme {
        InviteContent(
            state = CommunicationPreviewData.invite.copy(asksName = true, inviteUrl = null, displayCode = null),
            onTabSelect = {},
            onNameChange = {},
            onNameConfirm = {},
            onShare = {},
            onOpenInvites = {},
            onAllowNotifications = {},
            onScanned = {},
            onManualCodeChange = {},
            onAddByCode = {},
            onNameSaved = {},
            onNameSkipped = {},
            onClose = {},
        )
    }
}
