/*
 * SettingsAppearanceSection.kt
 * Inly Android · Настройки · Подвью
 *
 * Что делает: раздел «Оформление»: выбор темы «Системная / Светлая / Тёмная».
 * Зачем: владелец, 16.10 iOS — светлая тема по выбору, а не только по системе; приложение перекрашивается сразу.
 * Связи: InlyOverlineHeader, InlyCard, InlySegmentedPicker (кит), AppAppearanceDisplay, TestTags; родитель —
 * SettingsContent. Аналог на iOS — SettingsAppearanceSection.swift.
 */

package chat.inly.messenger.features.settings.views

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import chat.inly.messenger.core.R
import chat.inly.messenger.core.contracts.TestTags
import chat.inly.messenger.designsystem.components.communication.InlyMessageBubble
import chat.inly.messenger.designsystem.components.content.InlyCard
import chat.inly.messenger.designsystem.components.controls.InlyChoiceList
import chat.inly.messenger.designsystem.components.controls.InlySegmentedPicker
import chat.inly.messenger.designsystem.components.controls.InlySwitchRow
import chat.inly.messenger.designsystem.components.text.InlyOverlineHeader
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.text.resolve
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.features.settings.presentation.title
import chat.inly.messenger.services.settings.AppAppearance
import chat.inly.messenger.services.settings.ReadingSettings
import chat.inly.messenger.services.settings.ReadingTextSize
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList

/** Варианты по порядку выбора, как на iOS. */
private val OPTIONS: ImmutableList<AppAppearance> = AppAppearance.entries.toImmutableList()

/** Размеры текста. */
private val SIZES: ImmutableList<ReadingTextSize> = ReadingTextSize.entries.toImmutableList()

/** Раздел «Оформление»: выбранная тема [appearance]; [onChange] — выбрана другая; [simpleMode] — «Простой режим». */
@Composable
internal fun SettingsAppearanceSection(
    appearance: AppAppearance,
    onChange: (AppAppearance) -> Unit,
    modifier: Modifier = Modifier,
    reading: ReadingSettings = ReadingSettings(),
    onReading: (ReadingSettings) -> Unit = {},
    simpleMode: Boolean = false,
    simpleModeEnabled: Boolean = true,
    onSimpleMode: (Boolean) -> Unit = {},
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(InlySpacing.s)) {
        InlyOverlineHeader(title = stringResource(R.string.settings_appearance_header))
        InlyCard {
            InlySegmentedPicker(
                title = stringResource(R.string.settings_appearance_picker),
                options = OPTIONS,
                selected = appearance,
                onSelect = onChange,
                modifier = Modifier.testTag(TestTags.APPEARANCE_PICKER),
            ) { option -> option.title().resolve() }
            ReadingRows(reading, onReading)
            InlySwitchRow(
                title = stringResource(R.string.simple_mode),
                subtitle = stringResource(R.string.simple_hint),
                checked = simpleMode,
                enabled = simpleModeEnabled,
                onCheckedChange = onSimpleMode,
            )
        }
    }
}

/** Режим чтения (C-0126, ADR-116): размер текста с образцом, контраст, жирный текст. */
@Composable
private fun ReadingRows(reading: ReadingSettings, onChange: (ReadingSettings) -> Unit) {
    // Образец в пузыре: выбор виден сразу, не выходя из настроек.
    InlyText(text = stringResource(R.string.settings_reading_size))
    InlyMessageBubble(text = stringResource(R.string.settings_reading_sample), meta = SAMPLE_TIME, isMine = true)
    // Крупный текст раздвигает экран: выбранный размер остаётся на виду.
    val requester = remember { BringIntoViewRequester() }
    var shown by remember { mutableStateOf(reading) }
    LaunchedEffect(reading) {
        if (shown != reading) requester.bringIntoView()
        shown = reading
    }
    // Список, а не сегменты: «Очень крупный» крупным шрифтом в треть строки не помещается.
    InlyChoiceList(
        title = stringResource(R.string.settings_reading_size),
        options = SIZES,
        selected = reading.textSize,
        onSelect = { onChange(reading.copy(textSize = it)) },
        modifier = Modifier.bringIntoViewRequester(requester),
    ) { size -> stringResource(size.title()) }
    InlySwitchRow(
        title = stringResource(R.string.settings_reading_contrast),
        subtitle = stringResource(R.string.settings_reading_contrast_hint),
        checked = reading.highContrast,
        onCheckedChange = { onChange(reading.copy(highContrast = it)) },
    )
    InlySwitchRow(
        title = stringResource(R.string.settings_reading_bold),
        checked = reading.boldText,
        onCheckedChange = { onChange(reading.copy(boldText = it)) },
    )
}

/** Время в образце пузыря. */
private const val SAMPLE_TIME = "18:30"

/** Подпись размера. */
private fun ReadingTextSize.title(): Int = when (this) {
    ReadingTextSize.SYSTEM -> R.string.settings_reading_size_system
    ReadingTextSize.LARGE -> R.string.settings_reading_size_large
    ReadingTextSize.HUGE -> R.string.settings_reading_size_huge
}

@InlyPreviews
@Composable
private fun SettingsAppearanceSectionPreview() {
    // Выбранная тема превью: переключается касанием.
    var appearance by remember { mutableStateOf(AppAppearance.SYSTEM) }
    InlyPreviewSurface {
        SettingsAppearanceSection(appearance = appearance, onChange = { appearance = it })
        SettingsAppearanceSection(appearance = AppAppearance.DARK, onChange = {})
    }
}
