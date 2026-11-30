/*
 * InlyHeroTitle.kt
 * Inly Android · Кит «Sova» · Компоненты · Текст
 *
 * Что делает: крупный заголовок экрана (42, слева) или страницы онбординга (28, по центру) с подзаголовком и
 * дополнением под ним.
 * Зачем: первое, что видит человек на экране, выглядит одинаково в «Разговоре», «Переводе» и онбординге.
 * Связи: вид — InlyHeroTitleStyle; аналог iOS — InlyHeroTitle.swift.
 */

package chat.inly.messenger.designsystem.components.text

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyScale
import chat.inly.messenger.designsystem.tokens.InlySpacing

/** Сколько строк занимает заголовок страницы онбординга, прежде чем начнёт сжиматься. */
private const val PAGE_TITLE_LINES = 2

/**
 * Крупный заголовок. Тексты уже локализованы; `subtitle` и `accessory` (дополнение под подзаголовком, например
 * статус) необязательны. Для TalkBack заголовок помечен как заголовок.
 */
@Composable
public fun InlyHeroTitle(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    style: InlyHeroTitleStyle = InlyHeroTitleStyle.SCREEN,
    accessory: (@Composable () -> Unit)? = null,
) {
    if (style == InlyHeroTitleStyle.SCREEN) {
        Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(InlySpacing.sm)) {
            InlyText(
                text = title,
                modifier = Modifier.semantics { heading() },
                style = InlyTheme.typography.heroDisplay,
            )
            if (subtitle != null) {
                InlyText(text = subtitle, color = InlyTheme.colors.textSecondary)
            }
            accessory?.invoke()
        }
    } else {
        Column(
            modifier = modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(InlySpacing.xxxl),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            PageTitle(title = title)
            if (subtitle != null) {
                InlyText(
                    text = subtitle,
                    modifier = Modifier.padding(horizontal = InlySpacing.s),
                    color = InlyTheme.colors.textSecondary,
                    textAlign = TextAlign.Center,
                )
            }
            accessory?.invoke()
        }
    }
}

/** Заголовок страницы онбординга: длинный перевод сжимается до 80 % кегля, а не идёт третьей строкой. */
@Composable
private fun PageTitle(title: String) {
    // Стиль заголовка страницы: от его кегля считается нижняя граница сжатия.
    val style = InlyTheme.typography.pageTitle
    Text(
        text = title,
        modifier = Modifier.semantics { heading() },
        style = style,
        textAlign = TextAlign.Center,
        maxLines = PAGE_TITLE_LINES,
        overflow = TextOverflow.Ellipsis,
        autoSize = TextAutoSize.StepBased(
            minFontSize = style.fontSize * InlyScale.pageTitle,
            maxFontSize = style.fontSize,
        ),
    )
}

@InlyPreviews
@Composable
private fun InlyHeroTitlePreview() {
    InlyPreviewSurface {
        InlyHeroTitle(
            title = stringResource(R.string.chat_list_title),
            subtitle = stringResource(R.string.settings_profile_header),
        ) {
            InlyStatusText(text = stringResource(R.string.chat_status_delivered), kind = InlyStatusKind.OK)
        }
        InlyHeroTitle(
            title = stringResource(R.string.onboarding_people_title),
            subtitle = stringResource(R.string.onboarding_people_text),
            style = InlyHeroTitleStyle.PAGE,
        )
    }
}
