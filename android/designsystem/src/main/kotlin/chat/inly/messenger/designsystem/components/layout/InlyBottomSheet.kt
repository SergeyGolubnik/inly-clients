/*
 * InlyBottomSheet.kt
 * Inly Android · Кит «Sova» · Компоненты · Раскладка
 *
 * Что делает: нижний лист поверх экрана: заголовок и содержимое; закрывается смахиванием вниз и касанием снаружи.
 * Зачем: листы чата («Отправить вложение», «Переслать», «Пожаловаться») без Material в фичах (правило R3).
 * Связи: InlyText; рисуют экраны чата. Аналог на iOS — `.sheet` с заголовком.
 */

package chat.inly.messenger.designsystem.components.layout

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyReadingWindow
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlySpacing

/** Нижний лист с заголовком [title]; [onDismiss] закрывает его. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
public fun InlyBottomSheet(
    title: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    scrolls: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = modifier,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = InlyTheme.colors.screenBackground,
    ) {
        InlyReadingWindow {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .dismissesKeyboard()
                    .then(if (scrolls) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                    .navigationBarsPadding()
                    .padding(horizontal = InlySpacing.screenSide, vertical = InlySpacing.s),
                verticalArrangement = Arrangement.spacedBy(InlySpacing.m),
            ) {
                InlyText(
                    text = title,
                    modifier = Modifier.semantics { heading() },
                    style = InlyTheme.typography.sheetTitle,
                    maxLines = 2,
                )
                content()
            }
        }
    }
}

@InlyPreviews
@Composable
private fun InlyBottomSheetPreview() {
    InlyPreviewSurface {
        InlyBottomSheet(title = stringResource(R.string.chat_forward_title), onDismiss = {}) {
            InlyText(text = stringResource(R.string.chat_forward_empty))
        }
    }
}
