/*
 * InlySheetScaffold.kt
 * Inly Android · Кит «Sova» · Компоненты · Раскладка
 *
 * Что делает: каркас листа — строка заголовка по центру с необязательной кнопкой закрытия справа и
 * прокручиваемый столбец с отступом 24 на фоне экрана.
 * Зачем: согласие, paywall, настройки и возможности оформлены одинаково; чем показать лист (нижний лист или
 * отдельный экран), решает навигация, каркас от этого не зависит.
 * Связи: используют листы фич; аналог iOS — InlySheetScaffold.swift.
 */

package chat.inly.messenger.designsystem.components.layout

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.content.InlyIconTextRow
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing

/**
 * Каркас листа. `title` уже локализован; кнопка закрытия появляется, если задана её подпись `closeTitle`;
 * `closeTestTag` — метка кнопки для UI-тестов (`TestTags`); `spacing` — промежуток между блоками (18 у согласия,
 * 20 у paywall).
 */
@Composable
public fun InlySheetScaffold(
    title: String,
    modifier: Modifier = Modifier,
    spacing: Dp = InlySpacing.xxl,
    closeTitle: String? = null,
    closeTestTag: String? = null,
    onClose: () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(InlyTheme.colors.screenBackground)
            .dismissesKeyboard()
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        SheetHeader(title, closeTitle, closeTestTag, onClose)
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(InlySpacing.screenPadding)
                .inlyReadableWidth(),
            verticalArrangement = Arrangement.spacedBy(spacing),
            content = content,
        )
    }
}

/** Заголовок по центру; на крупном шрифте сдвигается влево и не налезает на кнопку закрытия. */
@Composable
private fun SheetHeader(title: String, closeTitle: String?, closeTestTag: String?, onClose: () -> Unit) {
    Layout(
        content = {
            InlyText(
                text = title,
                modifier = Modifier.semantics { heading() },
                style = InlyTheme.typography.headline,
                maxLines = 2,
            )
            if (closeTitle != null) {
                TextButton(
                    onClick = onClose,
                    modifier = Modifier.testTag(closeTestTag ?: closeTitle),
                    colors = ButtonDefaults.textButtonColors(contentColor = InlyTheme.colors.accent),
                ) {
                    InlyText(text = closeTitle, style = InlyTheme.typography.bodyEmphasized, maxLines = 1)
                }
            }
        },
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = InlySize.formRow)
            .padding(horizontal = InlySpacing.s),
    ) { parts, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val close = parts.getOrNull(1)?.measure(loose)
        val free = (constraints.maxWidth - (close?.width ?: 0)).coerceAtLeast(0)
        val name = parts.first().measure(loose.copy(maxWidth = free))
        val height = maxOf(constraints.minHeight, name.height, close?.height ?: 0)
        layout(constraints.maxWidth, height) {
            val centered = (constraints.maxWidth - name.width) / 2
            name.placeRelative(minOf(centered, free - name.width), (height - name.height) / 2)
            close?.placeRelative(constraints.maxWidth - close.width, (height - close.height) / 2)
        }
    }
}

@InlyPreviews
@Composable
private fun InlySheetScaffoldPreview() {
    InlyTheme {
        InlySheetScaffold(
            title = stringResource(R.string.settings_notifications_header),
            spacing = InlySpacing.xl,
            closeTitle = stringResource(R.string.common_action_done),
        ) {
            InlyText(text = stringResource(R.string.chat_pinned_title), style = InlyTheme.typography.sheetTitle)
            InlyIconTextRow(icon = InlyIcon.START, text = stringResource(R.string.settings_notifications_tips))
            InlyIconTextRow(icon = InlyIcon.RETENTION, text = stringResource(R.string.settings_storage_title))
        }
    }
}
