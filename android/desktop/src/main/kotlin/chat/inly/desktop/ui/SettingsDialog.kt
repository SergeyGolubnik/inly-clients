/*
 * SettingsDialog.kt
 * Inly · Десктоп · Настройки
 *
 * Что делает: окно «Настройки» десктопа: имя в профиле, своё фото (выбрать, убрать), тема (системная, светлая,
 * тёмная), «Загрузить историю с телефона» (C-0042), адрес сервера только для чтения, версия и «Скачать» новой
 * (C-0027 Ф6) и «Удалить мои данные» с подтверждением. Разделы прокручиваются: их больше, чем высота окна.
 * Зачем: у десктопа нет отдельного экрана настроек, как на телефоне, — хватает окна 520 × 700 поверх чатов;
 * содержимое вынесено в SettingsContent без состояния, чтобы его рисовал тест кадров.
 * Связи: открывает DesktopApp (кнопка «Настройки» и меню окна «Inly» → «Настройки…»), данные и колбэки даёт
 * DesktopAppState; строки — DesktopStrings; образец разделов — Android features/settings/views (только смотрели).
 */
package chat.inly.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindow
import androidx.compose.ui.window.rememberDialogState
import chat.inly.desktop.InlyDesktop
import chat.inly.messenger.designsystem.tokens.InlyRadius
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.designsystem.tokens.InlyTextStyle
import chat.inly.messenger.services.communication.CommunicationPreferences
import chat.inly.messenger.services.settings.AppAppearance
import chat.inly.messenger.services.settings.ReadingSettings
import chat.inly.messenger.services.settings.ReadingTextSize
import java.awt.FileDialog
import java.awt.Frame
import java.io.File

/** Ширина окна настроек, dp: две колонки кнопок темы и поле имени укладываются без прокрутки. */
private val SettingsWidth = 520.dp

/** Высота окна настроек, dp. */
private val SettingsHeight = 700.dp

/**
 * Окно «Настройки» поверх чатов: подписи и данные берёт из [state], закрывается по [onDismiss].
 */
@Composable
fun SettingsDialog(state: DesktopAppState, onDismiss: () -> Unit) {
    // Данные профиля, фото, темы и адреса сервера.
    val displayName by state.displayName.collectAsState()
    val photo by state.myPhoto.collectAsState()
    val appearance by state.appearance.collectAsState()
    val reading by state.reading.collectAsState()
    val prefs by state.chatPreferences.collectAsState()
    val serverUrl by state.serverUrl.collectAsState()
    // Новая версия: спрашивается при открытии окна (конфиг обновляется в фоне).
    val update = remember { state.desktopUpdate() }
    DialogWindow(
        onCloseRequest = onDismiss,
        title = DesktopStrings.settings,
        state = rememberDialogState(size = DpSize(SettingsWidth, SettingsHeight)),
    ) {
        SettingsContent(
            displayName = displayName,
            onDisplayNameChange = state::setDisplayName,
            hasPhoto = photo != null,
            onPickPhoto = { choosePhoto(state) },
            onRemovePhoto = state::removeMyPhoto,
            appearance = appearance,
            reading = reading,
            onReadingChange = state::setReading,
            simpleMode = prefs.simpleMode,
            onSimpleModeChange = state::setSimpleMode,
            onAppearanceChange = state::setAppearance,
            serverUrl = serverUrl,
            appVersion = state.appVersion,
            updateVersion = update?.version,
            onDownloadUpdate = { update?.let { state.openInBrowser(it.url) } },
            onRequestHistory = state::requestHistory,
            onErase = state::eraseAll,
            onClose = onDismiss,
        )
    }
}

/**
 * Содержимое настроек без окна и без состояния: всё приходит параметрами, поэтому его рисует и тест кадров.
 * [onPickPhoto] — выбрать файл фото, [onRemovePhoto] — убрать своё фото, [onErase] — стереть данные после
 * подтверждения, [onRequestHistory] — заново попросить телефон прислать историю (C-0042), [onClose] — закрыть окно.
 */
@Composable
fun SettingsContent(
    displayName: String,
    onDisplayNameChange: (String) -> Unit,
    hasPhoto: Boolean,
    onPickPhoto: () -> Unit,
    onRemovePhoto: () -> Unit,
    appearance: AppAppearance,
    onAppearanceChange: (AppAppearance) -> Unit,
    serverUrl: String,
    onErase: () -> Unit,
    appVersion: String = "",
    updateVersion: String? = null,
    onDownloadUpdate: () -> Unit = {},
    onRequestHistory: () -> Unit = {},
    onClose: () -> Unit,
    simpleMode: Boolean = false,
    onSimpleModeChange: (Boolean) -> Unit = {},
    reading: ReadingSettings = ReadingSettings(),
    onReadingChange: (ReadingSettings) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    // Палитра кита.
    val colors = InlyDesktop.colors
    // Подтверждение стирания: единственное состояние самой панели — открыт ли вопрос «Удалить всё?».
    var eraseAsked by remember { mutableStateOf(false) }
    Column(
        modifier = modifier.fillMaxSize().background(colors.screenBackground).padding(InlySpacing.screen),
        verticalArrangement = Arrangement.spacedBy(InlySpacing.l),
    ) {
        // Разделы: прокручиваются, если их больше, чем высота окна; кнопка «Закрыть» остаётся внизу.
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(InlySpacing.l),
        ) {
            Text(
                text = DesktopStrings.settings,
                style = InlyDesktop.typography.style(InlyTextStyle.SCREEN_TITLE),
                color = colors.textPrimary,
            )
            // Разделы — карточками, как формы настроек на телефоне (C-0063).
            SettingsCard(DesktopStrings.name) {
                BasicTextField(
                    value = displayName,
                    onValueChange = { value -> onDisplayNameChange(value.take(CommunicationPreferences.MAX_NAME_LENGTH)) },
                    singleLine = true,
                    textStyle = InlyDesktop.typography.style(InlyTextStyle.BODY).copy(color = colors.textPrimary),
                    cursorBrush = SolidColor(colors.accent),
                    modifier = Modifier.fillMaxWidth()
                        .background(colors.controlFill, InlyRadius.captureShape)
                        .padding(horizontal = InlySpacing.m, vertical = InlySpacing.sm)
                        .semantics { contentDescription = DesktopStrings.name },
                )
            }
            SettingsCard(DesktopStrings.profilePhoto) {
                Row(horizontalArrangement = Arrangement.spacedBy(InlySpacing.s), verticalAlignment = Alignment.CenterVertically) {
                    QuietButton(DesktopStrings.choosePhoto, colors.accent, onPickPhoto)
                    if (hasPhoto) QuietButton(DesktopStrings.remove, colors.error, onRemovePhoto)
                }
            }
            SettingsCard(DesktopStrings.theme) {
                // Сегменты одной капсулой: выбранный — карточкой поверх серой подложки.
                Row(
                    modifier = Modifier.fillMaxWidth().background(colors.controlFill, InlyRadius.capsule).padding(InlySpacing.xxs),
                ) {
                    ThemeChoice(DesktopStrings.themeSystem, AppAppearance.SYSTEM, appearance, onAppearanceChange, Modifier.weight(1f))
                    ThemeChoice(DesktopStrings.themeLight, AppAppearance.LIGHT, appearance, onAppearanceChange, Modifier.weight(1f))
                    ThemeChoice(DesktopStrings.themeDark, AppAppearance.DARK, appearance, onAppearanceChange, Modifier.weight(1f))
                }
                HorizontalDivider(thickness = InlySize.hairline, color = colors.surfaceCardStroke)
                SimpleModeToggle(simpleMode, onSimpleModeChange)
            }
            // Режим чтения (C-0126, ADR-116): размер, контраст, жирный текст — видны сразу во всём окне.
            SettingsCard(DesktopStrings.readingSize) {
                Row(
                    modifier = Modifier.fillMaxWidth().background(colors.controlFill, InlyRadius.capsule).padding(InlySpacing.xxs),
                ) {
                    val pick = { size: ReadingTextSize -> onReadingChange(reading.copy(textSize = size)) }
                    ThemeChoice(DesktopStrings.readingSystem, ReadingTextSize.SYSTEM, reading.textSize, pick, Modifier.weight(1f))
                    ThemeChoice(DesktopStrings.readingLarge, ReadingTextSize.LARGE, reading.textSize, pick, Modifier.weight(1f))
                    ThemeChoice(DesktopStrings.readingHuge, ReadingTextSize.HUGE, reading.textSize, pick, Modifier.weight(1f))
                }
                HorizontalDivider(thickness = InlySize.hairline, color = colors.surfaceCardStroke)
                ToggleRow(DesktopStrings.readingContrast, reading.highContrast) { onReadingChange(reading.copy(highContrast = it)) }
                ToggleRow(DesktopStrings.readingBold, reading.boldText) { onReadingChange(reading.copy(boldText = it)) }
            }
            // История с телефона (C-0042): телефон собирает пакет заново и присылает его на этот компьютер.
            SettingsCard(DesktopStrings.historySection) {
                QuietButton(DesktopStrings.historyReload, colors.accent, onRequestHistory)
                Text(
                    text = DesktopStrings.historyHint,
                    style = InlyDesktop.typography.style(InlyTextStyle.FOOTNOTE),
                    color = colors.textSecondary,
                )
            }
            SettingsCard(DesktopStrings.about) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = DesktopStrings.server,
                        style = InlyDesktop.typography.style(InlyTextStyle.BODY),
                        color = colors.textPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    SelectionContainer {
                        Text(serverUrl, style = InlyDesktop.typography.style(InlyTextStyle.BODY), color = colors.textSecondary)
                    }
                }
                HorizontalDivider(thickness = InlySize.hairline, color = colors.surfaceCardStroke)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = DesktopStrings.version,
                        style = InlyDesktop.typography.style(InlyTextStyle.BODY),
                        color = colors.textPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    Text(appVersion, style = InlyDesktop.typography.style(InlyTextStyle.BODY), color = colors.textSecondary)
                }
                if (updateVersion != null) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(InlySpacing.s)) {
                        Text(
                            text = DesktopStrings.updateAvailable(updateVersion),
                            style = InlyDesktop.typography.style(InlyTextStyle.FOOTNOTE),
                            color = colors.accent,
                            modifier = Modifier.weight(1f),
                        )
                        QuietButton(DesktopStrings.download, colors.accent, onDownloadUpdate)
                    }
                }
            }
            SettingsCard(null) {
                QuietButton(DesktopStrings.eraseData, colors.error) { eraseAsked = true }
            }
        }
        HorizontalDivider(thickness = InlySize.hairline, color = colors.surfaceCardStroke)
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Spacer(modifier = Modifier.weight(1f))
            Button(
                onClick = onClose,
                modifier = Modifier.heightIn(min = InlySize.buttonCompact),
                colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
            ) {
                Text(
                    text = DesktopStrings.close,
                    style = InlyDesktop.typography.style(InlyTextStyle.FOOTNOTE),
                )
            }
        }
    }
    if (eraseAsked) {
        // Вопрос стирания: пока «Удалить» не нажали, данные остаются на месте.
        AlertDialog(
            onDismissRequest = { eraseAsked = false },
            containerColor = colors.surfaceCard,
            title = {
                Text(
                    text = DesktopStrings.eraseData,
                    style = InlyDesktop.typography.style(InlyTextStyle.SHEET_TITLE),
                    color = colors.textPrimary,
                )
            },
            text = {
                Text(
                    text = DesktopStrings.eraseConfirm,
                    style = InlyDesktop.typography.style(InlyTextStyle.BODY),
                    color = colors.textPrimary,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    eraseAsked = false
                    onErase()
                }) {
                    Text(
                        text = DesktopStrings.erase,
                        style = InlyDesktop.typography.style(InlyTextStyle.FOOTNOTE_EMPHASIZED),
                        color = colors.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { eraseAsked = false }) {
                    Text(
                        text = DesktopStrings.cancel,
                        style = InlyDesktop.typography.style(InlyTextStyle.FOOTNOTE),
                        color = colors.textPrimary,
                    )
                }
            },
        )
    }
}

/** Сегмент темы: выбранный — карточкой с тенью-обводкой, остальные — прозрачные. */
@Composable
private fun <T> ThemeChoice(
    label: String,
    value: T,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Палитра кита.
    val colors = InlyDesktop.colors
    val isSelected = value == selected
    Box(
        modifier = modifier.heightIn(min = InlySize.buttonCompact - InlySpacing.s)
            .clip(InlyRadius.capsule)
            .background(if (isSelected) colors.surfaceCard else Color.Transparent)
            .clickable { onSelect(value) }
            .semantics { this.selected = isSelected },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = InlyDesktop.typography.style(if (isSelected) InlyTextStyle.FOOTNOTE_EMPHASIZED else InlyTextStyle.FOOTNOTE),
            color = colors.textPrimary,
            // Крупный текст (C-0126): длинная подпись переносится по центру сегмента.
            textAlign = TextAlign.Center,
        )
    }
}

/** Строка с переключателем: нажимается целиком. */
@Composable
private fun ToggleRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = InlyDesktop.typography.style(InlyTextStyle.BODY),
            color = InlyDesktop.colors.textPrimary,
            modifier = Modifier.weight(1f),
        )
        Switch(checked = checked, onCheckedChange = null)
    }
}

/** Карточка раздела: подпись [title] над ней (`null` — без подписи), содержимое на карточке кита. */
@Composable
private fun SettingsCard(title: String?, content: @Composable () -> Unit) {
    // Палитра кита.
    val colors = InlyDesktop.colors
    Column(verticalArrangement = Arrangement.spacedBy(InlySpacing.xs)) {
        if (title != null) SectionLabel(title)
        Column(
            modifier = Modifier.fillMaxWidth()
                .background(colors.surfaceCard, InlyRadius.bannerShape)
                .border(InlySize.hairline, colors.surfaceCardStroke, InlyRadius.bannerShape)
                .padding(InlySpacing.m),
            verticalArrangement = Arrangement.spacedBy(InlySpacing.s),
        ) { content() }
    }
}

/** Тихая кнопка настроек: текст цвета [color] без рамки. */
@Composable
private fun QuietButton(label: String, color: Color, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        modifier = Modifier.heightIn(min = InlySize.buttonCompact),
        contentPadding = PaddingValues(horizontal = InlySpacing.xs),
    ) {
        Text(text = label, style = InlyDesktop.typography.style(InlyTextStyle.BODY), color = color)
    }
}

/** Подпись раздела настроек: мелкая, вторичным цветом. */
@Composable
private fun SectionLabel(text: String) {
    // Палитра кита.
    val colors = InlyDesktop.colors
    Text(
        text = text,
        style = InlyDesktop.typography.style(InlyTextStyle.FOOTNOTE_EMPHASIZED),
        color = colors.textSecondary,
        modifier = Modifier.padding(start = InlySpacing.m),
    )
}

/** Системный выбор фото профиля: путь выбранного файла уходит в состояние. */
private fun choosePhoto(state: DesktopAppState) {
    val dialog = FileDialog(null as Frame?, DesktopStrings.choosePhoto, FileDialog.LOAD)
    dialog.isVisible = true
    val name = dialog.file ?: return
    state.setMyPhoto(File(dialog.directory, name).absolutePath)
}
