/*
 * CallNames.kt
 * Inly Android · App · Звонки
 *
 * Что делает: имя собеседника для уведомлений звонка — метка контакта из телефона, «Сова (проверка связи)» или
 * «Inly».
 * Зачем: пуш звонка несёт идентификаторы без имён, имя живёт только на телефоне (ADR-0034 iOS).
 * Связи: пользуются CallCoordinator и CallPushHandler; метки — CommunicationPrefs (:services).
 */

package chat.inly.messenger.app.call

import android.content.Context
import chat.inly.messenger.core.R
import chat.inly.messenger.services.communication.CommunicationPrefs

/** Имя собеседника звонка. */
internal object CallNames {
    /** Имя для уведомления: [contactId] — контакт звонка, [isTest] — звонок «Сове». */
    fun of(context: Context, prefs: CommunicationPrefs, contactId: String?, isTest: Boolean): String = when {
        isTest -> context.getString(R.string.communication_testContact_name)
        contactId == null -> context.getString(R.string.call_incoming_unknownName)
        else -> prefs.label(contactId) ?: context.getString(R.string.communication_contact_unnamed)
    }
}
