/*
 * CommunicationFailureDisplay.kt
 * Inly Android · Общение · Отображение
 *
 * Что делает: выбирает текст отказа «Общения»: приглашение (`invite.error.*`) и общий («Нет связи», «Недоступно»).
 * Зачем: пользователь видит причину на своём языке, а не русский текст сервера и не HTTP-статус (ERR-0214 iOS).
 * Связи: пользуются InviteViewModel, IncomingLinkViewModel, ContactViewModel, BlockedViewModel, ProfileViewModel;
 * причины — CommunicationFailure из :services.
 */

package chat.inly.messenger.features.communication.presentation

import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.services.communication.CommunicationFailure

/** Текст отказа при добавлении контакта и открытии ссылки приглашения. */
internal fun CommunicationFailure.inviteText(): UiText = UiText.Res(
    when (this) {
        CommunicationFailure.OWN_INVITE -> R.string.invite_error_own
        CommunicationFailure.EXPIRED -> R.string.invite_error_expired
        CommunicationFailure.NOT_FOUND -> R.string.invite_error_notFound
        CommunicationFailure.UNREACHABLE -> R.string.invite_error_unreachable
        CommunicationFailure.NETWORK -> R.string.common_error_noInternet
        CommunicationFailure.RATE_LIMITED -> R.string.realtime_error_rateLimited
        CommunicationFailure.UNAVAILABLE -> R.string.communication_unavailable
        CommunicationFailure.BAD_IMAGE, CommunicationFailure.OTHER -> R.string.invite_error_unreachable
    },
)

/** Текст отказа обычной операции с контактом (блок, удаление, загрузка списка). */
internal fun CommunicationFailure.generalText(): UiText = UiText.Res(
    when (this) {
        CommunicationFailure.NETWORK -> R.string.common_error_noInternet
        CommunicationFailure.UNAVAILABLE -> R.string.communication_unavailable
        CommunicationFailure.RATE_LIMITED -> R.string.realtime_error_rateLimited
        else -> R.string.communication_loadFailed
    },
)
