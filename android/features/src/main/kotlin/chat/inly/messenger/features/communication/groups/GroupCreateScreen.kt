/*
 * GroupCreateScreen.kt
 * Inly Android · Общение · Группы · Экран создания
 *
 * Что делает: два шага создания группы — выбор моих контактов переключателями и название (1–64 символа); «Далее»,
 * «Создать» и «Назад», отказ сервера текстом.
 * Зачем: C-0051 Ф3 — группа «своих» заводится за два касания; после создания сразу открывается её чат.
 * Связи: GroupCreateViewModel; кит — InlySheetScaffold, InlyCard, InlySwitchRow, InlyTextField, InlyPrimaryButton,
 * InlyHintText, InlyStatusText; открывает AppRoot (маршрут GroupCreate). Аналог на iOS — GroupCreateScreen.swift.
 */

package chat.inly.messenger.features.communication.groups

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.buttons.InlyPrimaryButton
import chat.inly.messenger.designsystem.components.content.InlyCard
import chat.inly.messenger.designsystem.components.controls.InlySwitchRow
import chat.inly.messenger.designsystem.components.controls.InlyTextField
import chat.inly.messenger.designsystem.components.layout.InlySheetScaffold
import chat.inly.messenger.designsystem.components.text.InlyHintText
import chat.inly.messenger.designsystem.components.text.InlyStatusKind
import chat.inly.messenger.designsystem.components.text.InlyStatusText
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.text.resolve
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.features.communication.preview.CommunicationPreviewData

/**
 * Создание группы: [onClose] закрывает экран (на шаге названия — возвращает к контактам), [onOpenChat] открывает чат
 * созданной группы по ключу чата.
 */
@Composable
public fun GroupCreateScreen(
    viewModel: GroupCreateViewModel,
    onClose: () -> Unit,
    onOpenChat: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Состояние создания; сбор останавливается, когда экран не виден.
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // Группа создана: открывается её чат.
    LaunchedEffect(state.chatKey) {
        // Ключ чата новой группы; `null` — группы ещё нет.
        val chatKey = state.chatKey ?: return@LaunchedEffect
        viewModel.onChatOpened()
        onOpenChat(chatKey)
    }
    LifecycleStartEffect(viewModel) {
        viewModel.onAppear()
        onStopOrDispose { }
    }
    GroupCreateContent(
        state = state,
        onToggleContact = viewModel::onToggleContact,
        onContinue = viewModel::onContinue,
        onTitleChange = viewModel::onTitleChange,
        onToggleChannel = viewModel::onToggleChannel,
        onCreate = viewModel::onCreate,
        onBack = { if (!viewModel.onBack()) onClose() },
        modifier = modifier,
    )
}

/** Создание группы без ViewModel: состояние [state] и лямбды намерений; превьюится отдельно. */
@Composable
private fun GroupCreateContent(
    state: GroupCreateUiState,
    onToggleContact: (String) -> Unit,
    onContinue: () -> Unit,
    onTitleChange: (String) -> Unit,
    onToggleChannel: (Boolean) -> Unit,
    onCreate: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Шаг названия: кнопка закрытия возвращает к выбору контактов.
    val naming = state.step == GroupCreateUiState.Step.TITLE
    // Включён «Канал» — шаг названия называется «Название канала» (C-0074), как на iOS.
    val nameRes = if (state.isChannel) R.string.channels_create_name else R.string.groups_create_name
    InlySheetScaffold(
        title = stringResource(if (naming) nameRes else R.string.groups_create_title),
        closeTitle = stringResource(if (naming) R.string.groups_action_back else R.string.common_action_cancel),
        onClose = onBack,
        modifier = modifier,
    ) {
        state.error?.let { error -> InlyStatusText(text = error.resolve(), kind = InlyStatusKind.WARNING) }
        if (naming) {
            NameStep(
                state = state,
                onTitleChange = onTitleChange,
                onToggleChannel = onToggleChannel,
                onCreate = onCreate,
            )
        } else {
            MembersStep(state = state, onToggleContact = onToggleContact, onContinue = onContinue)
        }
    }
}

/** Шаг выбора контактов: переключатель на каждого моего контакта и «Далее». */
@Composable
private fun MembersStep(
    state: GroupCreateUiState,
    onToggleContact: (String) -> Unit,
    onContinue: () -> Unit,
) {
    if (state.contacts.isEmpty()) {
        InlyHintText(text = stringResource(R.string.groups_create_empty))
    } else {
        InlyHintText(text = stringResource(R.string.groups_create_choose))
        InlyCard {
            state.contacts.forEach { choice ->
                InlySwitchRow(
                    title = choice.title.resolve(),
                    checked = choice.selected,
                    onCheckedChange = { onToggleContact(choice.id) },
                )
            }
        }
    }
    InlyPrimaryButton(
        title = stringResource(R.string.common_action_next),
        onClick = onContinue,
        enabled = state.canContinue,
    )
}

/** Шаг названия: поле ввода, подсказка о пределах и «Создать». */
@Composable
private fun NameStep(
    state: GroupCreateUiState,
    onTitleChange: (String) -> Unit,
    onToggleChannel: (Boolean) -> Unit,
    onCreate: () -> Unit,
) {
    if (state.canChooseChannel) {
        InlySwitchRow(
            title = stringResource(R.string.channels_create_toggle),
            checked = state.isChannel,
            onCheckedChange = onToggleChannel,
        )
    }
    InlyTextField(
        value = state.title,
        onValueChange = onTitleChange,
        placeholder = stringResource(
            if (state.isChannel) R.string.channels_create_name else R.string.groups_create_name,
        ),
    )
    InlyHintText(text = stringResource(R.string.groups_create_nameHint))
    InlyPrimaryButton(
        title = stringResource(R.string.groups_action_create),
        onClick = onCreate,
        enabled = state.canCreate,
    )
}

@InlyPreviews
@Composable
private fun GroupCreateScreenPreview() {
    InlyTheme {
        GroupCreateScreen(
            viewModel = viewModel { CommunicationPreviewData.groupCreateViewModel() },
            onClose = {},
            onOpenChat = {},
        )
    }
}

@InlyPreviews
@Composable
private fun GroupCreateNamePreview() {
    InlyTheme {
        GroupCreateContent(
            state = GroupCreateUiState(step = GroupCreateUiState.Step.TITLE, title = "Family"),
            onToggleContact = {},
            onContinue = {},
            onTitleChange = {},
            onToggleChannel = {},
            onCreate = {},
            onBack = {},
        )
    }
}
