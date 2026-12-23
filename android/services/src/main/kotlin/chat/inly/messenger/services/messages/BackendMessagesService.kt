/*
 * BackendMessagesService.kt
 * Inly Android · Services · Сообщения
 *
 * Что делает: собирает сообщения «Общения» из небольших классов — синхронизации, отправки, действий и передачи
 * вложений — и отдаёт их экранам одним интерфейсом MessagesService.
 * Зачем: каждый класс остаётся в пределах detekt (300 строк, 11 функций), а экраны видят один сервис, как на iOS
 * (MessagesService.swift).
 * Связи: создаёт ServicesGraph (и тесты через `of`); пользуются экраны «Чаты» и чат.
 */

package chat.inly.messenger.services.messages

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Сообщения «Общения».
 *
 * @property syncer жизненный цикл и лента.
 * @property sender отправка.
 * @property actions действия с сообщением.
 * @property transfers передача вложений.
 * @property polls опросы групп (C-0070).
 */
internal class BackendMessagesService(
    private val syncer: MessagesSyncer,
    private val sender: MessageSenderImpl,
    private val actions: MessageActionsImpl,
    private val transfers: AttachmentTransfersImpl,
    private val polls: PollSenderImpl,
) : MessagesService,
    MessagesSession by syncer,
    MessageSender by sender,
    PollSender by polls,
    MessageActions by actions,
    AttachmentTransfers by transfers {
    /** Сборка сервиса из зависимостей. */
    companion object {
        /**
         * Собирает сервис над зависимостями [parts]; [files] — папка вложений; [decoder] — разбор голосовых
         * (`null` — не нужен); [channel] — канал устройства (`null` — без сети).
         */
        fun of(
            parts: MessagesParts,
            scope: CoroutineScope,
            files: AttachmentFiles,
            channel: DeviceChannel? = null,
            @Suppress("UnusedParameter") // разбор голосовых: оставлен, чтобы не менять вызовы сборки и тестов
            decoder: VoiceDecoding? = null,
        ): BackendMessagesService {
            // Общая основа: от неё зависят остальные классы.
            val core = MessagesCore(parts, scope, channel)
            val transfers = AttachmentTransfersImpl(core, files)
            val syncer = MessagesSyncer(core, transfers::autoDownload)
            val sender = MessageSenderImpl(core, AttachmentUploader(core))
            // Канал открылся (сеть вернулась): лента, затем очередь «не отправлено» (C-0033).
            channel?.onOpen = {
                scope.launch {
                    syncer.sync()
                    sender.resendPending()
                }
            }
            return BackendMessagesService(
                syncer = syncer,
                sender = sender,
                actions = MessageActionsImpl(core) { chat, change -> sender.changeAlbum(chat, change) },
                transfers = transfers,
                polls = PollSenderImpl(core, sender),
            )
        }
    }
}
