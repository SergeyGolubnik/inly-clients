/*
 * AppRoot.kt
 * Inly Android · App · Корень интерфейса
 *
 * Что делает: корень интерфейса — первый слой (онбординг при первом запуске или вкладки) и лист согласия на
 * уведомления поверх него; показывает системный запрос разрешения на уведомления (Android 13+), переходит на вкладку
 * по касанию пуша и даёт поводы для окна оценки.
 * Зачем: только композиция; что показать, решает RootViewModel. Пока открыт лист уведомлений, слой под ним не
 * получает нажатий и скрыт от TalkBack. Системный запрос живёт здесь, а не в листе: после «Разрешить» лист уже
 * закрыт, а ответ системы должен дойти до сервиса пушей.
 * Связи: MainActivity, RootViewModel, OnboardingScreen, PushConsentScreen, MainTabScaffold. Аналог на iOS —
 * AppRootView.swift и AppModalsModifier.
 */

package chat.inly.messenger.app.root

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import chat.inly.messenger.app.messages.CallOpenViewModel
import chat.inly.messenger.app.messages.ChatOpenViewModel
import chat.inly.messenger.app.navigation.ContactSheets
import chat.inly.messenger.app.navigation.SettingsNavigation
import chat.inly.messenger.app.share.ShareRequestsViewModel
import chat.inly.messenger.designsystem.components.layout.inlyBackdrop
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.features.backup.BackupSettingsSection
import chat.inly.messenger.features.backup.BackupSettingsViewModel
import chat.inly.messenger.features.communication.chats.ChatsScreen
import chat.inly.messenger.features.communication.chats.ChatsSos
import chat.inly.messenger.features.communication.chats.ChatsViewModel
import chat.inly.messenger.features.communication.profile.ProfileSection
import chat.inly.messenger.features.communication.profile.ProfileViewModel
import chat.inly.messenger.features.communication.settings.SettingsCommunicationSection
import chat.inly.messenger.features.communication.settings.SettingsCommunicationViewModel
import chat.inly.messenger.features.communication.sos.SosSettingsBlock
import chat.inly.messenger.features.communication.sos.SosViewModel
import chat.inly.messenger.features.lock.AppLockSettingsSection
import chat.inly.messenger.features.lock.AppLockSettingsViewModel
import chat.inly.messenger.features.onboarding.OnboardingScreen
import chat.inly.messenger.features.onboarding.OnboardingViewModel
import chat.inly.messenger.features.pushconsent.PushConsentScreen
import chat.inly.messenger.features.pushconsent.PushConsentViewModel
import chat.inly.messenger.features.recovery.RecoveryRestoreScreen
import chat.inly.messenger.features.recovery.RecoveryRestoreViewModel
import chat.inly.messenger.features.recovery.RecoverySettingsSection
import chat.inly.messenger.features.recovery.RecoverySettingsViewModel
import chat.inly.messenger.features.settings.SettingsScreen
import chat.inly.messenger.features.settings.SettingsViewModel
import chat.inly.messenger.features.transfer.TransferReceiveScreen
import chat.inly.messenger.features.transfer.TransferReceiveViewModel

/** Корень интерфейса. `factory` создаёт ViewModel из контейнера приложения. */
@Composable
internal fun AppRoot(factory: ViewModelProvider.Factory, modifier: Modifier = Modifier) {
    // ViewModel корня живёт столько же, сколько Activity; состояние собирается, пока экран виден.
    val viewModel: RootViewModel = viewModel(factory = factory)
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    RootEffects(state = state, viewModel = viewModel)
    AppRootContent(
        state = state,
        modifier = modifier,
        onTabRequestHandled = viewModel::onPushLinkHandled,
        onInviteCodeHandled = viewModel::onInviteCodeHandled,
        requestsShare = hasShare(factory),
        requestedChat = requestedChat(factory),
        onChatHandled = viewModel<ChatOpenViewModel>(factory = factory)::onHandled,
        requestedCall = viewModel<CallOpenViewModel>(factory = factory).requested.collectAsStateWithLifecycle().value,
        onCallHandled = viewModel<CallOpenViewModel>(factory = factory)::onHandled,
        onboarding = onboardingSlot(factory),
        pushConsent = { PushConsentScreen(viewModel = viewModel<PushConsentViewModel>(factory = factory)) },
        chats = { openInvite, openContact, callByLink, openMessage, openNewGroup, openSos ->
            // Кнопка SOS видна, если выбран получатель и её не убрали в Настройках, или пока SOS идёт.
            val sos = viewModel<SosViewModel>(factory = factory).uiState.collectAsStateWithLifecycle().value
            ChatsScreen(
                viewModel = viewModel<ChatsViewModel>(factory = factory),
                onAddContact = openInvite,
                onOpenContact = openContact,
                onCallByLink = callByLink,
                onOpenMessage = openMessage,
                onNewGroup = openNewGroup,
                sos = if (sos.isReady) {
                    ChatsSos(sos.isActive, openSos)
                } else {
                    null
                },
            )
        },
        settings = settingsSlot(factory),
        guide = { onDone ->
            // Своя ViewModel на каждый показ: запись навигации новая, инструкция начинается с первой страницы.
            OnboardingScreen(viewModel = viewModel<OnboardingViewModel>(factory = factory), onDone = onDone)
        },
        sheets = contactSheets(factory),
        ongoingCall = viewModel<OngoingCallViewModel>(factory = factory).call.collectAsStateWithLifecycle().value,
    )
}

/** Экран Настроек со ссылками на соседние экраны и разделом «Профиль» (блок D). */
private fun settingsSlot(factory: ViewModelProvider.Factory): @Composable (SettingsNavigation) -> Unit =
    { navigation ->
        SettingsScreen(
            viewModel = viewModel<SettingsViewModel>(factory = factory),
            onOpenGuide = navigation.openGuide,
            onOpenLinkedDevices = navigation.openLinkedDevices,
            onOpenTransfer = navigation.openTransfer,
            sos = { SosSettingsBlock(viewModel<SosViewModel>(factory = factory), onOpen = navigation.openSos) },
            profile = { ProfileSection(viewModel = viewModel<ProfileViewModel>(factory = factory)) },
            communication = {
                SettingsCommunicationSection(
                    viewModel = viewModel<SettingsCommunicationViewModel>(factory = factory),
                    onOpenPrivacy = navigation.openPrivacy,
                    onOpenStorage = navigation.openStorage,
                    onOpenBlocked = navigation.openBlocked,
                )
            },
            // Блокировка кодом (C-0047).
            lock = { AppLockSettingsSection(viewModel = viewModel<AppLockSettingsViewModel>(factory = factory)) },
            // Резервная фраза (C-0050).
            recovery = { RecoverySettingsSection(viewModel = viewModel<RecoverySettingsViewModel>(factory = factory)) },
            // Копия переписки (C-0065).
            backup = { BackupSettingsSection(viewModel = viewModel<BackupSettingsViewModel>(factory = factory)) },
        )
    }

/**
 * Онбординг первого запуска: восстановление учётной записи по резервной фразе (C-0050, ADR-069) и перенос с другого
 * телефона по QR (C-0065, ADR-070). Оба экрана открываются вместо онбординга; итог завершает его как кнопка «Начать».
 */
private fun onboardingSlot(factory: ViewModelProvider.Factory): @Composable () -> Unit = {
    // ViewModel онбординга: его же завершает восстановление, как кнопка «Начать» на последней странице.
    val onboarding = viewModel<OnboardingViewModel>(factory = factory)
    // Открыт экран восстановления поверх онбординга.
    var restoring by rememberSaveable { mutableStateOf(false) }
    // Открыт экран переноса с другого телефона поверх онбординга.
    var transferring by rememberSaveable { mutableStateOf(false) }
    // «Начать заново»: найденный аккаунт больше не предлагается, остаются фраза и перенос.
    var declined by rememberSaveable { mutableStateOf(false) }
    val restore = viewModel<RecoveryRestoreViewModel>(factory = factory)
    // Аккаунт нашёлся сам: он предлагается раньше страниц знакомства (C-0125, ADR-114).
    val returning = !declined && !restoring && !transferring &&
        restore.uiState.collectAsStateWithLifecycle().value.found.isNotEmpty()
    Box(modifier = Modifier.fillMaxSize()) {
        // Под открытым экраном онбординга нет: «Далее» на клавиатуре уходило бы на его кнопки (ERR-0394).
        if (returning) {
            RecoveryRestoreScreen(
                viewModel = restore,
                onCancel = { declined = true },
                onDone = { onboarding.onSkipClick(offersRestore = false) },
                automatic = true,
            )
        }
        if (!returning && !restoring && !transferring) {
            OnboardingScreen(
                viewModel = onboarding,
                onRestore = { restoring = true },
                onTransfer = { transferring = true },
            )
        }
        if (restoring) {
            RecoveryRestoreScreen(
                viewModel = restore,
                onCancel = { restoring = false },
                onDone = {
                    restoring = false
                    onboarding.onNextClick()
                },
            )
        }
        if (transferring) {
            TransferReceiveScreen(
                viewModel = viewModel<TransferReceiveViewModel>(factory = factory),
                onCancel = { transferring = false },
                onDone = {
                    transferring = false
                    onboarding.onNextClick()
                },
            )
        }
    }
}

/** Есть содержимое от «Поделиться»: корень открывает выбор получателя. */
@Composable
private fun hasShare(factory: ViewModelProvider.Factory): Boolean =
    viewModel<ShareRequestsViewModel>(factory = factory).hasShare.collectAsStateWithLifecycle().value

/** Чат, который просит открыть касание уведомления сообщения; `null` — просьбы нет. */
@Composable
private fun requestedChat(factory: ViewModelProvider.Factory): String? =
    viewModel<ChatOpenViewModel>(factory = factory).requested.collectAsStateWithLifecycle().value

/**
 * Реакции корня на состояние: закрытие онбординга (лист уведомлений) и системный запрос разрешения на уведомления.
 */
@Composable
private fun RootEffects(state: RootUiState, viewModel: RootViewModel) {
    // Экран появился или вернулся на передний план: пуши и лист уведомлений.
    LifecycleStartEffect(viewModel) {
        viewModel.onAppear()
        onStopOrDispose { }
    }
    // Первый слой прошлого кадра: переход «онбординг → вкладки» — это закрытие онбординга.
    var previousGate by remember { mutableStateOf(state.gate) }
    LaunchedEffect(state.gate) {
        if (previousGate == RootGate.ONBOARDING && state.gate == RootGate.MAIN) viewModel.onOnboardingClosed()
        previousGate = state.gate
    }
    // Системный запрос разрешения на уведомления; ответ — в сервис пушей.
    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        viewModel.onNotificationPermission(granted)
    }
    LaunchedEffect(state.requestsNotificationPermission) {
        if (!state.requestsNotificationPermission) return@LaunchedEffect
        viewModel.onNotificationRequestHandled()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

/**
 * Содержимое корня без логики: первый слой по `state.gate` и лист уведомлений поверх. Экраны фич приходят слотами
 * `onboarding`, `pushConsent`, `chats`, `settings` и `guide`, поэтому содержимое превьюится без ViewModel; переход по
 * касанию пуша гасит `onTabRequestHandled`.
 */
@Composable
internal fun AppRootContent(
    state: RootUiState,
    modifier: Modifier = Modifier,
    onTabRequestHandled: () -> Unit = {},
    onInviteCodeHandled: () -> Unit = {},
    requestsShare: Boolean = false,
    requestedChat: String? = null,
    onChatHandled: () -> Unit = {},
    requestedCall: String? = null,
    onCallHandled: () -> Unit = {},
    onboarding: @Composable () -> Unit = {},
    pushConsent: @Composable () -> Unit = {},
    chats: @Composable (
        openInvite: () -> Unit,
        openContact: (String) -> Unit,
        callByLink: () -> Unit,
        openMessage: (contactId: String, messageId: String) -> Unit,
        openNewGroup: () -> Unit,
        openSos: () -> Unit,
    ) -> Unit = { _, _, _, _, _, _ -> },
    settings: @Composable (navigation: SettingsNavigation) -> Unit = {},
    guide: @Composable (onDone: () -> Unit) -> Unit = {},
    sheets: ContactSheets = ContactSheets(),
    ongoingCall: OngoingCall? = null,
) {
    // Лист уведомлений — только над вкладками.
    val showsPushConsent = state.isPushConsentPresented && state.gate == RootGate.MAIN
    // Что-то открыто поверх первого слоя.
    val covered = showsPushConsent
    Box(
        modifier = modifier
            .fillMaxSize()
            .inlyBackdrop(),
    ) {
        // Первый слой; под листом уведомлений он скрыт от TalkBack.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (covered) Modifier.clearAndSetSemantics { } else Modifier),
        ) {
            when (state.gate) {
                RootGate.LOADING -> Unit
                RootGate.ONBOARDING -> onboarding()
                RootGate.MAIN -> MainTabScaffold(
                    requestedLink = state.pushLink,
                    requestedInviteCode = state.inviteCode,
                    requestsShare = requestsShare,
                    requestedChat = requestedChat,
                    onChatHandled = onChatHandled,
                    requestedCall = requestedCall,
                    onCallHandled = onCallHandled,
                    onTabRequestHandled = onTabRequestHandled,
                    onInviteCodeHandled = onInviteCodeHandled,
                    chats = chats,
                    settings = settings,
                    guide = guide,
                    sheets = sheets,
                    ongoingCall = ongoingCall,
                )
            }
        }
        if (showsPushConsent) Overlay(content = pushConsent)
    }
}

/** Слой поверх корня: забирает все нажатия, слой под ним их не получает. */
@Composable
private fun Overlay(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) { },
    ) {
        content()
    }
}

@InlyPreviews
@Composable
private fun AppRootContentPreview() {
    InlyTheme {
        AppRootContent(state = RootUiState(gate = RootGate.MAIN))
    }
}
