/*
 * GroupDisplay.kt
 * Inly Android · Общение · Группы · Отображение
 *
 * Что делает: превращает отказ операции с группой в текст на языке пользователя, роль участника — в подпись
 * «Владелец» / «Админ», причину жалобы — в слова, число участников — в форму множественного числа.
 * Зачем: создание, «Инфо о группе» и вступление по ссылке показывают причины отказа одинаково и своими словами, а не
 * русским текстом сервера (ERR-0214 iOS); строки — только из ресурсов (ADR-033).
 * Связи: пользуются GroupCreateViewModel, GroupInfoViewModel, GroupJoinViewModel и их экраны; причины — GroupFailure
 * из :services, роли — GroupRole из :models.
 */

package chat.inly.messenger.features.communication.groups

import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.models.groups.GroupRole
import chat.inly.messenger.services.groups.GroupFailure

/** Причина жалобы «спам» в протоколе. */
internal const val REASON_SPAM: String = "spam"

/** Причина жалобы «оскорбления» в протоколе. */
internal const val REASON_ABUSE: String = "abuse"

/** Текст отказа операции с группой. */
internal fun GroupFailure.text(): UiText = UiText.Res(
    when (this) {
        GroupFailure.NETWORK -> R.string.common_error_noInternet
        GroupFailure.NOT_FOUND -> R.string.groups_error_notFound
        GroupFailure.FORBIDDEN -> R.string.groups_error_forbidden
        GroupFailure.FULL -> R.string.groups_error_full
        GroupFailure.OWNER_MUST_TRANSFER -> R.string.groups_error_ownerMustTransfer
        GroupFailure.INVITE_INVALID -> R.string.groups_error_inviteInvalid
        GroupFailure.UNAVAILABLE -> R.string.groups_error_unavailable
        GroupFailure.OTHER, GroupFailure.NEEDS_UPDATE, GroupFailure.NO_KEY, GroupFailure.COMMENTS_OFF ->
            R.string.groups_error_other
    },
)

/** Подпись роли участника: «Владелец» или «Админ»; у участника подписи нет. */
internal fun GroupRole.caption(): UiText? = when (this) {
    GroupRole.OWNER -> UiText.Res(R.string.groups_role_owner)
    GroupRole.ADMIN -> UiText.Res(R.string.groups_role_admin)
    GroupRole.MEMBER, GroupRole.SUBSCRIBER -> null
}

/** Причина жалобы (спам, оскорбления, другое) текстом интерфейса. */
internal fun reportReason(reason: String): UiText = UiText.Res(
    when (reason) {
        REASON_SPAM -> R.string.groups_reason_spam
        REASON_ABUSE -> R.string.groups_reason_abuse
        else -> R.string.groups_reason_other
    },
)

/** Число участников формой множественного числа. */
internal fun memberCountText(count: Int): UiText = UiText.Plural(R.plurals.groups_memberCount, count)
