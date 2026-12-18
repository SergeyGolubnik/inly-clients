/*
 * MessagesRig.kt
 * Inly Android · Services · Тесты · Сообщения
 *
 * Что делает: собирает сервис сообщений для теста из фейков — история и файлы в памяти, сервер сообщений и
 * вложений, локальные данные, аналитика, часы, канал устройства — и даёт тесту ручки окружения: язык, Wi‑Fi,
 * «сообщения включены», неизвестный отправитель.
 * Зачем: тесты читаются как сценарии, а сборка с двадцатью зависимостями живёт в одном месте.
 * Связи: пользуются MessageSenderTest, MessagesSyncerTest, MessageActionsTest, AttachmentTransfersTest,
 * MessagesAutoResendTest.
 */

package chat.inly.messenger.services.messages

import chat.inly.messenger.services.testing.FakeChatPreferences
import chat.inly.messenger.services.testing.FakeWallClock
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import java.io.File

/**
 * Сервис сообщений над фейками.
 *
 * @param folder временная папка теста.
 * @param dispatcher диспетчер теста.
 * @param decoder разбор записи голосового; `null` — недоступен.
 */
internal class MessagesRig(
    folder: File,
    dispatcher: CoroutineDispatcher,
    decoder: VoiceDecoding? = null,
) {
    /** Область приложения на диспетчере теста. */
    val scope: CoroutineScope = CoroutineScope(dispatcher + SupervisorJob())

    /** Файл истории в памяти. */
    val history = MemoryHistoryFile()

    /** Файлы вложений в памяти. */
    val files = MemoryAttachmentFiles(folder)

    /** История. */
    val store = MessagesStore(history, files, scope, io = Dispatchers.Unconfined)

    /** Сервер сообщений. */
    val backend = FakeMessagesBackend()

    /** Сервер вложений. */
    val attachments = FakeAttachmentsBackend()

    /** Локальные данные чатов. */
    val prefs = FakeChatPreferences()

    /** Часы. */
    val clock = FakeWallClock()

    /** Сокет канала устройства. */
    val transport = FakeDeviceChannelTransport()

    /** Мой язык. */
    var myLanguage: String = "en"

    /** Сеть без счётчика трафика. */
    var unmetered: Boolean = true

    /** Сообщения включены на сервере. */
    var available: Boolean = true

    /** Контакты, которых «нет в списке». */
    val unknownContacts: MutableSet<String> = mutableSetOf()

    /** Сколько раз просили обновить контакты. */
    var contactRefreshes: Int = 0

    /** Запросы состава и сверки открытой группы после восстановления канала. */
    val groupRefreshes = mutableListOf<String>()

    /** Группа на экране при каждом подключении, null в личном чате. */
    val connectedGroups = mutableListOf<String?>()

    /** Канал устройства. */
    val channel = DeviceChannel(
        transport = transport,
        ticket = { DeviceChannelTicket("wss://example.test/v1/ws", "token") },
        scope = scope,
        delaysMillis = listOf(0L),
    )

    /** Зависимости сервиса. */
    val parts: MessagesParts = MessagesParts(
        store = store,
        backend = backend,
        attachments = attachments,
        prefs = prefs,
        env = MessagesEnvironment(
            myLanguage = { myLanguage },
            knowsContact = { it !in unknownContacts },
            onUnknownSender = { contactRefreshes += 1 },
            onGroupChanged = { groupRefreshes += it },
            onConnected = { connectedGroups += it },
            isUnmetered = { unmetered },
            isAvailable = { available },
        ),
        wallClock = clock,
    )

    /** Сервис под тестом. */
    val service: BackendMessagesService = BackendMessagesService.of(
        parts = parts,
        scope = scope,
        files = files,
        channel = channel,
        decoder = decoder,
    )

    /** Очередь «не отправлено» вручную (C-0033): тот же класс отправки над той же историей и сервером. */
    val sender: MessageSenderImpl by lazy { MessageSenderImpl(senderCore, AttachmentUploader(senderCore)) }

    /** Основа для ручки [sender]; сервис собирает свою — история и сервер у них общие. */
    private val senderCore: MessagesCore by lazy { MessagesCore(parts, scope, channel) }

    /** Останавливает область теста. */
    fun close() {
        scope.cancel()
    }
}
