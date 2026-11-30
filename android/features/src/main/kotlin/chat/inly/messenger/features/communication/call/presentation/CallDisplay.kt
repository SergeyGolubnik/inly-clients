/*
 * CallDisplay.kt
 * Inly Android · Общение · Звонок · Тексты
 *
 * Что делает: превращает отказы и причины конца звонка в тексты экрана: у каждого кода отказа сервера — свой текст.
 * Зачем: ERR-0214 iOS — «Что-то пошло не так» без пояснения не годится: «занят», «недостижим», «слишком много
 * звонков», «нет разрешения на уведомления» звучат по-разному и подсказывают, что делать (ERR-0263).
 * Связи: пользуется CallViewModel; отказ — CallFailure и причина — CallEndReason из :models; тексты — ресурсы 21
 * языка.
 */

package chat.inly.messenger.features.communication.call.presentation

import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.models.call.CallEndReason
import chat.inly.messenger.models.call.CallFailure

/** Текст отказа для экрана. */
internal fun CallFailure.displayText(): UiText = UiText.Res(
    when (this) {
        CallFailure.BalanceEmpty, CallFailure.BalanceLow -> R.string.call_ended_balanceEmpty
        CallFailure.Unreachable -> R.string.call_ended_unreachable
        CallFailure.Busy -> R.string.call_ended_busy
        CallFailure.CallerBusy -> R.string.call_failure_callerBusy
        CallFailure.CallEnded -> R.string.call_failure_callEnded
        CallFailure.GroupFull -> R.string.call_failure_groupFullAndroid
        CallFailure.MicrophoneDenied -> R.string.call_mic_denied
        CallFailure.NotificationsOff -> R.string.communication_testRing_unreachable
        else -> serviceText()
    },
)

/** Текст отказов службы: звонки выключены, перегрузка, лимиты, ссылка, сеть, прочее. */
private fun CallFailure.serviceText(): Int = when (this) {
    CallFailure.CallsOff -> R.string.call_failure_callsOff
    is CallFailure.ServerBusy, is CallFailure.FreeLimit -> R.string.call_failure_serverBusy
    is CallFailure.TooManyCalls -> R.string.call_failure_tooManyCalls
    CallFailure.LinkExpired -> R.string.call_failure_linkExpired
    CallFailure.FreeDailyCap -> R.string.call_failure_serverBusy
    CallFailure.Network -> R.string.call_failure_network
    is CallFailure.Server -> serverText(code)
    else -> R.string.call_failure_generic
}

/** Текст других отказов сервера: приглашение со своим кодом и неизвестный код — по смыслу; остальное — общий. */
private fun serverText(code: String): Int = when (code) {
    "own_invite" -> R.string.invite_error_own
    "not_found" -> R.string.invite_error_notFound
    else -> R.string.call_failure_generic
}

/** Пояснение причины конца под «Звонок завершён»; обычное завершение — `null`. */
internal fun CallEndReason.displayText(): UiText? {
    // Ресурс строки или `null` — нечего показывать.
    val id = when (this) {
        CallEndReason.HANGUP_CALLER, CallEndReason.HANGUP_CALLEE, CallEndReason.CANCELLED, CallEndReason.ERROR,
        CallEndReason.ANSWERED_ELSEWHERE -> null
        CallEndReason.RING_TIMEOUT -> R.string.call_ended_noAnswer
        CallEndReason.BUSY -> R.string.call_ended_busy
        CallEndReason.DECLINED -> R.string.call_ended_declined
        CallEndReason.BLOCKED, CallEndReason.UNREACHABLE -> R.string.call_ended_unreachable
        CallEndReason.WAIT_TIMEOUT -> R.string.call_ended_waitTimeout
        CallEndReason.LOST_CONNECTION -> R.string.call_ended_lostConnection
        CallEndReason.MAX_DURATION,
        CallEndReason.FREE_LIMIT,
        CallEndReason.TRAFFIC_LIMIT,
        -> R.string.call_ended_maxDuration
        CallEndReason.BALANCE_EMPTY -> R.string.call_ended_balanceEmpty
        CallEndReason.SERVER_SHUTDOWN -> R.string.call_ended_serverShutdown
    }
    return id?.let { UiText.Res(it) }
}

/** Секунд в минуте. */
private const val SECONDS_IN_MINUTE = 60

/** Минут в часе. */
private const val MINUTES_IN_HOUR = 60

/** Время разговора «3:05»; от часа — «1:03:05». Цифры латинские: таймер читается слева направо в любом языке. */
internal fun formatDuration(totalSeconds: Int): String {
    // Секунды без минут.
    val seconds = totalSeconds % SECONDS_IN_MINUTE
    // Минуты без часов.
    val minutes = totalSeconds / SECONDS_IN_MINUTE % MINUTES_IN_HOUR
    // Целые часы.
    val hours = totalSeconds / (SECONDS_IN_MINUTE * MINUTES_IN_HOUR)
    return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, seconds) else "%d:%02d".format(minutes, seconds)
}
