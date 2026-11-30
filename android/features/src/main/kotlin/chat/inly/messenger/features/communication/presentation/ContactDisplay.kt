/*
 * ContactDisplay.kt
 * Inly Android · Общение · Отображение
 *
 * Что делает: выбирает имя и вторую строку контакта: метка «Как записать?» или «Контакт Inly»; подпись —
 * «Заблокирован», «Удалил данные» и «был в сети».
 * Зачем: список «Чатов», карточка контакта и «Заблокированные» показывают человека одинаково (iOS 2.0); тексты
 * берутся из ресурсов 21 языка (`communication.contact.*`).
 * Связи: пользуются ChatsViewModel, ContactViewModel, BlockedViewModel; контакт — Contact из :models.
 */

package chat.inly.messenger.features.communication.presentation

import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.models.communication.AvatarInitials
import chat.inly.messenger.models.communication.Contact

/** Сколько секунд в сутках. */
private const val SECONDS_PER_DAY = 86_400L

/** Сколько суток после последнего захода собеседник считается «был недавно». */
internal const val RECENT_DAYS: Long = 14

/** Имя контакта: метка пользователя или «Контакт Inly». */
internal fun nameOf(label: String?): UiText =
    if (label.isNullOrBlank()) UiText.Res(R.string.communication_contact_unnamed) else UiText.Raw(label)

/** Инициалы контакта по метке; без метки — пустые (значок человека). */
internal fun initialsOf(label: String?): String = AvatarInitials.of(label.orEmpty())

/**
 * Вторая строка контакта на момент [nowEpochSeconds]: блок и «удалил данные» важнее подсказки; иначе подсказка про
 * новый QR, когда собеседник давно не заходил; `null` — показывать нечего.
 */
internal fun Contact.subtitle(nowEpochSeconds: Long): UiText? {
    if (deleted) return UiText.Res(R.string.communication_contact_deleted)
    if (blocked) return UiText.Res(R.string.communication_contact_blocked)
    // Был ли собеседник в сети за последние две недели.
    val seenLongAgo = peerLastSeenAt?.let { nowEpochSeconds - it > RECENT_DAYS * SECONDS_PER_DAY } == true
    if (seenLongAgo) return UiText.Res(R.string.communication_contact_seenLongAgo)
    return null
}
