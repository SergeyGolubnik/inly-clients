/*
 * ShareLink.kt
 * Inly Android · Общение · Тексты и действия
 *
 * Что делает: открывает системный выбор приложений с текстом ссылки (приглашение в контакты, ссылка-звонок) и
 * настройки приложения, где можно разрешить микрофон или уведомления.
 * Зачем: одно место вместо копий в экранах «Добавить контакт» и «Звонок»; приложение не просит разрешений на контакты
 * и мессенджеры — выбирает сам пользователь (системное «Поделиться»).
 * Связи: пользуются InviteScreen и CallScreen.
 */

package chat.inly.messenger.features.communication.presentation

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings

/**
 * Открывает системный выбор приложений с текстом [text]: ссылка уходит выбранным способом.
 */
internal fun shareLinkText(context: Context, text: String) {
    // Намерение «отправить текст» и выбор приложения.
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

/** Открывает настройки приложения в системе: там разрешаются микрофон и уведомления. */
internal fun openApplicationSettings(context: Context) {
    // Страница приложения в системных настройках.
    val page = Uri.fromParts("package", context.packageName, null)
    context.startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, page).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
}
