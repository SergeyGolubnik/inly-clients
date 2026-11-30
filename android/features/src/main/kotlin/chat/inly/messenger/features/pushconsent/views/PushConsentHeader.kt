/*
 * PushConsentHeader.kt
 * Inly Android · Уведомления: лист согласия · Подвью
 *
 * Что делает: шапка листа уведомлений — знак Inly цветом бренда и заголовок.
 * Зачем: тот же вид, что у экрана согласия на облачный ИИ (как на iOS).
 * Связи: PushConsentScreen, InlyMark, InlyText. Аналог на iOS — PushConsentHeader.swift.
 */

package chat.inly.messenger.features.pushconsent.views

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.brand.InlyMark
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing

/** Знак Inly и заголовок листа уведомлений, по левому краю. */
@Composable
internal fun PushConsentHeader(modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(InlySpacing.xl)) {
        InlyMark(size = InlySize.markHeader)
        InlyText(
            text = stringResource(R.string.push_consent_title),
            modifier = Modifier.semantics { heading() },
            style = InlyTheme.typography.sheetTitle,
        )
    }
}

@InlyPreviews
@Composable
private fun PushConsentHeaderPreview() {
    InlyPreviewSurface {
        PushConsentHeader()
    }
}
