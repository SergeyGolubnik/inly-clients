/*
 * InlyLegalLinks.kt
 * Inly Android · Кит «Sova» · Компоненты · Содержимое
 *
 * Что делает: ряд юридических ссылок мелким текстом цвета акцента; справа — необязательное дополнение.
 * Зачем: политика и условия доступны с листа согласия, paywall и настроек в одном виде; ссылку открывает сам
 * компонент.
 * Связи: ссылки — InlyLegalLink; открывает адрес через системный обработчик ссылок; аналог iOS —
 * InlyLegalLinks.swift.
 */

package chat.inly.messenger.designsystem.components.content

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.text.InlyHintKind
import chat.inly.messenger.designsystem.components.text.InlyHintText
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlySpacing
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/** Ряд юридических ссылок; `trailing` — дополнение справа (например, версия приложения). */
@Composable
public fun InlyLegalLinks(
    links: ImmutableList<InlyLegalLink>,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    // Системный обработчик ссылок: открывает адрес в браузере.
    val uriHandler = LocalUriHandler.current
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(InlySpacing.xl),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        links.forEach { link ->
            // Зона нажатия — не меньше 48 dp, хотя сама подпись мелкая.
            Box(
                modifier = Modifier
                    .clickable(role = Role.Button) { uriHandler.openUri(link.url) }
                    .minimumInteractiveComponentSize(),
                contentAlignment = Alignment.Center,
            ) {
                InlyText(text = link.title, style = InlyTheme.typography.caption, color = InlyTheme.colors.accent)
            }
        }
        if (trailing != null) {
            Spacer(modifier = Modifier.weight(1f))
            trailing()
        }
    }
}

@InlyPreviews
@Composable
private fun InlyLegalLinksPreview() {
    // Ссылки образца: подписи — из строк, адреса — заглушки.
    val links = persistentListOf(
        InlyLegalLink(title = stringResource(R.string.common_link_privacy), url = "https://example.com/privacy"),
        InlyLegalLink(title = stringResource(R.string.common_link_terms), url = "https://example.com/terms"),
    )
    InlyPreviewSurface {
        InlyLegalLinks(links = links)
        InlyLegalLinks(links = links) {
            InlyHintText(text = stringResource(R.string.common_brand_appName), kind = InlyHintKind.META)
        }
    }
}
