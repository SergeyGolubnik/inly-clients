/*
 * ChatScheduledSheet.kt
 * Inly Android · Features · Общение · Чат · Вид
 *
 * Что делает: лист «Запланированные сообщения»: строки отложенных — начало текста и «Отправится 9 дек., 21:00»;
 * у строки меню из трёх действий: «Отправить сейчас» (`reschedule` на `null`), «Изменить время», «Удалить».
 * Зачем: отложенные не стоят в ленте (ADR-076 п.7), поэтому единственное место, где их видно и можно поправить, — этот
 * список; удаление до отправки — прежнее «удалить у всех», собеседник ничего не узнает (ADR-076 п.5).
 * Связи: ChatUiState.scheduled/scheduledList, ChatComposerActions, ChatScreen; кит — InlyBottomSheet, InlyText,
 * InlyIconButton, InlyDropdownMenu, InlyMenuItem; дата и время — ChatFormat. Аналог на iOS — C-0069 Ф5.
 */

package chat.inly.messenger.features.communication.chat.views

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.designsystem.components.buttons.InlyIconButton
import chat.inly.messenger.designsystem.components.content.InlyIconImage
import chat.inly.messenger.designsystem.components.controls.InlyDropdownMenu
import chat.inly.messenger.designsystem.components.controls.InlyMenuItem
import chat.inly.messenger.designsystem.components.layout.InlyBottomSheet
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.text.resolve
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.features.communication.chat.ChatUiState
import chat.inly.messenger.features.communication.chat.presentation.ChatFormat
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import java.time.LocalDate
import java.time.ZoneId
import java.time.chrono.IsoChronology
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.format.FormatStyle
import java.util.Locale

/** Сколько строк видно сразу: дальше список прокручивается, лист не растёт во весь экран. */
private const val LIST_ROWS = 8

/** Разделитель даты и времени в подписи: «9 дек.», затем «21:00». */
private const val DATE_TIME_SEPARATOR = ", "

/** Год в шаблоне даты: сам знак `y`, следом его слово в кавычках или иероглиф года и знаки после. */
private val YEAR = Regex("y+(?:'[^']*'|[年년])?[\\s.,/-]*")

/** Лишние пробелы, оставшиеся от убранного года. */
private val SPACES = Regex("\\s+")

/**
 * Лист отложенных [items]; действия строк уходят в [actions], [onDismiss] закрывает лист.
 * Список опустел (отправили или удалили всё) — лист закрывается сам.
 */
@Composable
internal fun ChatScheduledSheet(
    items: ImmutableList<ChatUiState.ScheduledItem>,
    actions: ChatComposerActions,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(items.isEmpty()) { if (items.isEmpty()) onDismiss() }
    if (items.isEmpty()) return
    InlyBottomSheet(
        title = stringResource(R.string.chat_scheduled_title),
        onDismiss = onDismiss,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .heightIn(max = InlySize.formRow * LIST_ROWS)
                .verticalScroll(rememberScrollState()),
        ) {
            items.forEach { item -> ScheduledRow(item = item, actions = actions) }
        }
    }
}

/** Строка отложенного: текст, «Отправится …» и меню действий. */
@Composable
private fun ScheduledRow(item: ChatUiState.ScheduledItem, actions: ChatComposerActions) {
    // Меню действий строки открыто.
    var expanded by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = InlySpacing.s),
        horizontalArrangement = Arrangement.spacedBy(InlySpacing.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        InlyIconImage(icon = InlyIcon.CALENDAR, contentDescription = null, tint = InlyTheme.colors.accent)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(InlySpacing.xxs),
        ) {
            InlyText(text = item.text.resolve(), maxLines = 2)
            InlyText(
                text = stringResource(R.string.chat_scheduled_at, scheduledAt(item.deliverAt)),
                style = InlyTheme.typography.caption,
                color = InlyTheme.colors.textSecondary,
                maxLines = 1,
            )
        }
        InlyIconButton(
            icon = InlyIcon.MORE,
            contentDescription = stringResource(R.string.chat_menu_more),
            onClick = { expanded = true },
        )
        InlyDropdownMenu(
            expanded = expanded,
            onDismiss = { expanded = false },
            items = rowMenu(item, actions, onDismiss = { expanded = false }),
        )
    }
}

/** Пункты меню строки: «Отправить сейчас», «Изменить время», «Удалить» (ADR-076 п.7). */
@Composable
private fun rowMenu(
    item: ChatUiState.ScheduledItem,
    actions: ChatComposerActions,
    onDismiss: () -> Unit,
): ImmutableList<InlyMenuItem> = buildList {
    add(
        InlyMenuItem(
            title = stringResource(R.string.chat_scheduled_send_now),
            onClick = {
                onDismiss()
                actions.onScheduledSendNow(item.id)
            },
        ),
    )
    add(
        InlyMenuItem(
            title = stringResource(R.string.chat_scheduled_change_time),
            onClick = {
                onDismiss()
                actions.onScheduledChangeTime(item.id)
            },
        ),
    )
    add(
        InlyMenuItem(
            title = stringResource(R.string.chat_scheduled_delete),
            onClick = {
                onDismiss()
                actions.onScheduledDelete(item.id)
            },
        ),
    )
}.toImmutableList()

/** «9 дек., 21:00»: дата и время отправки [deliverAt] по языку и поясу телефона. */
private fun scheduledAt(deliverAt: Long): String {
    // Пояс и язык телефона на момент показа.
    val zone = ZoneId.systemDefault()
    val locale = Locale.getDefault()
    // Дата без года и время по языку: «9 дек., 21:00».
    val date = dateOf(ChatFormat.day(deliverAt, zone), locale)
    return date + DATE_TIME_SEPARATOR + ChatFormat.time(deliverAt, locale, zone)
}

/** Дата [day] коротким форматом языка [locale] без года — так же, как заголовок дня в ленте. */
private fun dateOf(day: LocalDate, locale: Locale): String {
    // Шаблон средней даты языка («d MMM y», «MMM d, y»).
    val pattern = DateTimeFormatterBuilder.getLocalizedDateTimePattern(
        FormatStyle.MEDIUM,
        null,
        IsoChronology.INSTANCE,
        locale,
    )
    // Тот же шаблон без года и без знаков, оставшихся вокруг него.
    val withoutYear = YEAR.replace(pattern, "").replace(SPACES, " ").trim(' ', ',', '.', '/', '-')
    return DateTimeFormatter.ofPattern(withoutYear, locale).format(day)
}

@InlyPreviews
@Composable
private fun ChatScheduledSheetPreview() {
    // Два отложенных сообщения: текст и вложение, время — образец.
    val items = persistentListOf(
        ChatUiState.ScheduledItem("m1", UiText.Res(R.string.chat_schedule_hint), 1_800_000_000L),
        ChatUiState.ScheduledItem("m2", UiText.Res(R.string.chat_scheduled_title), 1_800_090_000L),
    )
    InlyTheme {
        ChatScheduledSheet(items = items, actions = ChatComposerActions(), onDismiss = {})
    }
}
