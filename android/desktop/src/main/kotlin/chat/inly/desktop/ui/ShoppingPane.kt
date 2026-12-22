/*
 * ShoppingPane.kt
 * Inly Android · Десктоп · Чат
 *
 * Что делает: открывает покупки в панели группы, не меняя черновик чата.
 * Связи: ChatPane, ShoppingList, DesktopStrings.
 * Зачем: дома удобно набрать несколько строк с клавиатуры и проверить, что уже куплено.
 */
package chat.inly.desktop.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDecoration
import chat.inly.desktop.InlyDesktop
import chat.inly.messenger.designsystem.desktop.InlyCheckmark
import chat.inly.messenger.designsystem.desktop.InlyLabel
import chat.inly.messenger.designsystem.desktop.InlyLineInput
import chat.inly.messenger.designsystem.desktop.InlyQuietAction
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.designsystem.tokens.InlyTextStyle
import chat.inly.messenger.models.messages.ShoppingChange
import chat.inly.messenger.models.messages.ShoppingItem
import chat.inly.messenger.models.messages.ShoppingList

/** Состояние ввода привязано к открытой группе. Сохраняем черновик добавления при правке. */
@Composable
internal fun ShoppingPane(
    list: ShoppingList,
    onChange: (ShoppingChange) -> Unit,
    onRetry: (List<String>) -> Unit,
    onDismiss: () -> Unit,
    disappearing: Boolean,
) {
    // Палитра текущей темы.
    val colors = InlyDesktop.colors
    // Текст добавления хранится отдельно.
    var draft by remember { mutableStateOf("") }
    // Идентификатор редактируемой строки.
    var editId by remember { mutableStateOf<String?>(null) }
    // Черновик правки.
    var update by remember { mutableStateOf("") }
    // Строка, ожидающая подтверждения.
    var removing by remember { mutableStateOf<String?>(null) }
    // Используем свежую версию при одновременных изменениях.
    val edit = list.items.find { it.id == editId }
    // Активное поле ввода.
    val text = if (edit != null) update else draft
    fun submit() {
        if (text.isBlank()) return
        onChange(edit?.rename(text) ?: ShoppingChange.add(text))
        if (edit == null) draft = "" else editId = null
    }
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(
            Modifier.widthIn(max = InlySize.readableWidth).fillMaxWidth().padding(InlySpacing.l),
            verticalArrangement = Arrangement.spacedBy(InlySpacing.s),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                InlyLabel(
                    DesktopStrings.shopping,
                    modifier = Modifier.weight(1f),
                    color = colors.textPrimary,
                    style = InlyDesktop.typography.style(InlyTextStyle.SHEET_TITLE),
                )
                DesktopIconButton(DesktopIcon.CLOSE, DesktopStrings.close, onDismiss, colors.textSecondary)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                InlyLineInput(
                    value = text,
                    onValueChange = {
                        if (it.length <= ShoppingChange.MAX_NAME) {
                            if (edit == null) draft = it else update = it
                        }
                    },
                    hint = DesktopStrings.shoppingHint,
                    modifier = Modifier.weight(1f).onPreviewKeyEvent {
                        // Одна отправка на нажатие Enter.
                        val enter = it.type == KeyEventType.KeyDown && it.key == Key.Enter
                        if (enter) submit()
                        enter
                    },
                )
                InlyQuietAction(onClick = ::submit, enabled = text.isNotBlank()) {
                    InlyLabel(
                        if (edit == null) DesktopStrings.shoppingAdd else DesktopStrings.save,
                        color = if (text.isBlank()) colors.textSecondary else colors.accent,
                    )
                }
                if (edit != null) {
                    InlyQuietAction(onClick = { editId = null }) { InlyLabel(DesktopStrings.cancel, color = colors.textSecondary) }
                }
            }
            if (disappearing) InlyLabel(DesktopStrings.shoppingTimer, color = colors.textSecondary)
            if (list.pending) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    InlyLabel(DesktopStrings.shoppingPending, color = colors.textSecondary)
                    if (list.failedIds.isNotEmpty()) {
                        InlyQuietAction(onClick = { onRetry(list.failedIds) }) { InlyLabel(DesktopStrings.retry, color = colors.accent) }
                    }
                }
            }
            if (list.items.isEmpty()) InlyLabel(DesktopStrings.shoppingEmpty, color = colors.textSecondary)
            LazyColumn {
                for (bought in listOf(false, true)) {
                    // Пустые секции скрываем.
                    val section = list.items.filter { it.bought == bought }
                    if (section.isEmpty()) continue
                    item {
                        // Подпись на языке приложения.
                        val title = if (bought) DesktopStrings.shoppingBought else DesktopStrings.shoppingNeeded
                        // Число покупок этой секции.
                        val heading = "$title · ${section.size}"
                        InlyLabel(
                            heading, color = colors.textSecondary,
                            style = InlyDesktop.typography.style(InlyTextStyle.SUBHEADLINE),
                            modifier = Modifier.padding(vertical = InlySpacing.s),
                        )
                    }
                    items(section, key = { it.id }) { item ->
                        ShoppingRow(
                            item, removing == item.id, onChange,
                            onRename = { editId = item.id; update = item.name; removing = null },
                            onRemove = { removing = if (it) item.id else null },
                        )
                    }
                }
            }
        }
    }
}

/** Отметка и кнопки строки с подтверждением удаления на месте. */
@Composable
private fun ShoppingRow(
    item: ShoppingItem,
    confirming: Boolean,
    onChange: (ShoppingChange) -> Unit,
    onRename: () -> Unit,
    onRemove: (Boolean) -> Unit,
) {
    // Палитра текущей темы.
    val colors = InlyDesktop.colors
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).toggleable(item.bought, role = Role.Checkbox) { onChange(item.check(it)) },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(InlySpacing.s),
            ) {
                InlyCheckmark(item.bought)
                InlyLabel(
                    item.name,
                    textDecoration = if (item.bought) TextDecoration.LineThrough else null,
                    color = if (item.bought) colors.textSecondary else colors.textPrimary,
                    style = InlyDesktop.typography.style(InlyTextStyle.BODY),
                )
            }
            DesktopIconButton(DesktopIcon.RENAME, DesktopStrings.rename, onRename, colors.textSecondary)
            InlyQuietAction(onClick = { onRemove(true) }) { InlyLabel(DesktopStrings.shoppingRemove, color = colors.error) }
        }
        if (confirming) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                InlyLabel(DesktopStrings.shoppingConfirm, color = colors.textPrimary, modifier = Modifier.weight(1f))
                InlyQuietAction(onClick = { onRemove(false) }) { InlyLabel(DesktopStrings.cancel, color = colors.textSecondary) }
                InlyQuietAction(onClick = { onChange(item.remove()); onRemove(false) }) {
                    InlyLabel(DesktopStrings.shoppingRemove, color = colors.error)
                }
            }
        }
    }
}
