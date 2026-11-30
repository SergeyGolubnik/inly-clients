/*
 * InlyKitGallery.kt
 * Inly Android · Кит «Sova» · Каталог
 *
 * Что делает: каталог кита — все токены (цвета, стили текста, отступы, радиусы, иконки), знак совы и все
 * компоненты на одном прокручиваемом экране.
 * Зачем: кит проверяется глазами целиком: обе темы, русский и английский, крупный шрифт — на эмуляторе и в
 * превью студии; новый компонент сначала появляется здесь.
 * Связи: показывает всё из :designsystem; открывается отладочной InlyKitGalleryActivity в :app; только
 * отладочная сборка (в магазинную не попадает); аналог iOS — InlyKitGallery.swift.
 *
 * Названия разделов и токенов — английские идентификаторы, как имена в коде; образцы текста — настоящие строки
 * приложения, поэтому каталог меняет язык вместе с приложением.
 */

package chat.inly.messenger.designsystem.gallery

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.brand.InlyMark
import chat.inly.messenger.designsystem.brand.InlyOrb
import chat.inly.messenger.designsystem.components.buttons.InlyButtonSize
import chat.inly.messenger.designsystem.components.buttons.InlyDestructiveButton
import chat.inly.messenger.designsystem.components.buttons.InlyIconButton
import chat.inly.messenger.designsystem.components.buttons.InlyIconButtonStyle
import chat.inly.messenger.designsystem.components.buttons.InlyPrimaryButton
import chat.inly.messenger.designsystem.components.buttons.InlyQuietButton
import chat.inly.messenger.designsystem.components.buttons.InlySecondaryButton
import chat.inly.messenger.designsystem.components.content.InlyAvatar
import chat.inly.messenger.designsystem.components.content.InlyCard
import chat.inly.messenger.designsystem.components.content.InlyCardHeader
import chat.inly.messenger.designsystem.components.content.InlyConfirmDialog
import chat.inly.messenger.designsystem.components.content.InlyContactRow
import chat.inly.messenger.designsystem.components.content.InlyErrorCard
import chat.inly.messenger.designsystem.components.content.InlyIconImage
import chat.inly.messenger.designsystem.components.content.InlyIconTextRow
import chat.inly.messenger.designsystem.components.content.InlyInlineBanner
import chat.inly.messenger.designsystem.components.content.InlyLegalLink
import chat.inly.messenger.designsystem.components.content.InlyLegalLinks
import chat.inly.messenger.designsystem.components.content.InlyLevelMeter
import chat.inly.messenger.designsystem.components.content.InlyMeterBar
import chat.inly.messenger.designsystem.components.content.InlyOnboardingArtwork
import chat.inly.messenger.designsystem.components.content.InlyOnboardingSceneKind
import chat.inly.messenger.designsystem.components.content.InlyProgressIndicator
import chat.inly.messenger.designsystem.components.content.InlyQrCode
import chat.inly.messenger.designsystem.components.content.InlyResultRow
import chat.inly.messenger.designsystem.components.content.InlyResultRowButton
import chat.inly.messenger.designsystem.components.controls.InlyDestructiveFormRow
import chat.inly.messenger.designsystem.components.controls.InlyDropdownMenu
import chat.inly.messenger.designsystem.components.controls.InlyFormLinkRow
import chat.inly.messenger.designsystem.components.controls.InlyMenuItem
import chat.inly.messenger.designsystem.components.controls.InlyPickerRow
import chat.inly.messenger.designsystem.components.controls.InlySecureField
import chat.inly.messenger.designsystem.components.controls.InlySegmentedPicker
import chat.inly.messenger.designsystem.components.controls.InlySliderRow
import chat.inly.messenger.designsystem.components.controls.InlySwitchRow
import chat.inly.messenger.designsystem.components.controls.InlyTextField
import chat.inly.messenger.designsystem.components.controls.InlyUrlField
import chat.inly.messenger.designsystem.components.labels.InlyBadge
import chat.inly.messenger.designsystem.components.labels.InlyChip
import chat.inly.messenger.designsystem.components.labels.InlySourceChip
import chat.inly.messenger.designsystem.components.layout.InlyBottomBar
import chat.inly.messenger.designsystem.components.layout.InlyBottomBarItem
import chat.inly.messenger.designsystem.components.layout.InlyPager
import chat.inly.messenger.designsystem.components.layout.InlyScreenScaffold
import chat.inly.messenger.designsystem.components.text.InlyHeroTitle
import chat.inly.messenger.designsystem.components.text.InlyHintKind
import chat.inly.messenger.designsystem.components.text.InlyHintText
import chat.inly.messenger.designsystem.components.text.InlyKeyValueRow
import chat.inly.messenger.designsystem.components.text.InlyOverlineHeader
import chat.inly.messenger.designsystem.components.text.InlyStatusKind
import chat.inly.messenger.designsystem.components.text.InlyStatusText
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyColors
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlyRadius
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.designsystem.tokens.InlyTextStyle
import chat.inly.messenger.designsystem.tokens.InlyTone
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList

/** Заголовок каталога — имя кита. */
private const val KIT_TITLE = "Sova kit"

/** Образцов цвета в ряду. */
private const val COLOR_COLUMNS = 3

/** Иконок в ряду. */
private const val ICON_COLUMNS = 8

/** Значение ползунка в образце каталога. */
private const val GALLERY_GAIN = 0.12f

/** Верхняя граница ползунка в образце каталога. */
private const val GALLERY_MAX_GAIN = 0.5f

/** Адрес-заглушка для ссылок каталога. */
private const val SAMPLE_URL = "https://example.com"

/** Остаток токенов в образцах баннера и значений. */
private const val SAMPLE_TOKENS = 5

/** Доли заполнения полосы остатка: обычная и низкая. */
private const val SAMPLE_FRACTION = 0.6f

/** Низкая доля заполнения полосы остатка. */
private const val SAMPLE_FRACTION_LOW = 0.05f

/** Имя образца раздела «People & QR». */
private const val SAMPLE_NAME = "Anna"

/** Инициалы образца. */
private const val SAMPLE_INITIALS = "A"

/** Язык образца. */
private const val SAMPLE_LANGUAGE = "es"

/** Ссылка приглашения образца. */
private const val SAMPLE_INVITE_URL = "https://inly.chat/c/7K2M9QXA"

/** Уровень микрофона в образце индикатора. */
private const val SAMPLE_LEVEL = 0.55f

/** Каталог кита «Sova»: все токены и компоненты одним прокручиваемым экраном. */
@Composable
public fun InlyKitGallery(modifier: Modifier = Modifier) {
    InlyScreenScaffold(modifier = modifier) {
        InlyHeroTitle(title = KIT_TITLE)
        Section(title = "Colors") { ColorGrid() }
        Section(title = "Typography") { Typography() }
        Section(title = "Spacing · Radius") { Metrics() }
        Section(title = "Icons") { IconGrid() }
        Section(title = "Mark · Orb") { Marks() }
        Section(title = "Buttons") { Buttons() }
        Section(title = "Labels & text") { Labels() }
        Section(title = "Cards & content") { Cards() }
        Section(title = "Rows & banners") { Rows() }
        Section(title = "People & QR") { People() }
        Section(title = "Chat") { ChatSamples() }
        Section(title = "Controls") { Controls() }
        Section(title = "Onboarding") { Scenes() }
        Section(title = "Pager") { Pager() }
        Section(title = "Bottom bar") { BottomBar() }
    }
}

/** Раздел каталога: надзаголовок и содержимое столбцом. */
@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(InlySpacing.m)) {
        InlyOverlineHeader(title = title)
        content()
    }
}

/** Все цвета палитры с именами токенов. */
private fun colorSamples(colors: InlyColors) = listOf(
    "accent" to colors.accent,
    "screenBackground" to colors.screenBackground,
    "onAccent" to colors.onAccent,
    "onAccentDeep" to colors.onAccentDeep,
    "languageUser" to colors.languageUser,
    "languageOther" to colors.languageOther,
    "surfaceCard" to colors.surfaceCard,
    "surfaceCardStroke" to colors.surfaceCardStroke,
    "controlFill" to colors.controlFill,
    "progressTrack" to colors.progressTrack,
    "levelMeterInactive" to colors.levelMeterInactive,
    "wordmark" to colors.wordmark,
    "selectionStroke" to colors.selectionStroke,
    "illustrationDevice" to colors.illustrationDevice,
    "textPrimary" to colors.textPrimary,
    "textSecondary" to colors.textSecondary,
    "warning" to colors.warning,
    "error" to colors.error,
)

/** Образцы цветов на фоне экрана с именами токенов, по три в ряд. */
@Composable
private fun ColorGrid() {
    // Палитра темы: из неё и образцы, и обводка образца.
    val colors = InlyTheme.colors
    colorSamples(colors).chunked(COLOR_COLUMNS).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(InlySpacing.m)) {
            row.forEach { (name, color) ->
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(InlySpacing.xxs)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(InlySize.phaseSymbolFrame)
                            .background(color = color, shape = InlyRadius.languageChipShape)
                            .border(InlySize.hairline, colors.surfaceCardStroke, InlyRadius.languageChipShape),
                    )
                    InlyHintText(text = name, kind = InlyHintKind.META)
                }
            }
            // Неполный последний ряд: пустые ячейки держат ширину образцов.
            repeat(COLOR_COLUMNS - row.size) { Spacer(modifier = Modifier.weight(1f)) }
        }
    }
}

/** Каждый стиль текста своим именем. */
@Composable
private fun Typography() {
    InlyTextStyle.entries.forEach { style ->
        InlyText(text = style.name, style = InlyTheme.typography.style(style))
    }
}

/** Отступы полосками и радиусы образцами. */
@Composable
private fun Metrics() {
    // Цвет акцента: полоски отступов и рамки радиусов.
    val accent = InlyTheme.colors.accent
    // Шкала отступов с именами.
    val spacings = listOf(
        "xxxs" to InlySpacing.xxxs,
        "xxs" to InlySpacing.xxs,
        "xs" to InlySpacing.xs,
        "s" to InlySpacing.s,
        "sm" to InlySpacing.sm,
        "m" to InlySpacing.m,
        "ml" to InlySpacing.ml,
        "l" to InlySpacing.l,
        "xl" to InlySpacing.xl,
        "xxl" to InlySpacing.xxl,
        "xxxl" to InlySpacing.xxxl,
        "screen" to InlySpacing.screen,
    )
    spacings.forEach { (name, value) ->
        Row(
            horizontalArrangement = Arrangement.spacedBy(InlySpacing.s),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Подпись образца: имя токена и его значение в dp.
            val label = "$name ${value.value.toInt()}"
            Box(modifier = Modifier.size(width = value, height = InlySpacing.s).background(accent))
            InlyHintText(text = label, kind = InlyHintKind.META)
        }
    }
    // Радиусы с именами.
    val radii = listOf(
        "languageChip" to InlyRadius.languageChip,
        "capture" to InlyRadius.capture,
        "banner" to InlyRadius.banner,
        "card" to InlyRadius.card,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(InlySpacing.m)) {
        radii.forEach { (name, radius) ->
            Column(
                verticalArrangement = Arrangement.spacedBy(InlySpacing.xxs),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .size(InlySize.illustrationBadge)
                        .border(InlySize.hairline, accent, RoundedCornerShape(radius)),
                )
                InlyHintText(text = name, kind = InlyHintKind.META)
            }
        }
    }
}

/** Все иконки кита сеткой. */
@Composable
private fun IconGrid() {
    InlyIcon.entries.chunked(ICON_COLUMNS).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(InlySpacing.m)) {
            row.forEach { icon ->
                InlyIconImage(icon = icon, contentDescription = null, tint = InlyTheme.colors.accent)
            }
        }
    }
}

/** Знак Inly в двух размерах и шар разговора. */
@Composable
private fun Marks() {
    Row(horizontalArrangement = Arrangement.spacedBy(InlySpacing.s)) {
        InlyMark(size = InlySize.markHeader)
        InlyMark(size = InlySize.markIllustration)
        InlyMark(size = InlySize.markIllustration, color = InlyTheme.colors.textPrimary)
        InlyOrb(size = InlySize.markIllustration)
    }
}

/** Все кнопки: главная четырёх размеров, остановки, второстепенная, тихая, кнопки-иконки. */
@Composable
private fun Buttons() {
    InlyPrimaryButton(
        title = stringResource(R.string.chat_list_newChat),
        onClick = {},
        icon = InlyIcon.START,
    )
    InlyDestructiveButton(title = stringResource(R.string.common_action_delete), onClick = {}, icon = InlyIcon.STOP)
    InlyPrimaryButton(title = stringResource(R.string.common_action_done), onClick = {}, size = InlyButtonSize.WIDE)
    InlyPrimaryButton(title = stringResource(R.string.common_action_next), onClick = {}, size = InlyButtonSize.TALL)
    InlyPrimaryButton(title = stringResource(R.string.common_action_next), onClick = {}, enabled = false)
    Row(horizontalArrangement = Arrangement.spacedBy(InlySpacing.m), verticalAlignment = Alignment.CenterVertically) {
        InlyPrimaryButton(
            title = stringResource(R.string.paywall_pack_bonus, SAMPLE_TOKENS),
            onClick = {},
            size = InlyButtonSize.COMPACT,
        )
        InlySecondaryButton(title = stringResource(R.string.settings_calls_header), onClick = {})
        InlyQuietButton(title = stringResource(R.string.common_action_hide), onClick = {})
    }
    InlySecondaryButton(
        title = stringResource(R.string.common_action_next),
        onClick = {},
        icon = InlyIcon.LOOK,
        fullWidth = true,
    )
    InlyQuietButton(title = stringResource(R.string.common_action_cancel), onClick = {}, fullWidth = true)
    Row(horizontalArrangement = Arrangement.spacedBy(InlySpacing.xl), verticalAlignment = Alignment.CenterVertically) {
        InlyIconButton(
            icon = InlyIcon.SETTINGS,
            contentDescription = stringResource(R.string.common_screen_settings),
            onClick = {},
        )
        InlyIconButton(
            icon = InlyIcon.SWAP_LANGUAGES,
            contentDescription = stringResource(R.string.common_action_close),
            onClick = {},
            style = InlyIconButtonStyle.BORDERED,
        )
        InlyIconButton(
            icon = InlyIcon.REMOVE_ITEM,
            contentDescription = stringResource(R.string.common_action_delete),
            onClick = {},
            style = InlyIconButtonStyle.MUTED,
        )
    }
}

/** Метки и текстовые компоненты. */
@Composable
private fun Labels() {
    Row(horizontalArrangement = Arrangement.spacedBy(InlySpacing.s), verticalAlignment = Alignment.CenterVertically) {
        InlyBadge(title = stringResource(R.string.chat_status_sent))
        InlyChip(title = stringResource(R.string.paywall_pack_badge_popular))
        InlyChip(title = stringResource(R.string.chat_status_delivered), tone = InlyTone.ACCENT)
        InlySourceChip(
            title = stringResource(R.string.chat_attach_kindPhoto),
            onClickLabel = stringResource(R.string.common_action_next),
            onClick = {},
        )
    }
    InlyHeroTitle(
        title = stringResource(R.string.chat_list_title),
        subtitle = stringResource(R.string.settings_profile_header),
    ) {
        InlyStatusText(text = stringResource(R.string.chat_status_delivered), kind = InlyStatusKind.OK)
    }
    InlyStatusText(text = stringResource(R.string.chat_status_failed), kind = InlyStatusKind.WARNING)
    InlyStatusText(text = stringResource(R.string.chat_status_sending))
    InlyHintText(text = stringResource(R.string.chat_search_prompt))
    InlyHintText(text = stringResource(R.string.settings_storage_footer), kind = InlyHintKind.META)
    InlyIconTextRow(icon = InlyIcon.RETENTION, text = stringResource(R.string.settings_storage_title))
}

/** Карточки: маршрут, секция с полосами и индикатором, ошибки. */
@Composable
private fun Cards() {
    InlyCard(spacing = InlySpacing.ml) {
        InlyCardHeader(title = stringResource(R.string.settings_calls_header), icon = InlyIcon.HEADSET) {
            InlyIconButton(
                icon = InlyIcon.REFRESH,
                contentDescription = stringResource(R.string.common_action_dismissError_accessibility),
                onClick = {},
            )
        }
        InlyKeyValueRow(
            key = stringResource(R.string.settings_notifications_header),
            value = stringResource(R.string.settings_notifications_tips),
        )
        InlyKeyValueRow(
            key = stringResource(R.string.settings_appearance_header),
            value = stringResource(R.string.settings_calls_header),
        )
    }
    InlyCard {
        InlyOverlineHeader(title = stringResource(R.string.settings_notifications_header)) {
            InlyQuietButton(
                title = stringResource(R.string.common_action_close),
                onClick = {},
                style = InlyTheme.typography.caption,
            )
        }
        InlyMeterBar(fraction = SAMPLE_FRACTION)
        InlyMeterBar(fraction = SAMPLE_FRACTION_LOW, isWarning = true)
        InlyProgressIndicator()
        Row(
            horizontalArrangement = Arrangement.spacedBy(InlySpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            InlyLevelMeter(level = SAMPLE_LEVEL)
            InlyText(
                text = stringResource(R.string.chat_status_sending),
                style = InlyTheme.typography.subheadlineEmphasized,
            )
        }
    }
    InlyErrorCard(message = stringResource(R.string.common_error_microphoneDenied)) {
        InlySecondaryButton(title = stringResource(R.string.settings_calls_header), onClick = {})
        InlyQuietButton(title = stringResource(R.string.common_action_hide), onClick = {})
    }
    InlyErrorCard(
        message = stringResource(R.string.common_error_noInternet),
        dismissLabel = stringResource(R.string.common_action_dismissError_accessibility),
        onDismiss = {},
    )
}

/** Люди: аватары, строка контакта, QR-код приглашения (блок D паритета). */
@Composable
private fun People() {
    Row(horizontalArrangement = Arrangement.spacedBy(InlySpacing.m)) {
        InlyAvatar(initials = SAMPLE_INITIALS)
        InlyAvatar(initials = "")
        InlyAvatar(initials = SAMPLE_INITIALS, size = InlySize.avatarLarge)
    }
    InlyContactRow(title = SAMPLE_NAME, subtitle = SAMPLE_LANGUAGE, initials = SAMPLE_INITIALS, onClick = {})
    InlyQrCode(text = SAMPLE_INVITE_URL, contentDescription = stringResource(R.string.invite_myQR_label))
}

/** Баннер, строки результатов и юридические ссылки. */
@Composable
private fun Rows() {
    // Остаток токенов образца: «5 токенов» в нужной форме языка.
    val tokens = pluralStringResource(R.plurals.wallet_tokens, SAMPLE_TOKENS, SAMPLE_TOKENS)
    InlyInlineBanner(
        icon = InlyIcon.LOW_BALANCE,
        message = stringResource(R.string.paywall_reason_lowBalance, tokens),
        actionTitle = stringResource(R.string.paywall_action_topUp),
        onClick = {},
    )
    InlyResultRow(
        title = stringResource(R.string.chat_list_title),
        icon = InlyIcon.PLACES,
        detail = stringResource(R.string.chat_list_archiveTitle),
        value = tokens,
        button = InlyResultRowButton(
            icon = InlyIcon.DIRECTIONS,
            label = stringResource(R.string.common_action_next),
            onClick = {},
        ),
    )
    InlyResultRow(
        title = stringResource(R.string.chat_attach_kindPhoto),
        button = InlyResultRowButton(
            icon = InlyIcon.LINK,
            label = stringResource(R.string.common_action_next),
            onClick = {},
        ),
        buttonStyle = InlyIconButtonStyle.PLAIN,
    )
    InlyLegalLinks(
        links = persistentListOf(
            InlyLegalLink(title = stringResource(R.string.common_link_privacy), url = SAMPLE_URL),
            InlyLegalLink(title = stringResource(R.string.common_link_terms), url = SAMPLE_URL),
        ),
    )
}

/** Элементы управления: выбор, переключатель, поля, строки формы. */
@Composable
private fun Controls() {
    // Состояние образцов: выбранная чувствительность, переключатель, тексты полей.
    var sensitivity by remember { mutableStateOf(GallerySensitivity.MEDIUM) }
    var enabled by remember { mutableStateOf(true) }
    var gain by remember { mutableFloatStateOf(GALLERY_GAIN) }
    var secret by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    // Меню образца открыто.
    var menuOpen by remember { mutableStateOf(false) }
    InlySegmentedPicker(
        title = stringResource(R.string.settings_notifications_tips),
        options = GallerySensitivity.entries.toImmutableList(),
        selected = sensitivity,
        onSelect = { sensitivity = it },
    ) { option -> option.name }
    InlySwitchRow(
        title = stringResource(R.string.settings_messages_header),
        checked = enabled,
        onCheckedChange = { enabled = it },
        subtitle = stringResource(R.string.settings_notifications_footer),
    )
    InlySliderRow(
        title = stringResource(R.string.settings_appearance_header),
        icon = InlyIcon.SPEAKER,
        value = gain,
        valueRange = 0f..GALLERY_MAX_GAIN,
        onValueChange = { gain = it },
        subtitle = stringResource(R.string.settings_appearance_system_title),
    )
    InlySecureField(value = secret, onValueChange = { secret = it }, placeholder = "sk-…")
    InlyUrlField(value = address, onValueChange = { address = it }, placeholder = SAMPLE_URL)
    PickerAndDialog()
    InlyFormLinkRow(title = stringResource(R.string.common_screen_settings), icon = InlyIcon.GUIDE, onClick = {})
    InlyFormLinkRow(title = stringResource(R.string.common_link_privacy), icon = InlyIcon.PRIVACY, url = SAMPLE_URL)
    InlyDestructiveFormRow(
        title = stringResource(R.string.common_action_delete),
        icon = InlyIcon.DELETE,
        onClick = {},
    )
    Box {
        InlyFormLinkRow(
            title = stringResource(R.string.common_action_next),
            icon = InlyIcon.CHEVRON,
            onClick = { menuOpen = true },
        )
        InlyDropdownMenu(
            expanded = menuOpen,
            onDismiss = { menuOpen = false },
            items = persistentListOf(
                InlyMenuItem(title = stringResource(R.string.common_speaker_you), onClick = {}, checked = true),
                InlyMenuItem(title = stringResource(R.string.common_speaker_other), onClick = {}),
            ),
        )
    }
}

/** Элементы Фазы 6а: поле текста, строка выбора и окно подтверждения. */
@Composable
private fun PickerAndDialog() {
    // Город образца и открытое окно подтверждения.
    var city by remember { mutableStateOf("") }
    var dialogOpen by remember { mutableStateOf(false) }
    InlyTextField(value = city, onValueChange = { city = it }, placeholder = SAMPLE_URL)
    InlyPickerRow(
        title = stringResource(R.string.settings_appearance_header),
        icon = InlyIcon.DIRECTIONS,
        value = stringResource(R.string.settings_appearance_system_title),
        items = persistentListOf(
            InlyMenuItem(
                title = stringResource(R.string.settings_appearance_system_title),
                onClick = {},
                checked = true,
            ),
        ),
    )
    InlyFormLinkRow(
        title = stringResource(R.string.common_action_delete),
        icon = InlyIcon.DELETE,
        onClick = { dialogOpen = true },
    )
    if (dialogOpen) {
        InlyConfirmDialog(
            title = stringResource(R.string.chat_delete_title),
            message = stringResource(R.string.chat_list_deleteConfirm),
            confirmTitle = stringResource(R.string.common_action_delete),
            dismissTitle = stringResource(R.string.common_action_cancel),
            onConfirm = { dialogOpen = false },
            onDismiss = { dialogOpen = false },
            destructive = true,
        )
    }
}

/** Все сцены онбординга в уменьшенном размере, по две в ряд. */
@Composable
private fun Scenes() {
    InlyOnboardingSceneKind.entries.chunked(2).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(InlySpacing.m)) {
            row.forEach { scene ->
                InlyOnboardingArtwork(scene = scene, side = InlySize.illustrationMin - InlySpacing.pageDotsInset)
            }
        }
    }
}

/** Листалка страниц с точками: страницы — заголовки онбординга. */
@Composable
private fun Pager() {
    // Текущая страница образца.
    var page by remember { mutableIntStateOf(0) }
    // Заголовки страниц образца.
    val titles = listOf(
        R.string.onboarding_people_title,
        R.string.onboarding_invite_title,
        R.string.onboarding_privacy_title,
    )
    InlyPager(
        pageCount = titles.size,
        currentPage = page,
        onPageChange = { page = it },
        modifier = Modifier.height(InlySize.illustrationMin),
    ) { index, _ ->
        InlyText(
            text = stringResource(titles[index]),
            modifier = Modifier.fillMaxWidth(),
            style = InlyTheme.typography.pageTitle,
            textAlign = TextAlign.Center,
        )
    }
}

/** Нижняя панель вкладок с переключением. */
@Composable
private fun BottomBar() {
    // Выбранная вкладка образца.
    var selected by remember { mutableIntStateOf(0) }
    InlyBottomBar(
        items = persistentListOf(
            InlyBottomBarItem(icon = InlyIcon.TAB_CONVERSATION, label = stringResource(R.string.chat_list_title)),
            InlyBottomBarItem(icon = InlyIcon.SETTINGS, label = stringResource(R.string.common_screen_settings)),
            InlyBottomBarItem(icon = InlyIcon.TAB_BALANCE, label = stringResource(R.string.common_balance_title)),
        ),
        selectedIndex = selected,
        onSelect = { selected = it },
    )
}

@InlyPreviews
@Composable
private fun InlyKitGalleryPreview() {
    InlyTheme {
        InlyKitGallery()
    }
}
