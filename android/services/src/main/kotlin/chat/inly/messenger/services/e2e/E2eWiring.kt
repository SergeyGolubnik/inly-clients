/*
 * E2eWiring.kt
 * Inly Android · Services · Сквозное шифрование
 *
 * Что делает: собирает движок шифрования и обёртку сервера сообщений из общих частей графа (телефон и десктоп).
 * Зачем: один способ подключить E2E в ServicesGraph и DesktopGraph (C-0049).
 * Связи: E2eStore, HttpE2eKeysBackend, E2eEngine, SealedMessagesBackend.
 */

package chat.inly.messenger.services.e2e

import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.services.backend.AuthorizedGateway
import chat.inly.messenger.services.channels.ChannelKeyChannel
import chat.inly.messenger.services.groupcall.GroupCallKeyChannel
import chat.inly.messenger.services.groups.GroupDirectory
import chat.inly.messenger.services.messages.AttachmentsBackend
import chat.inly.messenger.services.messages.MessagesBackend
import chat.inly.messenger.services.storage.SecureStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Сквозное шифрование устройства.
 *
 * @property engine ключи и сеансы.
 * @property keys ключи шифрованных вложений.
 * @property scope фон для сброса кэша по кадру keys_changed.
 */
internal class E2eWiring(
    internal val engine: E2eEngine,
    internal val keys: AttachmentKeys,
    private val scope: CoroutineScope,
) {
    /** Сервер сообщений [inner] с шифрованием. */
    fun sealed(
        inner: MessagesBackend,
        groups: GroupDirectory? = null,
        myName: () -> String? = { null },
        callKeys: GroupCallKeyChannel? = null,
        channelKeys: ChannelKeyChannel? = null,
    ): MessagesBackend = SealedMessagesBackend(inner, engine, keys, groups, myName, callKeys, channelKeys)

    /** Сервер вложений [inner] с шифрованием файлов. */
    fun sealed(inner: AttachmentsBackend): AttachmentsBackend = SealedAttachmentsBackend(inner, engine, keys)

    /** Кадр keys_changed / prekeys_low: связки собеседника [contactId] (`null` — мои) — заново, ключи — проверить. */
    fun keysChanged(contactId: String?) {
        scope.launch { engine.forgetDevices(contactId ?: E2eEngine.SELF) }
    }

    /** Значения. */
    internal companion object {
        /** Сколько первых символов имени собеседника попадает в журнал (имя целиком — это PII). */
        private const val NAME_LOG_CHARS = 8

        /** Движок поверх [secure] и [gateway]; [nowSeconds] — часы. */
        fun of(
            secure: SecureStore,
            gateway: AuthorizedGateway,
            nowSeconds: () -> Long,
            scope: CoroutineScope
        ): E2eWiring {
            val store = E2eStore(secure) { name ->
                AppLog.note("e2e: ключ собеседника сменился (${name.take(NAME_LOG_CHARS)})")
            }
            return E2eWiring(E2eEngine(store, HttpE2eKeysBackend(gateway), nowSeconds), AttachmentKeys(secure), scope)
        }
    }
}
