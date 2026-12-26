/*
 * GroupInfoScreen.kt
 * Inly Android · Общение · Группы · Экран «Инфо о группе»
 *
 * Что делает: показывает группу: название и число участников, «Без звука», действия владельца и админа
 * (переименование, добавление участников, ссылка и её отзыв, вступление с одобрением, таймер исчезающих сообщений —
 * C-0068), заявки, жалобы, участников с меню ролей, «Выйти из группы» и «Удалить группу» с вопросами.
 * Зачем: C-0051 Ф3 (ADR-071) — управление группой из одного экрана, как карточка контакта; действия по ролям берутся
 * из таблицы «Права» `protocol/groups.md` и уже посчитаны ViewModel (ERR-0216 iOS — строки не меньше 48 dp).
 * Связи: GroupInfoViewModel; кит — InlySheetScaffold, InlyCard, InlyContactRow, InlySwitchRow, InlyFormLinkRow,
 * InlyDestructiveFormRow, InlyDropdownMenu, InlyConfirmDialog, InlyInputDialog, InlyQuietButton; системный лист —
 * presentation/ShareLink.kt. Аналог на iOS — GroupInfoScreen.swift.
 */

package chat.inly.messenger.features.communication.groups

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.buttons.InlyPrimaryButton
import chat.inly.messenger.designsystem.components.buttons.InlyQuietButton
import chat.inly.messenger.designsystem.components.content.InlyCard
import chat.inly.messenger.designsystem.components.content.InlyConfirmDialog
import chat.inly.messenger.designsystem.components.content.InlyContactRow
import chat.inly.messenger.designsystem.components.content.InlyInputDialog
import chat.inly.messenger.designsystem.components.controls.InlyDestructiveFormRow
import chat.inly.messenger.designsystem.components.controls.InlyDropdownMenu
import chat.inly.messenger.designsystem.components.controls.InlyFormLinkRow
import chat.inly.messenger.designsystem.components.controls.InlyMenuItem
import chat.inly.messenger.designsystem.components.controls.InlySwitchRow
import chat.inly.messenger.designsystem.components.layout.InlySheetScaffold
import chat.inly.messenger.designsystem.components.text.InlyHintText
import chat.inly.messenger.designsystem.components.text.InlyStatusKind
import chat.inly.messenger.designsystem.components.text.InlyStatusText
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.text.resolve
import chat.inly.messenger.designsystem.theme.InlyReadingWindow
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.features.communication.chat.presentation.DisappearLabels
import chat.inly.messenger.features.communication.chat.views.ChatDisappearSheet
import chat.inly.messenger.features.communication.presentation.shareLinkText
import chat.inly.messenger.features.communication.preview.CommunicationPreviewData
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList

/**
 * «Инфо о группе»: [onBack] закрывает экран — и по «Назад», и после выхода, удаления группы или удаления меня.
 */
@Composable
public fun GroupInfoScreen(
    viewModel: GroupInfoViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Состояние группы; сбор останавливается, когда экран не виден.
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // Я вышел, группу стёрли или меня удалили: экран закрывается.
    LaunchedEffect(state.isFinished) { if (state.isFinished) onBack() }
    LifecycleStartEffect(viewModel) {
        viewModel.onAppear()
        onStopOrDispose { viewModel.onDisappear() }
    }
    // Системный выбор приложений для ссылки группы.
    val context = LocalContext.current
    LaunchedEffect(state.shareUrl) {
        // Свежая ссылка группы; `null` — здесь ссылку не создавали (серверную не навязываем «Поделиться»).
        val url = state.shareUrl ?: return@LaunchedEffect
        shareLinkText(context, url)
    }
    GroupInfoContent(state = state, viewModel = viewModel, onBack = onBack, modifier = modifier)
}

/** «Инфо о группе» без ViewModel: состояние [state] и намерения экрана; превьюится отдельно. */
@Composable
private fun GroupInfoContent(
    state: GroupInfoUiState,
    viewModel: GroupInfoViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    InlySheetScaffold(
        title = stringResource(if (state.isChannel) R.string.channels_info_title else R.string.groups_info_title),
        closeTitle = stringResource(R.string.groups_action_back),
        onClose = onBack,
        modifier = modifier,
    ) {
        GroupHeader(state = state)
        if (state.isChannel) InlyHintText(text = stringResource(R.string.channels_key_note))
        state.error?.let { error -> InlyStatusText(text = error.resolve(), kind = InlyStatusKind.WARNING) }
        InlySwitchRow(
            title = stringResource(R.string.groups_info_mute),
            checked = state.isMuted,
            onCheckedChange = viewModel::onToggleMute,
        )
        if (state.canManage) ManageActions(state = state, viewModel = viewModel)
        if (state.requests.isNotEmpty()) RequestsSection(requests = state.requests, onDecide = viewModel::onDecide)
        if (state.reports.isNotEmpty()) ReportsSection(reports = state.reports, onResolve = viewModel::onResolve)
        MembersSection(members = state.members, isChannel = state.isChannel, viewModel = viewModel)
        GroupFooter(state = state, viewModel = viewModel)
    }
    GroupInfoDialogs(state = state, viewModel = viewModel)
    if (state.disappearSheet) {
        ChatDisappearSheet(
            current = state.disappearS,
            onPick = viewModel::onDisappearPick,
            onDismiss = viewModel::onDisappearDismiss,
        )
    }
}

/** Шапка: название и число участников формой множественного числа. */
@Composable
private fun GroupHeader(state: GroupInfoUiState) {
    Column(verticalArrangement = Arrangement.spacedBy(InlySpacing.xs)) {
        InlyText(text = state.title, style = InlyTheme.typography.screenTitle)
        InlyHintText(text = state.countText.resolve())
    }
}

/** Действия владельца и админа: название, состав, ссылка, вступление с одобрением. */
@Composable
private fun ManageActions(state: GroupInfoUiState, viewModel: GroupInfoViewModel) {
    InlyFormLinkRow(
        title = stringResource(R.string.groups_action_rename),
        icon = InlyIcon.RENAME,
        onClick = viewModel::onRename,
    )
    InlyFormLinkRow(
        title = stringResource(
            if (state.isChannel) R.string.channels_action_addSubscribers else R.string.groups_action_addMembers,
        ),
        icon = InlyIcon.ADD_CONTACT,
        onClick = viewModel::onAddMembersOpen,
    )
    InlyFormLinkRow(
        title = stringResource(if (state.isChannel) R.string.channels_action_invite else R.string.groups_action_invite),
        icon = InlyIcon.LINK,
        onClick = viewModel::onInvite,
    )
    if (state.inviteUrl != null) {
        InlyFormLinkRow(
            title = stringResource(R.string.groups_action_revokeInvite),
            icon = InlyIcon.REMOVE_ITEM,
            onClick = viewModel::onRevokeInvite,
        )
    }
    InlySwitchRow(
        title = stringResource(R.string.groups_info_joinApproval),
        checked = state.joinApproval,
        onCheckedChange = viewModel::onToggleJoinApproval,
    )
    if (!state.isChannel) {
        InlyFormLinkRow(
            title = disappearTitle(state.disappearS),
            icon = InlyIcon.RETENTION,
            onClick = viewModel::onDisappearOpen,
        )
    }
}

/** Подпись строки: «Исчезающие сообщения · 7 дней» — текущий срок группы (C-0068). */
@Composable
private fun disappearTitle(seconds: Int): String =
    stringResource(R.string.chat_disappear_title) + TITLE_SEPARATOR + DisappearLabels.label(seconds).resolve()

/** Заявки на вступление: имя и «Принять» / «Отклонить». */
@Composable
private fun RequestsSection(requests: ImmutableList<GroupInfoUiState.Request>, onDecide: (String, Boolean) -> Unit) {
    InlyText(text = stringResource(R.string.groups_info_requests), style = InlyTheme.typography.headline)
    // Подписи кнопок заявки на текущем языке.
    val approve = stringResource(R.string.groups_request_approve)
    val decline = stringResource(R.string.groups_request_decline)
    requests.forEach { request ->
        InlyCard {
            InlyText(text = request.title.resolve())
            Row(horizontalArrangement = Arrangement.spacedBy(InlySpacing.s)) {
                InlyQuietButton(title = approve, onClick = { onDecide(request.id, true) })
                InlyQuietButton(title = decline, onClick = { onDecide(request.id, false) })
            }
        }
    }
}

/** Жалобы: копия текста, причина и «Удалить сообщение» / «Удалить участника» / «Отклонить». */
@Composable
private fun ReportsSection(reports: ImmutableList<GroupInfoUiState.Report>, onResolve: (String, String) -> Unit) {
    InlyText(text = stringResource(R.string.groups_info_reports), style = InlyTheme.typography.headline)
    // Подписи кнопок разбора жалобы на текущем языке.
    val deleteMessage = stringResource(R.string.groups_report_delete)
    val removeMember = stringResource(R.string.groups_report_remove)
    val dismiss = stringResource(R.string.groups_report_dismiss)
    reports.forEach { report ->
        InlyCard {
            InlyText(text = report.text.resolve())
            InlyHintText(text = report.reason.resolve())
            InlyQuietButton(title = deleteMessage, onClick = { onResolve(report.id, ACTION_DELETE) })
            InlyQuietButton(title = removeMember, onClick = { onResolve(report.id, ACTION_REMOVE) })
            InlyQuietButton(title = dismiss, onClick = { onResolve(report.id, ACTION_DISMISS) })
        }
    }
}

/** Участники: имя, подпись роли и меню действий, которые мне разрешены. */
@Composable
private fun MembersSection(
    members: ImmutableList<GroupInfoUiState.Member>,
    isChannel: Boolean,
    viewModel: GroupInfoViewModel,
) {
    // Участник, у которого открыто меню действий.
    var menuFor by remember { mutableStateOf<String?>(null) }
    InlyText(
        text = stringResource(
            if (isChannel) R.string.channels_subscribers_title else R.string.groups_info_members,
        ),
        style = InlyTheme.typography.headline,
    )
    InlyCard {
        members.forEach { member ->
            // Нажатие на строку открывает меню, если надо мной участником есть действия.
            val onClick: (() -> Unit)? = if (member.hasActions) ({ menuFor = member.memberId }) else null
            Box {
                InlyContactRow(
                    title = member.title.resolve(),
                    subtitle = member.subtitle?.resolve().orEmpty(),
                    initials = member.initials,
                    onClick = onClick,
                )
                InlyDropdownMenu(
                    expanded = menuFor == member.memberId,
                    onDismiss = { menuFor = null },
                    items = memberMenu(member = member, close = { menuFor = null }, viewModel = viewModel),
                )
            }
        }
    }
}

/** Пункты меню участника [member]: роли и удаление, которые мне разрешены; каждое действие закрывает меню. */
@Composable
private fun memberMenu(
    member: GroupInfoUiState.Member,
    close: () -> Unit,
    viewModel: GroupInfoViewModel,
): ImmutableList<InlyMenuItem> {
    // Подписи пунктов меню на текущем языке.
    val makeAdmin = stringResource(R.string.groups_role_makeAdmin)
    val dismissAdmin = stringResource(R.string.groups_role_dismissAdmin)
    val transfer = stringResource(R.string.groups_role_transfer)
    val remove = stringResource(R.string.groups_member_remove)

    // Пункт меню участника: действие получает `member_id` и закрывает меню.
    val item = { title: String, action: (String) -> Unit ->
        InlyMenuItem(
            title = title,
            onClick = {
                action(member.memberId)
                close()
            },
        )
    }
    return listOfNotNull(
        if (member.canMakeAdmin) item(makeAdmin, viewModel::onMakeAdmin) else null,
        if (member.canDismissAdmin) item(dismissAdmin, viewModel::onDismissAdmin) else null,
        if (member.canTakeOwnership) item(transfer, viewModel::onTakeOwnership) else null,
        if (member.canRemove) item(remove, viewModel::onRemoveMember) else null,
    ).toImmutableList()
}

/** Внизу: «Выйти из группы» (у канала — «Отписаться», владельцу не показывается) и у владельца — «Удалить». */
@Composable
private fun GroupFooter(state: GroupInfoUiState, viewModel: GroupInfoViewModel) {
    // Владелец канала не подписчик: отписаться ему не от чего (C-0074), выйти — только после передачи владения.
    if (!(state.isChannel && state.isOwner)) {
        InlyDestructiveFormRow(
            title = stringResource(
                if (state.isChannel) R.string.channels_unsubscribe else R.string.groups_action_leave,
            ),
            icon = InlyIcon.REMOVE_ITEM,
            onClick = viewModel::onLeaveClick,
        )
    }
    if (state.isOwner) {
        InlyDestructiveFormRow(
            title = stringResource(
                if (state.isChannel) R.string.channels_delete_channel else R.string.groups_action_delete,
            ),
            icon = InlyIcon.DELETE,
            onClick = viewModel::onDeleteClick,
        )
    }
}

/** Окна экрана: название, добавление участников и вопросы об опасных действиях. */
@Composable
private fun GroupInfoDialogs(state: GroupInfoUiState, viewModel: GroupInfoViewModel) {
    if (state.renaming) {
        InlyInputDialog(
            title = stringResource(R.string.groups_rename_title),
            footnote = stringResource(R.string.groups_rename_footnote),
            placeholder = stringResource(R.string.groups_create_name),
            initial = state.title,
            confirmTitle = stringResource(R.string.common_action_done),
            dismissTitle = stringResource(R.string.common_action_cancel),
            onConfirm = viewModel::onRenameSaved,
            onDismiss = viewModel::onRenameDismissed,
        )
    }
    if (state.addingMembers) {
        AddMembersDialog(
            choices = state.choices,
            onToggle = viewModel::onAddMemberToggle,
            onConfirm = viewModel::onAddMembersConfirm,
            onDismiss = viewModel::onAddMembersDismiss,
        )
    }
    state.confirm?.let { question ->
        ConfirmDialog(question = question, isChannel = state.isChannel, onAnswered = viewModel::onConfirmAnswered)
    }
}

/** Окно «Добавить участников»: переключатель на каждый мой контакт, которого в группе нет. */
@Composable
private fun AddMembersDialog(
    choices: ImmutableList<GroupInfoUiState.Choice>,
    onToggle: (String) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        InlyReadingWindow {
            InlyCard {
                InlyText(
                    text = stringResource(R.string.groups_addMembers_title),
                    style = InlyTheme.typography.headline,
                )
                if (choices.isEmpty()) {
                    InlyHintText(text = stringResource(R.string.groups_addMembers_empty))
                } else {
                    choices.forEach { choice ->
                        InlySwitchRow(
                            title = choice.title.resolve(),
                            checked = choice.selected,
                            onCheckedChange = { onToggle(choice.id) },
                        )
                    }
                    InlyPrimaryButton(
                        title = stringResource(R.string.common_action_done),
                        onClick = onConfirm,
                        enabled = choices.any { it.selected },
                    )
                }
                InlyQuietButton(
                    title = stringResource(R.string.common_action_cancel),
                    onClick = onDismiss,
                    fullWidth = true,
                )
            }
        }
    }
}

/** Надписи вопроса об опасном действии: заголовок, пояснение и кнопка согласия. */
private data class ConfirmCopy(
    @StringRes val title: Int,
    @StringRes val message: Int,
    @StringRes val confirmTitle: Int,
)

/** Надписи вопроса [question] для группы или канала [isChannel]. */
private fun confirmCopy(question: GroupInfoUiState.Confirm, isChannel: Boolean): ConfirmCopy = when (question) {
    GroupInfoUiState.Confirm.LEAVE -> if (isChannel) {
        ConfirmCopy(R.string.channels_unsubscribe, R.string.channels_unsubscribe_confirm, R.string.channels_unsubscribe)
    } else {
        ConfirmCopy(
            R.string.groups_confirm_leaveTitle,
            R.string.groups_confirm_leaveMessage,
            R.string.groups_action_leave,
        )
    }

    GroupInfoUiState.Confirm.DELETE -> if (isChannel) {
        ConfirmCopy(
            R.string.channels_delete_channel,
            R.string.channels_delete_channel_confirm,
            R.string.common_action_delete,
        )
    } else {
        ConfirmCopy(
            R.string.groups_confirm_deleteTitle,
            R.string.groups_confirm_deleteMessage,
            R.string.common_action_delete,
        )
    }

    GroupInfoUiState.Confirm.TRANSFER -> ConfirmCopy(
        R.string.groups_confirm_transferTitle,
        R.string.groups_confirm_transferMessage,
        R.string.groups_role_transfer,
    )

    GroupInfoUiState.Confirm.REMOVE -> ConfirmCopy(
        R.string.groups_confirm_removeTitle,
        R.string.groups_confirm_removeMessage,
        R.string.groups_member_remove,
    )
}

/** Вопрос об опасном действии [question]: «Да» выполняет его, «Отмена» ничего не меняет. */
@Composable
private fun ConfirmDialog(
    question: GroupInfoUiState.Confirm,
    isChannel: Boolean,
    onAnswered: (Boolean) -> Unit,
) {
    // Надписи зависят от действия и вида (канал или группа).
    val copy = confirmCopy(question = question, isChannel = isChannel)
    InlyConfirmDialog(
        title = stringResource(copy.title),
        message = stringResource(copy.message),
        confirmTitle = stringResource(copy.confirmTitle),
        dismissTitle = stringResource(R.string.common_action_cancel),
        onConfirm = { onAnswered(true) },
        onDismiss = { onAnswered(false) },
        destructive = question != GroupInfoUiState.Confirm.TRANSFER,
    )
}

/** Действие разбора жалобы: удалить сообщение. */
private const val ACTION_DELETE = "delete"

/** Действие разбора жалобы: удалить участника. */
private const val ACTION_REMOVE = "remove"

/** Действие разбора жалобы: отклонить. */
private const val ACTION_DISMISS = "dismiss"

/** Разделитель названия строки и текущего срока исчезающих сообщений. */
private const val TITLE_SEPARATOR = " · "

@InlyPreviews
@Composable
private fun GroupInfoScreenPreview() {
    InlyTheme {
        GroupInfoScreen(
            viewModel = viewModel { CommunicationPreviewData.groupInfoViewModel() },
            onBack = {},
        )
    }
}

@InlyPreviews
@Composable
private fun GroupInfoContentPreview() {
    InlyTheme {
        GroupInfoContent(
            state = CommunicationPreviewData.groupInfo,
            viewModel = viewModel { CommunicationPreviewData.groupInfoViewModel() },
            onBack = {},
        )
    }
}
