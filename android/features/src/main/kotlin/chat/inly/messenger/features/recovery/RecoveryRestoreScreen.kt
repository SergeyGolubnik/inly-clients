/*
 * RecoveryRestoreScreen.kt
 * Inly Android · Резервная фраза · Экран восстановления
 *
 * Что делает: экран «Восстановить по фразе»: 12 полей с номерами, подсказки слов под полем ввода, ошибки сразу на
 * телефоне, индикатор ожидания и итог «Аккаунт восстановлен» с «Записать новую» / «Позже», а на итоге — что стало
 * с перепиской из копии в Google Drive и кнопка выбора аккаунта, если доступа нет.
 * Зачем: C-0050, ADR-069 — на новом телефоне та же учётная запись по 12 словам; прежняя фраза после этого гаснет;
 * C-0065, ADR-070 — переписка возвращается из копии сразу после восстановления.
 * Связи: RecoveryRestoreViewModel, RecoveryCreateDialog, RecoveryPhrase, ChatBackup (:services); открывает AppRoot
 * поверх онбординга. Аналог на iOS — RecoveryRestoreScreen.swift.
 */

package chat.inly.messenger.features.recovery

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.buttons.InlyButtonSize
import chat.inly.messenger.designsystem.components.buttons.InlyPrimaryButton
import chat.inly.messenger.designsystem.components.buttons.InlyQuietButton
import chat.inly.messenger.designsystem.components.content.InlyProgressIndicator
import chat.inly.messenger.designsystem.components.controls.InlyTextField
import chat.inly.messenger.designsystem.components.layout.InlyScreenScaffold
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.text.resolve
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.features.recovery.preview.PreviewRecovery
import chat.inly.messenger.services.backup.BackupState
import chat.inly.messenger.services.backup.RestoreOutcome
import chat.inly.messenger.services.recovery.AutoKey

/**
 * Восстановление учётной записи по фразе. `onDone` — «Позже» или конец записи новой фразы: онбординг завершается;
 * `onCancel` — системная «Назад» и «Отмена»: экран закрывается, онбординг остаётся.
 */
@Composable
public fun RecoveryRestoreScreen(
    viewModel: RecoveryRestoreViewModel,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    onCancel: () -> Unit = {},
    automatic: Boolean = false,
) {
    // Состояние формы: слова, ошибка, ожидание и итог.
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // Открытый поток создания новой фразы после восстановления.
    val create by viewModel.create.state.collectAsStateWithLifecycle()
    // Окно Google на шаге возврата переписки: его ответ уходит в ядро копии.
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        viewModel.onConsent(result.data)
    }
    BackHandler(onBack = onCancel)
    if (state.restored) {
        RestoredContent(
            state = state,
            onWriteNew = viewModel::onWriteNew,
            onLater = onDone,
            onChooseAccount = {
                viewModel.onChooseAccount { intent ->
                    launcher.launch(IntentSenderRequest.Builder(intent.intentSender).build())
                }
            },
            modifier = modifier,
        )
    } else if (automatic) {
        ReturnForm(state = state, onReturn = viewModel::onReturn, onCancel = onCancel, modifier = modifier)
    } else {
        RestoreForm(
            state = state,
            onPhraseChange = viewModel::onPhraseChange,
            onRestore = viewModel::onRestore,
            onCancel = onCancel,
            modifier = modifier,
        )
    }
    create?.let { flow ->
        RecoveryCreateDialog(
            state = flow,
            onIntroDone = viewModel.create::onIntroDone,
            onWordsDone = viewModel.create::onWordsDone,
            onAnswer = viewModel.create::onAnswer,
            onVerify = viewModel.create::onVerify,
            onClose = {
                viewModel.onCreateClosed()
                onDone()
            },
        )
    }
}

/** Форма с одним полем на всю фразу: её вставляют или набирают через пробел, «Готово» сразу восстанавливает. */
@Composable
private fun RestoreForm(
    state: RecoveryRestoreUiState,
    onPhraseChange: (String) -> Unit,
    onRestore: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    InlyScreenScaffold(modifier = modifier) {
        InlyText(
            text = stringResource(R.string.recovery_restore_title),
            style = InlyTheme.typography.screenTitle,
        )
        InlyText(
            text = stringResource(R.string.recovery_restore_message),
            style = InlyTheme.typography.body,
        )
        InlyTextField(
            value = state.phrase,
            // Enter внешней клавиатуры в многострочном поле — перевод строки; здесь это тоже «Готово».
            onValueChange = { text -> if (text == state.phrase + "\n") onRestore() else onPhraseChange(text) },
            placeholder = stringResource(R.string.recovery_restore_phraseHint),
            singleLine = false,
            keyboardOptions = PhraseWordKeyboard.copy(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onRestore() }),
        )
        state.message?.let { message ->
            InlyText(
                text = message.resolve(),
                style = InlyTheme.typography.footnote,
                color = InlyTheme.colors.error,
            )
        }
        if (state.busy) InlyProgressIndicator()
        InlyPrimaryButton(
            title = stringResource(R.string.recovery_restore_action),
            onClick = onRestore,
            size = InlyButtonSize.TALL,
            enabled = !state.busy,
        )
        InlyQuietButton(title = stringResource(R.string.common_action_cancel), onClick = onCancel)
    }
}

/** Ключ нашёлся на телефоне: аккаунт возвращается одним нажатием (C-0125, ADR-114). */
@Composable
private fun ReturnForm(
    state: RecoveryRestoreUiState,
    onReturn: (AutoKey) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    InlyScreenScaffold(modifier = modifier) {
        InlyText(text = stringResource(R.string.recovery_auto_title), style = InlyTheme.typography.screenTitle)
        InlyText(text = stringResource(R.string.recovery_auto_message), style = InlyTheme.typography.body)
        state.message?.let { message ->
            InlyText(
                text = message.resolve(),
                style = InlyTheme.typography.footnote,
                color = InlyTheme.colors.error,
            )
        }
        if (state.busy) InlyProgressIndicator()
        // Обычно аккаунт один; имя в кнопке нужно, чтобы различить несколько.
        state.found.forEach { key ->
            InlyPrimaryButton(
                title = if (key.name.isBlank()) {
                    stringResource(R.string.recovery_auto_action)
                } else {
                    stringResource(R.string.recovery_auto_actionNamed, key.name)
                },
                onClick = { onReturn(key) },
                size = InlyButtonSize.TALL,
                enabled = !state.busy,
            )
        }
        InlyQuietButton(title = stringResource(R.string.recovery_auto_skip), onClick = onCancel)
    }
}

/** Итог: учётная запись восстановлена, прежняя фраза погашена, переписка возвращается из копии. */
@Composable
private fun RestoredContent(
    state: RecoveryRestoreUiState,
    onWriteNew: () -> Unit,
    onLater: () -> Unit,
    onChooseAccount: () -> Unit,
    modifier: Modifier = Modifier,
) {
    InlyScreenScaffold(modifier = modifier) {
        InlyText(
            text = stringResource(R.string.recovery_restore_done_title),
            style = InlyTheme.typography.screenTitle,
        )
        InlyText(
            text = stringResource(
                if (state.automatic) R.string.recovery_auto_done else R.string.recovery_restore_done_message,
            ),
            style = InlyTheme.typography.body,
        )
        BackupRestoreNotice(backup = state.backup, onChooseAccount = onChooseAccount)
        if (state.automatic) {
            InlyPrimaryButton(
                title = stringResource(R.string.recovery_create_done_action),
                onClick = onLater,
                size = InlyButtonSize.TALL,
            )
            return@InlyScreenScaffold
        }
        InlyPrimaryButton(
            title = stringResource(R.string.recovery_restore_writeNew),
            onClick = onWriteNew,
            size = InlyButtonSize.TALL,
        )
        InlyQuietButton(title = stringResource(R.string.recovery_restore_later), onClick = onLater)
    }
}

/** Что стало с перепиской из копии: идёт возврат, вернулось, копии нет, не открылась или нужен доступ. */
@Composable
private fun BackupRestoreNotice(backup: BackupState?, onChooseAccount: () -> Unit) {
    // Копии у экрана нет (превью): итог возврата показывать нечего.
    if (backup == null) return
    // Итог последнего возврата переписки из копии.
    val restored = backup.restored
    when {
        backup.running && restored == null -> {
            InlyText(
                text = stringResource(R.string.backup_restore_running),
                style = InlyTheme.typography.body,
                color = InlyTheme.colors.textSecondary,
            )
            InlyProgressIndicator()
        }
        restored is RestoreOutcome.Imported -> InlyText(
            text = stringResource(R.string.backup_restore_done, restored.messages),
            style = InlyTheme.typography.body,
        )
        restored == RestoreOutcome.NotFound -> InlyText(
            text = stringResource(R.string.backup_restore_notFound),
            style = InlyTheme.typography.body,
            color = InlyTheme.colors.textSecondary,
        )
        restored == RestoreOutcome.WrongPhrase || restored == RestoreOutcome.Corrupt -> InlyText(
            text = stringResource(R.string.backup_restore_failed),
            style = InlyTheme.typography.body,
            color = InlyTheme.colors.textSecondary,
        )
        restored == RestoreOutcome.NoAccess -> {
            InlyText(
                text = stringResource(R.string.backup_restore_noAccess),
                style = InlyTheme.typography.body,
                color = InlyTheme.colors.textSecondary,
            )
            InlyQuietButton(title = stringResource(R.string.backup_chooseAccount), onClick = onChooseAccount)
        }
    }
}

@InlyPreviews
@Composable
private fun RecoveryRestoreScreenPreview() {
    InlyTheme {
        RecoveryRestoreScreen(
            viewModel = viewModel { RecoveryRestoreViewModel(PreviewRecovery()) },
            onDone = {},
        )
    }
}
