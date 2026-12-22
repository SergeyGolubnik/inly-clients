/*
 * ChatShoppingSheet.kt
 * Inly Android · Features · Общение · Чат · Вид
 *
 * Что делает: общий список с быстрым вводом товаров, отметкой покупки, переименованием и удалением.
 * Зачем: в магазине одной рукой отмечают товары, а дома видят остаток. При потере сети очередь видна в листе.
 * Связи: ChatShopping, ShoppingList, InlyCheckRow, InlyTextField, InlyConfirmDialog.
 */

package chat.inly.messenger.features.communication.chat.views

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.buttons.InlyIconButton
import chat.inly.messenger.designsystem.components.buttons.InlyIconButtonStyle
import chat.inly.messenger.designsystem.components.buttons.InlyQuietButton
import chat.inly.messenger.designsystem.components.content.InlyConfirmDialog
import chat.inly.messenger.designsystem.components.controls.InlyCheckRow
import chat.inly.messenger.designsystem.components.controls.InlyTextField
import chat.inly.messenger.designsystem.components.layout.InlyBottomSheet
import chat.inly.messenger.designsystem.components.text.InlyHintText
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.models.messages.ShoppingChange
import chat.inly.messenger.models.messages.ShoppingItem
import chat.inly.messenger.models.messages.ShoppingList

/** Предел высоты списка до прокрутки. */
private const val VISIBLE_ROWS = 8

/** Лист покупок одной группы. Список обновляет история, локально держим только незаконченный ввод. */
@Composable
internal fun ChatShoppingSheet(
    list: ShoppingList,
    onChange: (ShoppingChange) -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
    hasTimer: Boolean = false,
    modifier: Modifier = Modifier,
) {
    // Для изменения берём свежую версию позиции. При удалении с другого устройства вернётся обычный ввод.
    var editingId by remember { mutableStateOf<String?>(null) }
    val editing = list.items.firstOrNull { it.id == editingId }
    // Отложенное подтверждение принадлежит позиции, даже если она перешла в другую секцию.
    var deletingId by remember { mutableStateOf<String?>(null) }
    val deleting = list.items.firstOrNull { it.id == deletingId }
    InlyBottomSheet(title = stringResource(R.string.chat_shopping_title), onDismiss = onDismiss, modifier = modifier) {
        ShoppingInput(editing = editing, onChange = onChange, onFinish = { editingId = null })
        if (hasTimer) InlyHintText(text = stringResource(R.string.chat_shopping_timer))
        if (list.pending) ShoppingPending(retry = list.failedIds.isNotEmpty(), onRetry = onRetry)
        if (list.items.isEmpty()) {
            InlyHintText(text = stringResource(R.string.chat_shopping_empty))
        } else {
            // Отмеченное всегда ниже, но вернуть позицию можно одним касанием.
            val (bought, needed) = list.items.partition { it.bought }
            LazyColumn(modifier = Modifier.heightIn(max = InlySize.formRow * VISIBLE_ROWS)) {
                section(needed, R.string.chat_shopping_needed, onChange, { editingId = it }, { deletingId = it })
                section(bought, R.string.chat_shopping_bought, onChange, { editingId = it }, { deletingId = it })
            }
        }
        if (deleting != null) {
            InlyConfirmDialog(
                title = stringResource(R.string.chat_shopping_remove),
                message = deleting.name,
                confirmTitle = stringResource(R.string.common_action_delete),
                dismissTitle = stringResource(R.string.common_action_cancel),
                onConfirm = {
                    deletingId = null
                    onChange(deleting.remove())
                },
                onDismiss = { deletingId = null },
                destructive = true,
            )
        }
    }
}

/** Поле ввода остаётся над списком, чтобы подряд добавить несколько позиций клавишей «Готово». */
@Composable
private fun ShoppingInput(editing: ShoppingItem?, onChange: (ShoppingChange) -> Unit, onFinish: () -> Unit) {
    // При изменении другой позиции сохраняем начатое название новой покупки.
    var draft by remember { mutableStateOf("") }
    var edit by remember(editing?.id) { mutableStateOf(editing?.name.orEmpty()) }
    val text = if (editing == null) draft else edit
    val enabled = text.isNotBlank() && text.trim() != editing?.name
    // При открытии списка для отметок не вызываем клавиатуру.
    val focus = remember { FocusRequester() }
    LaunchedEffect(editing?.id) { if (editing != null) focus.requestFocus() }
    // Клавиатура и кнопка рядом с полем запускают одно и то же действие.
    val submit = {
        if (enabled) {
            onChange(editing?.rename(text) ?: ShoppingChange.add(text))
            if (editing == null) draft = ""
            onFinish()
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(InlySpacing.xs)) {
        InlyTextField(
            value = text,
            onValueChange = { value ->
                if (value.length <= ShoppingChange.MAX_NAME) {
                    if (editing == null) draft = value else edit = value
                }
            },
            placeholder = stringResource(R.string.chat_shopping_hint),
            modifier = Modifier.weight(1f).focusRequester(focus),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(onDone = { submit() }),
        )
        InlyIconButton(
            icon = if (editing == null) InlyIcon.ADD else InlyIcon.CHECKMARK,
            contentDescription = stringResource(
                if (editing == null) R.string.invite_scan_add else R.string.contact_name_save,
            ),
            onClick = submit,
            enabled = enabled,
        )
        if (editing != null) {
            InlyIconButton(
                icon = InlyIcon.CLOSE,
                contentDescription = stringResource(R.string.common_action_cancel),
                onClick = onFinish,
            )
        }
    }
}

/** Показать ожидание синхронизации, включая удаление последней позиции. */
@Composable
private fun ShoppingPending(retry: Boolean, onRetry: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        // До подтверждённого отказа отображаем обычную отправку.
        val status = if (retry) R.string.chat_shopping_pending else R.string.chat_status_sending
        InlyHintText(text = stringResource(status), modifier = Modifier.weight(1f))
        if (retry) InlyQuietButton(title = stringResource(R.string.communication_action_retry), onClick = onRetry)
    }
}

/** Раздел с числом позиций и кнопками редактирования. */
private fun LazyListScope.section(
    rows: List<ShoppingItem>,
    title: Int,
    onChange: (ShoppingChange) -> Unit,
    onEdit: (String) -> Unit,
    onDelete: (String) -> Unit,
) {
    if (rows.isEmpty()) return
    item(key = title) {
        InlyText(text = stringResource(title, rows.size), style = InlyTheme.typography.footnoteEmphasized)
    }
    items(rows, key = { it.id }) { row ->
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            InlyCheckRow(
                title = row.name,
                checked = row.bought,
                onCheckedChange = { onChange(row.check(it)) },
                modifier = Modifier.weight(1f),
            )
            InlyIconButton(
                icon = InlyIcon.RENAME,
                contentDescription = stringResource(R.string.chat_shopping_edit_label, row.name),
                onClick = { onEdit(row.id) },
                style = InlyIconButtonStyle.MUTED,
            )
            InlyIconButton(
                icon = InlyIcon.DELETE,
                contentDescription = stringResource(R.string.chat_shopping_remove_label, row.name),
                onClick = { onDelete(row.id) },
                style = InlyIconButtonStyle.MUTED,
            )
        }
    }
}

@InlyPreviews
@Composable
private fun ChatShoppingSheetPreview() {
    InlyPreviewSurface {
        ChatShoppingSheet(list = ShoppingList.from(emptyList()), onChange = {}, onRetry = {}, onDismiss = {})
    }
}
