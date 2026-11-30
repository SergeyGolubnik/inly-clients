/*
 * LinkedDevicesScreen.kt
 * Inly Android · Настройки · Связанные устройства · Экран
 *
 * Что делает: экран «Связанные устройства»: телефон учётной записи и привязанные устройства с датой привязки и
 * активностью, «Отвязать» с вопросом, «Привязать устройство» (сканер QR в этом же экране) и подсказка, что навести
 * камеру на QR на компьютере. Камеру просит в момент нужды; отказ — объяснение и «Открыть настройки».
 * Зачем: телефон — единственное главное устройство (C-0040, ADR-055), десктоп привязывается к нему кодом QR, и
 * отвязать его человек может здесь же.
 * Связи: LinkedDevicesViewModel; кит — InlySheetScaffold, InlyCard, InlyDestructiveFormRow, InlyPrimaryButton,
 * InlyStatusText, InlyConfirmDialog; сканер — LinkQrScanner. Открывает ContactSheetsFactory.
 */

package chat.inly.messenger.features.settings.devices

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.buttons.InlyButtonSize
import chat.inly.messenger.designsystem.components.buttons.InlyPrimaryButton
import chat.inly.messenger.designsystem.components.buttons.InlySecondaryButton
import chat.inly.messenger.designsystem.components.content.InlyCard
import chat.inly.messenger.designsystem.components.content.InlyConfirmDialog
import chat.inly.messenger.designsystem.components.content.InlyIconImage
import chat.inly.messenger.designsystem.components.controls.InlyDestructiveFormRow
import chat.inly.messenger.designsystem.components.layout.InlySheetScaffold
import chat.inly.messenger.designsystem.components.text.InlyHintKind
import chat.inly.messenger.designsystem.components.text.InlyHintText
import chat.inly.messenger.designsystem.components.text.InlyStatusKind
import chat.inly.messenger.designsystem.components.text.InlyStatusText
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.text.resolve
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.services.devices.LinkedDevice
import kotlinx.collections.immutable.persistentListOf
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** Экран «Связанные устройства»; [onBack] закрывает его. */
@Composable
public fun LinkedDevicesScreen(viewModel: LinkedDevicesViewModel, onBack: () -> Unit, modifier: Modifier = Modifier) {
    // Состояние экрана и контекст для камеры и системных настроек.
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // Камера запрещена: вместо окна сканера объяснение и «Открыть настройки».
    var cameraDenied by rememberSaveable { mutableStateOf(false) }
    // Системный запрос камеры: ответ остаётся на экране — сервису он не нужен.
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        cameraDenied = !granted
    }
    LaunchedEffect(viewModel) { viewModel.onAppear() }
    // Сканер открылся: камера проверяется и, если разрешения нет, запрашивается один раз.
    LaunchedEffect(state.isScanning) {
        if (!state.isScanning) {
            cameraDenied = false
            return@LaunchedEffect
        }
        if (hasCamera(context)) cameraDenied = false else camera.launch(Manifest.permission.CAMERA)
    }
    // «Назад» в сканере возвращает к списку, не закрывая экран.
    BackHandler(enabled = state.isScanning) { viewModel.onCancelScan() }
    LinkedDevicesContent(
        state = state,
        showsCameraDenied = cameraDenied,
        onScanned = viewModel::onScanned,
        onStartScan = viewModel::onStartScan,
        onAskUnlink = viewModel::onAskUnlink,
        onOpenSettings = { openAppSettings(context) },
        onClose = { if (state.isScanning) viewModel.onCancelScan() else onBack() },
        modifier = modifier,
    )
    state.unlinkTarget?.let { device ->
        InlyConfirmDialog(
            title = stringResource(R.string.linked_devices_unlinkConfirmTitle, deviceTitle(device)),
            message = stringResource(R.string.linked_devices_unlinkConfirm),
            confirmTitle = stringResource(R.string.linked_devices_unlink),
            dismissTitle = stringResource(R.string.common_action_cancel),
            onConfirm = { viewModel.onUnlinkAnswered(confirmed = true) },
            onDismiss = { viewModel.onUnlinkAnswered(confirmed = false) },
            destructive = true,
        )
    }
}

/**
 * Экран без ViewModel: состояние [state], [showsCameraDenied] — камера запрещена, [onScanned] — код из кадра,
 * [onClose] закрывает экран или сканер. Превьюится отдельно.
 */
@Composable
internal fun LinkedDevicesContent(
    state: LinkedDevicesUiState,
    showsCameraDenied: Boolean,
    onScanned: (String) -> Unit,
    onStartScan: () -> Unit,
    onAskUnlink: (LinkedDevice) -> Unit,
    onOpenSettings: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    InlySheetScaffold(
        title = stringResource(R.string.linked_devices_title),
        modifier = modifier,
        closeTitle = stringResource(R.string.common_action_done),
        onClose = onClose,
    ) {
        state.error?.let { error -> InlyStatusText(text = error.resolve(), kind = InlyStatusKind.WARNING) }
        if (state.isScanning) {
            ScanSection(showsCameraDenied = showsCameraDenied, onScanned = onScanned, onOpenSettings = onOpenSettings)
        } else {
            DevicesSection(state = state, onStartScan = onStartScan, onAskUnlink = onAskUnlink)
        }
    }
}

/** Список устройств и «Привязать устройство». */
@Composable
private fun DevicesSection(
    state: LinkedDevicesUiState,
    onStartScan: () -> Unit,
    onAskUnlink: (LinkedDevice) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(InlySpacing.s)) {
        state.devices.forEach { device -> DeviceCard(device = device, onAskUnlink = onAskUnlink) }
        InlyPrimaryButton(
            title = stringResource(R.string.linked_devices_link),
            onClick = onStartScan,
            modifier = Modifier.fillMaxWidth(),
            icon = InlyIcon.QR_SCAN,
            size = InlyButtonSize.WIDE,
            enabled = state.canLink,
        )
        InlyHintText(text = stringResource(R.string.linked_devices_footer))
    }
}

/** Устройство [device]: имя, когда привязано и когда было в сети; привязанное можно отвязать. */
@Composable
private fun DeviceCard(device: LinkedDevice, onAskUnlink: (LinkedDevice) -> Unit) {
    InlyCard(spacing = InlySpacing.s) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(InlySpacing.m),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            InlyIconImage(
                icon = if (device.platform == PLATFORM_DESKTOP) InlyIcon.LINK else InlyIcon.PHONE,
                contentDescription = null,
                tint = InlyTheme.colors.accent,
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(InlySpacing.xxs)) {
                InlyText(text = deviceTitle(device), style = InlyTheme.typography.headline)
                device.linkedAt?.let { at ->
                    InlyHintText(
                        text = stringResource(R.string.linked_devices_linkedAt, dateText(at)),
                        kind = InlyHintKind.META,
                    )
                }
                if (device.lastSeenAt > 0) {
                    InlyHintText(
                        text = stringResource(R.string.linked_devices_lastSeen, dateText(device.lastSeenAt)),
                        kind = InlyHintKind.META,
                    )
                }
            }
        }
        if (!device.primary) {
            InlyDestructiveFormRow(
                title = stringResource(R.string.linked_devices_unlink),
                icon = InlyIcon.DELETE,
                onClick = { onAskUnlink(device) },
            )
        }
    }
}

/** Сканер QR привязки, камера запрещена — объяснение и «Открыть настройки». */
@Composable
private fun ScanSection(showsCameraDenied: Boolean, onScanned: (String) -> Unit, onOpenSettings: () -> Unit) {
    if (showsCameraDenied) {
        InlyCard {
            InlyHintText(text = stringResource(R.string.linked_devices_cameraDenied))
            InlySecondaryButton(title = stringResource(R.string.linked_devices_openSettings), onClick = onOpenSettings)
        }
    } else {
        LinkQrScanner(onCode = onScanned)
    }
    InlyHintText(text = stringResource(R.string.linked_devices_scanHint))
}

/** Имя устройства на языке телефона: «Этот телефон», имя от человека или название платформы. */
@Composable
private fun deviceTitle(device: LinkedDevice): String {
    // Имя, которое дал человек или сервер.
    val name = device.name.orEmpty().trim()
    return when {
        device.current -> stringResource(R.string.linked_devices_thisPhone)
        name.isNotEmpty() -> name
        device.platform == PLATFORM_DESKTOP -> stringResource(R.string.linked_devices_computer)
        device.platform == PLATFORM_IOS -> stringResource(R.string.linked_devices_platformIos)
        else -> stringResource(R.string.linked_devices_platformAndroid)
    }
}

/** Дата на языке телефона; [seconds] — unix-секунды. */
private fun dateText(seconds: Long): String = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
    .withLocale(Locale.getDefault())
    .withZone(ZoneId.systemDefault())
    .format(Instant.ofEpochSecond(seconds))

/** Камера уже разрешена. */
private fun hasCamera(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

/** Настройки приложения в настройках телефона: там разрешение камеры включается руками. */
private fun openAppSettings(context: Context) {
    context.startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
    )
}

/** Платформа привязанного компьютера в ответе сервера. */
private const val PLATFORM_DESKTOP = "desktop"

/** Платформа привязанного iPhone в ответе сервера. */
private const val PLATFORM_IOS = "ios"

/** Платформа телефона учётной записи в ответе сервера. */
private const val PLATFORM_ANDROID = "android"

/** Состояния экрана для превью: сервера и камеры нет. */
private object LinkedDevicesPreviewData {
    /** Телефон учётной записи: этот. */
    private val phone = LinkedDevice(
        id = "d1",
        role = "primary",
        platform = PLATFORM_ANDROID,
        name = null,
        linkedAt = 1_760_000_000L,
        lastSeenAt = 1_796_000_000L,
        current = true,
    )

    /** Привязанный компьютер. */
    private val computer = LinkedDevice(
        id = "d2",
        role = "linked",
        platform = PLATFORM_DESKTOP,
        name = null,
        linkedAt = 1_790_000_000L,
        lastSeenAt = 1_796_000_000L,
        current = false,
    )

    /** Экран со списком и вопроса об отвязке нет. */
    val previewState = LinkedDevicesUiState(devices = persistentListOf(phone, computer))
}

@InlyPreviews
@Composable
private fun LinkedDevicesContentPreview() {
    InlyTheme {
        LinkedDevicesContent(
            state = LinkedDevicesPreviewData.previewState,
            showsCameraDenied = false,
            onScanned = {},
            onStartScan = {},
            onAskUnlink = {},
            onOpenSettings = {},
            onClose = {},
        )
    }
}

@InlyPreviews
@Composable
private fun LinkedDevicesUnlinkPreview() {
    InlyTheme {
        LinkedDevicesContent(
            state = LinkedDevicesPreviewData.previewState.copy(
                unlinkTarget = LinkedDevicesPreviewData.previewState.devices.last(),
            ),
            showsCameraDenied = false,
            onScanned = {},
            onStartScan = {},
            onAskUnlink = {},
            onOpenSettings = {},
            onClose = {},
        )
    }
}

@InlyPreviews
@Composable
private fun LinkedDevicesScanPreview() {
    InlyTheme {
        LinkedDevicesContent(
            state = LinkedDevicesUiState(
                devices = LinkedDevicesPreviewData.previewState.devices,
                isScanning = true,
            ),
            showsCameraDenied = false,
            onScanned = {},
            onStartScan = {},
            onAskUnlink = {},
            onOpenSettings = {},
            onClose = {},
        )
    }
}

@InlyPreviews
@Composable
private fun LinkedDevicesCameraDeniedPreview() {
    InlyTheme {
        LinkedDevicesContent(
            state = LinkedDevicesUiState(
                devices = LinkedDevicesPreviewData.previewState.devices,
                isScanning = true,
            ),
            showsCameraDenied = true,
            onScanned = {},
            onStartScan = {},
            onAskUnlink = {},
            onOpenSettings = {},
            onClose = {},
        )
    }
}
