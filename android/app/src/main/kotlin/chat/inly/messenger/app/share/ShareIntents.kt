/*
 * ShareIntents.kt
 * Inly Android · App · Поделиться
 *
 * Что делает: разбирает интент «Поделиться» (`SEND`, `SEND_MULTIPLE`) в содержимое для чата: текст и адреса файлов
 * с их типами.
 * Зачем: приложение принимает текст, фото, видео и документы от других приложений; файлы остаются у отправителя до
 * подготовки (права на чтение временные и действуют, пока живёт окно).
 * Связи: пользуется MainActivity; результат — ShareInbox.
 */

package chat.inly.messenger.app.share

import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import androidx.core.content.IntentCompat
import chat.inly.messenger.features.communication.chat.ChatShare

/** Разбор интентов «Поделиться». */
object ShareIntents {
    /** Содержимое интента [intent]; `null` — это не «Поделиться» или в нём ничего нет. [resolver] даёт типы файлов. */
    fun contentOf(intent: Intent?, resolver: ContentResolver): ChatShare? {
        if (intent == null) return null
        // Адреса файлов из одного или нескольких вложений.
        val uris: List<Uri> = when (intent.action) {
            Intent.ACTION_SEND -> listOfNotNull(intent.parcelable(Intent.EXTRA_STREAM))
            Intent.ACTION_SEND_MULTIPLE -> intent.parcelables(Intent.EXTRA_STREAM)
            else -> return null
        }
        val share = ChatShare(
            text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString(),
            uris = uris.map(Uri::toString),
            mimes = uris.map { uri -> resolver.getType(uri) ?: intent.type.orEmpty() },
        )
        return share.takeUnless(ChatShare::isEmpty)
    }

    /** Один адрес из дополнения [name]. */
    private fun Intent.parcelable(name: String): Uri? = IntentCompat.getParcelableExtra(this, name, Uri::class.java)

    /** Список адресов из дополнения [name]. */
    private fun Intent.parcelables(name: String): List<Uri> =
        IntentCompat.getParcelableArrayListExtra(this, name, Uri::class.java).orEmpty()
}
