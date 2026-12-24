/*
 * ChatScheduleSheet.kt
 * Inly Android · Features · Общение · Чат · Вид
 *
 * Что делает: лист «Когда отправить?»: пояснение и быстрые варианты — «Сегодня в 21:00» (пока вечер не наступил),
 * «Завтра в 9:00» и «Выбрать дату и время»; своё время выбирается системными диалогами дня и часов. Тот же лист
 * служит для «Изменить время» своего отложенного.
 * Зачем: отложить сообщение можно долгим нажатием на «Отправить» (ADR-076 п.7); время — местное время телефона, наружу
 * уходят секунды Unix, поэтому серверу пояс не нужен (ADR-076 п.10).
 * Связи: ChatUiState.scheduleSheet, ChatComposer.onSchedulePick, ChatScreen; кит — InlyBottomSheet, InlyHintText,
 * InlyText, InlyQuietButton, InlyIconImage; время — ChatFormat. Аналог на iOS — лист «Отправить позже» (C-0069 Ф5).
 */

package chat.inly.messenger.features.communication.chat.views

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.buttons.InlyQuietButton
import chat.inly.messenger.designsystem.components.content.InlyIconImage
import chat.inly.messenger.designsystem.components.layout.InlyBottomSheet
import chat.inly.messenger.designsystem.components.text.InlyHintText
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.features.communication.chat.presentation.ChatFormat
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/** Час быстрого варианта «Сегодня»: вечерняя отправка в 21:00. */
private const val TODAY_HOUR = 21

/** Час, до которого (не включая) вариант «Сегодня в 21:00» ещё предлагается. */
private const val TODAY_LAST_HOUR = 20

/** Минута, до которой вариант «Сегодня в 21:00» ещё предлагается: сейчас раньше 20:59. */
private const val TODAY_LAST_MINUTE = 59

/** Час быстрого варианта «Завтра»: утро. */
private const val TOMORROW_HOUR = 9

/** Минута быстрых вариантов: ровно в начале часа. */
private const val EXACT_MINUTE = 0

/**
 * Лист выбора времени отправки (C-0069): [onPick] отдаёт время секундами Unix, [onDismiss] закрывает лист без отправки.
 */
@Composable
internal fun ChatScheduleSheet(
    onPick: (Long) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Пояс телефона: время отправки — местное (ADR-076 п.10).
    val zone = ZoneId.systemDefault()
    // «Сейчас» на момент открытия листа и язык подписей.
    val now = remember { ZonedDateTime.now(zone) }
    val locale = LocalConfiguration.current.locales[0]
    InlyBottomSheet(
        title = stringResource(R.string.chat_schedule_title),
        onDismiss = onDismiss,
        modifier = modifier,
        scrolls = true,
    ) {
        InlyHintText(text = stringResource(R.string.chat_schedule_hint))
        // Сегодняшний вечер: предлагается, пока он не наступил.
        if (now.toLocalTime().isBefore(LocalTime.of(TODAY_LAST_HOUR, TODAY_LAST_MINUTE))) {
            // Вечер сегодняшнего дня, секунды Unix.
            val evening = secondsOf(now.toLocalDate(), LocalTime.of(TODAY_HOUR, EXACT_MINUTE), zone)
            OptionRow(
                label = stringResource(R.string.chat_schedule_today_at, ChatFormat.time(evening, locale, zone)),
                onClick = { onPick(evening) },
            )
        }
        // Завтрашнее утро.
        val morning = secondsOf(now.toLocalDate().plusDays(1), LocalTime.of(TOMORROW_HOUR, EXACT_MINUTE), zone)
        OptionRow(
            label = stringResource(R.string.chat_schedule_tomorrow_at, ChatFormat.time(morning, locale, zone)),
            onClick = { onPick(morning) },
        )
        // Своя дата и время: системные диалоги дня и часов.
        CustomRow(now = now, zone = zone, onPick = onPick)
        InlyQuietButton(
            title = stringResource(R.string.common_action_cancel),
            onClick = onDismiss,
            fullWidth = true,
        )
    }
}

/** Строка варианта «[label]»: касание отдаёт выбранное время в [onClick]. */
@Composable
private fun OptionRow(label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = InlySize.formRow)
            .clickable(role = Role.Button, onClick = onClick),
        horizontalArrangement = Arrangement.spacedBy(InlySpacing.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        InlyText(text = label, modifier = Modifier.weight(1f))
    }
}

/** Строка «Выбрать дату и время»: значок календаря; касание открывает диалоги дня и часов. */
@Composable
private fun CustomRow(now: ZonedDateTime, zone: ZoneId, onPick: (Long) -> Unit) {
    // Контекст экрана: системные диалоги показываются его окном.
    val context = LocalContext.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = InlySize.formRow)
            .clickable(role = Role.Button) { askDateTime(context, now, zone, onPick) },
        horizontalArrangement = Arrangement.spacedBy(InlySpacing.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        InlyText(
            text = stringResource(R.string.chat_schedule_pick),
            modifier = Modifier.weight(1f),
            color = InlyTheme.colors.accent,
        )
        InlyIconImage(icon = InlyIcon.CALENDAR, contentDescription = null, tint = InlyTheme.colors.accent)
    }
}

/**
 * Диалог дня, затем часов: [onPick] получает выбранное местное время секундами Unix. Пикеров в ките нет, а Material 3
 * в экранах запрещён (правило R3), поэтому спрашивают системные диалоги Android.
 */
private fun askDateTime(context: Context, now: ZonedDateTime, zone: ZoneId, onPick: (Long) -> Unit) {
    DatePickerDialog(
        context,
        { _, year, month, dayOfMonth ->
            // День выбран: дальше спрашиваются часы и минуты.
            askTime(context, LocalDate.of(year, month + 1, dayOfMonth), now, zone, onPick)
        },
        now.year,
        now.monthValue - 1,
        now.dayOfMonth,
    ).show()
}

/** Диалог часов и минут для выбранного дня [day]; [onPick] получает время секундами Unix. */
private fun askTime(
    context: Context,
    day: LocalDate,
    now: ZonedDateTime,
    zone: ZoneId,
    onPick: (Long) -> Unit,
) {
    TimePickerDialog(
        context,
        { _, hour, minute ->
            // Время выбрано: день и часы складываются в секунды Unix.
            onPick(secondsOf(day, LocalTime.of(hour, minute), zone))
        },
        now.hour,
        now.minute,
        true,
    ).show()
}

/** Секунды Unix для местного времени [time] дня [day] в поясе [zone]. */
private fun secondsOf(day: LocalDate, time: LocalTime, zone: ZoneId): Long =
    day.atTime(time).atZone(zone).toEpochSecond()

@InlyPreviews
@Composable
private fun ChatScheduleSheetPreview() {
    InlyTheme {
        ChatScheduleSheet(onPick = {}, onDismiss = {})
    }
}
