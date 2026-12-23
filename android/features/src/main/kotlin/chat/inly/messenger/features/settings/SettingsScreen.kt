/*
 * SettingsScreen.kt
 * Inly Android · Настройки · Экран
 *
 * Что делает: экран вкладки «Настройки» в порядке iOS: профиль, звонки, сообщения и контакты (слоты из :app),
 * уведомления, оформление, подсказки (инструкция, оценка в Google Play), язык (Android 13+), блокировка, резервная
 * фраза, копия переписки, конфиденциальность и «Мои данные» с вопросом перед удалением, переносом на новый телефон и
 * переходом к «Связанным устройствам».
 * Зачем: разделы Фаз 4–6 и «Подсказки» как на iOS; разделы только Android стоят рядом со своими по смыслу;
 * системные экраны (настройки уведомлений, язык приложения) открывает экран, а не ViewModel
 * (.tech/conventions.md §2).
 * Связи: SettingsViewModel, SettingsCallbacks, разделы `views/`; переходы — лямбды AppNavHost в :app.
 */

package chat.inly.messenger.features.settings

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import chat.inly.messenger.core.R
import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.designsystem.components.content.InlyCard
import chat.inly.messenger.designsystem.components.content.InlyConfirmDialog
import chat.inly.messenger.designsystem.components.controls.InlyFormLinkRow
import chat.inly.messenger.designsystem.components.controls.InlySwitchRow
import chat.inly.messenger.designsystem.components.layout.InlyScreenScaffold
import chat.inly.messenger.designsystem.components.text.InlyHintText
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.text.resolve
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.features.settings.presentation.buttonTitle
import chat.inly.messenger.features.settings.presentation.canDelete
import chat.inly.messenger.features.settings.preview.SettingsPreviewData
import chat.inly.messenger.features.settings.views.SettingsAppearanceSection
import chat.inly.messenger.features.settings.views.SettingsHelpSection
import chat.inly.messenger.features.settings.views.SettingsLanguageSection
import chat.inly.messenger.features.settings.views.SettingsMyDataSection
import chat.inly.messenger.features.settings.views.SettingsNotificationsSection
import chat.inly.messenger.features.settings.views.SettingsPrivacySection

/** Экран Настроек. */
@Composable
public fun SettingsScreen(
    viewModel: SettingsViewModel,
    onOpenGuide: () -> Unit,
    onOpenLinkedDevices: () -> Unit,
    onOpenTransfer: () -> Unit,
    modifier: Modifier = Modifier,
    profile: @Composable () -> Unit = {},
    communication: @Composable () -> Unit = {},
    lock: @Composable () -> Unit = {},
    recovery: @Composable () -> Unit = {},
    backup: @Composable () -> Unit = {},
    onOpenSos: () -> Unit = {},
) {
    // Состояние экрана; сбор останавливается, когда экран не виден.
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // Контекст экрана: системные настройки открываются из него.
    val context = LocalContext.current
    // Экран снова виден (вернулись из настроек телефона): всё перечитывается.
    LifecycleResumeEffect(viewModel) {
        viewModel.onAppear()
        onPauseOrDispose { }
    }
    // Намерения экрана; создаются один раз на ViewModel.
    val callbacks = remember(viewModel) {
        SettingsCallbacks(
            onSimpleMode = viewModel::onSimpleMode,
            onOpenSos = onOpenSos,
            onTipsChange = viewModel::onTipsChange,
            onEnableNotifications = viewModel::onEnableNotifications,
            onOpenNotificationSettings = { openSystemScreen(context, notificationSettings(context)) },
            onOpenLanguage = { openSystemScreen(context, languageSettings(context)) },
            onDeleteData = viewModel::onDeleteData,
            onAppearanceChange = viewModel.look::setAppearance,
            onOpenGuide = onOpenGuide,
            onOpenLinkedDevices = onOpenLinkedDevices,
            onOpenTransfer = onOpenTransfer,
        )
    }
    SettingsContent(
        state = state,
        callbacks = callbacks,
        showsLanguage = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU,
        modifier = modifier,
        profile = profile,
        communication = communication,
        lock = lock,
        recovery = recovery,
        backup = backup,
    )
    if (state.confirmsDelete) {
        InlyConfirmDialog(
            title = stringResource(R.string.settings_data_deleteConfirm_title),
            message = stringResource(R.string.settings_data_deleteConfirm_message),
            confirmTitle = stringResource(R.string.common_action_delete),
            dismissTitle = stringResource(R.string.common_action_cancel),
            onConfirm = { viewModel.onDeleteAnswered(confirmed = true) },
            onDismiss = { viewModel.onDeleteAnswered(confirmed = false) },
            destructive = true,
        )
    }
}

/**
 * Содержимое экрана по состоянию [state] без ViewModel; [showsLanguage] — раздел языка (Android 13+).
 */
@Composable
internal fun SettingsContent(
    state: SettingsUiState,
    callbacks: SettingsCallbacks,
    showsLanguage: Boolean,
    modifier: Modifier = Modifier,
    profile: @Composable () -> Unit = {},
    communication: @Composable () -> Unit = {},
    lock: @Composable () -> Unit = {},
    recovery: @Composable () -> Unit = {},
    backup: @Composable () -> Unit = {},
) {
    InlyScreenScaffold(modifier = modifier) {
        InlyText(text = stringResource(R.string.common_screen_settings), style = InlyTheme.typography.screenTitle)
        InlyCard {
            InlySwitchRow(
                title = stringResource(R.string.simple_mode),
                subtitle = stringResource(R.string.simple_hint),
                checked = state.simpleMode,
                enabled = state.chatsLoaded,
                onCheckedChange = callbacks.onSimpleMode,
            )
        }
        InlyCard {
            InlyFormLinkRow(
                title = stringResource(R.string.sos_open),
                icon = InlyIcon.ERROR_TRIANGLE,
                onClick = callbacks.onOpenSos,
            )
            InlyHintText(text = stringResource(R.string.sos_openHint))
        }
        profile()
        communication()
        SettingsNotificationsSection(
            tipsEnabled = state.tipsEnabled,
            footer = state.notificationsFooter.resolve(),
            showsEnable = state.showsEnableNotifications,
            showsOpenSettings = state.showsNotificationSettings,
            onTipsChange = callbacks.onTipsChange,
            onEnable = callbacks.onEnableNotifications,
            onOpenSettings = callbacks.onOpenNotificationSettings,
        )
        SettingsAppearanceSection(appearance = state.appearance, onChange = callbacks.onAppearanceChange)
        SettingsHelpSection(onOpenGuide = callbacks.onOpenGuide)
        if (showsLanguage) SettingsLanguageSection(onOpen = callbacks.onOpenLanguage)
        lock()
        recovery()
        backup()
        SettingsPrivacySection()
        SettingsMyDataSection(
            deleteTitle = state.deleteState.buttonTitle().resolve(),
            canDelete = state.deleteState.canDelete,
            onDelete = callbacks.onDeleteData,
            onOpenDevices = callbacks.onOpenLinkedDevices,
            onOpenTransfer = callbacks.onOpenTransfer,
        )
    }
}

/** Уведомления приложения в настройках телефона. */
private fun notificationSettings(context: Context): Intent =
    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)

/** Язык приложения в настройках телефона (Android 13+). */
@SuppressLint("InlinedApi") // раздел языка показывается только на Android 13+
private fun languageSettings(context: Context): Intent =
    Intent(Settings.ACTION_APP_LOCALE_SETTINGS, Uri.fromParts("package", context.packageName, null))

/** Открывает системный экран [intent]; `false` — такого экрана нет. */
private fun openSystemScreen(context: Context, intent: Intent): Boolean = try {
    context.startActivity(intent)
    true
} catch (error: ActivityNotFoundException) {
    AppLog.note("системный экран не открылся (${error.javaClass.simpleName})")
    false
}

@InlyPreviews
@Composable
private fun SettingsScreenPreview() {
    InlyTheme {
        SettingsScreen(
            viewModel = viewModel {
                SettingsViewModel(
                    appearance = SettingsPreviewData.appearance,
                    push = SettingsPreviewData.push,
                    eraser = SettingsPreviewData.eraser,
                    chats = SettingsPreviewData.chats,
                )
            },
            onOpenGuide = {},
            onOpenLinkedDevices = {},
            onOpenTransfer = {},
        )
    }
}

@InlyPreviews
@Composable
private fun SettingsContentPreview() {
    InlyTheme {
        SettingsContent(
            state = SettingsPreviewData.notificationsDenied,
            callbacks = SettingsCallbacks(),
            showsLanguage = true,
        )
    }
}
