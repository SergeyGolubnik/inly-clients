/*
 * InviteIntents.kt
 * Inly Android · App · Входы
 *
 * Что делает: достаёт код приглашения из интента VIEW: ссылка `https://inly.chat/c/<код>` (App Links) или запасная
 * `inly://c/<код>`; отдельно — код ссылки группы `https://inly.chat/g/<код>` и `inly://g/<код>`.
 * Зачем: ссылка из браузера, мессенджера или QR-сканера другого приложения открывает «Добавить в контакты?»; разбор
 * кода один на ссылку, QR и ручной ввод (InviteLinkParser). Схема `inly://<место>` остаётся за PushIntents.
 * Связи: MainActivity (интент), InviteLinkParser из :models; манифест :app (intent-filter VIEW); экран вступления
 * в группу — GroupLinkInbox.
 */

package chat.inly.messenger.app.entry

import android.content.Intent
import chat.inly.messenger.models.communication.InviteLinkParser

/** Код приглашения из интента. */
object InviteIntents {
    /** Код приглашения в каноническом виде; `null` — интент не ссылка приглашения. */
    fun codeOf(intent: Intent?): String? {
        if (intent?.action != Intent.ACTION_VIEW) return null
        // Адрес ссылки: схему, хост и путь проверяет разбор кодов.
        val uri = intent.data ?: return null
        return InviteLinkParser.codeFromUri(uri.scheme, uri.host, uri.pathSegments)
    }

    /** Код ссылки группы в каноническом виде; `null` — интент не ссылка группы. */
    fun groupCodeOf(intent: Intent?): String? {
        if (intent?.action != Intent.ACTION_VIEW) return null
        // Адрес ссылки группы: `/g/<код>` проверяет разбор кодов.
        val uri = intent.data ?: return null
        return InviteLinkParser.groupCodeFromUri(uri.scheme, uri.host, uri.pathSegments)
    }
}
