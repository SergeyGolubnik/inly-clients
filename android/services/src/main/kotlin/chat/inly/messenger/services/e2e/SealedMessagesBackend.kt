/*
 * SealedMessagesBackend.kt
 * Inly Android · Services · Сквозное шифрование
 *
 * Что делает: обёртка сервера сообщений: исходящий текст (и правку) шифрует конвертами, входящие конверты ленты
 * расшифровывает в обычный текст; остальное — как есть (protocol/e2e.md).
 * Зачем: экраны, история и отправка не знают о шифровании — меняется только то, что уходит на сервер и приходит с
 * него. Пока у собеседника нет ключей (старая сборка) или сервер выключил E2E — текст уходит открыто.
 * Связи: оборачивает HttpMessagesBackend; шифрует E2eEngine; содержимое — E2eContent.
 */

package chat.inly.messenger.services.e2e

import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.models.albums.AlbumChange
import chat.inly.messenger.models.groups.GroupChat
import chat.inly.messenger.models.messages.AttachmentKind
import chat.inly.messenger.models.messages.ChatAttachment
import chat.inly.messenger.models.messages.ChatMention
import chat.inly.messenger.models.messages.ChatSticker
import chat.inly.messenger.models.messages.LinkPreview
import chat.inly.messenger.models.messages.PollAction
import chat.inly.messenger.models.messages.PollBallot
import chat.inly.messenger.services.backend.BackendError
import chat.inly.messenger.services.backend.BackendErrorCode
import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.backend.dto.EnvelopeInDto
import chat.inly.messenger.services.backend.dto.RetryTargetDto
import chat.inly.messenger.services.channels.ChannelEpochKeyDto
import chat.inly.messenger.services.channels.ChannelKeyChannel
import chat.inly.messenger.services.groupcall.GroupCallKey
import chat.inly.messenger.services.groupcall.GroupCallKeyChannel
import chat.inly.messenger.services.groupcall.memberOf
import chat.inly.messenger.services.groups.GroupDirectory
import chat.inly.messenger.services.messages.LocationUpdate
import chat.inly.messenger.services.messages.MessageFeedItem
import chat.inly.messenger.services.messages.MessageFeedPage
import chat.inly.messenger.services.messages.MessagesBackend
import chat.inly.messenger.services.messages.OutgoingMessage
import chat.inly.messenger.services.messages.SentMessage
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.Locale

/**
 * Сервер сообщений со сквозным шифрованием.
 *
 * @property inner сервер без шифрования.
 * @property engine ключи и сеансы.
 */
@Suppress("LargeClass") // шифрование всех видов содержимого ленты в одном месте; ключи канала — C-0073
internal class SealedMessagesBackend(
    private val inner: MessagesBackend,
    private val engine: E2eEngine,
    private val keys: AttachmentKeys? = null,
    private val groups: GroupDirectory? = null,
    private val myName: () -> String? = { null },
    private val callKeys: GroupCallKeyChannel? = null,
    private val channelKeys: ChannelKeyChannel? = null,
) : MessagesBackend by inner {

    init {
        callKeys?.sender = ::sendCallKey
        channelKeys?.sender = ::sendChannelKeys
    }

    override suspend fun feed(since: Long, limit: Int): BackendResult<MessageFeedPage> {
        // Ключи публикуются до ленты: устройство, которое ещё не писало, тоже получает шифрованное (ERR-0066).
        engine.ready()
        forgetLocated()
        val page = inner.feed(since, limit)
        if (page !is BackendResult.Success) return page
        val failed = mutableListOf<String>()
        val items = page.value.items.map { opened(it, failed) }
        for (id in failed) askRetry(id)
        // Последняя порция ленты — ответить на просьбы переотправить (C-0064).
        if (!page.value.more) answerRetries()
        return BackendResult.Success(page.value.copy(items = items))
    }

    override suspend fun send(message: OutgoingMessage): BackendResult<SentMessage> =
        when {
            message.sealedOnly -> sendSealedOnly(message)
            message.shop != null ->
                sendGroupData(message, message.shop.valid) {
                    E2eContent(g = it, svc = SVC_SHOPPING, shop = ShoppingDto.of(message.shop))
                }
            message.cal != null ->
                sendGroupData(message, message.cal.valid) {
                    E2eContent(g = it, svc = SVC_CALENDAR, cal = CalendarDto.of(message.cal))
                }
            message.alb != null -> sendAlbum(message, message.alb)
            message.pollId != null -> sendPollAction(message)
            else -> sendContent(message)
        }

    /** Отметка или геопозиция: текст с таймером чата, открыто не уходит и никого в группе не пропускает. */
    private suspend fun sendSealedOnly(message: OutgoingMessage): BackendResult<SentMessage> {
        // Отдельно проверяем членство и вид группы, в том числе при повторе после перезапуска.
        val id = GroupChat.groupId(message.contactId)
        if (id != null) {
            // Группу со старой записью истории могли уже покинуть.
            val entry = groups?.entry(id) ?: return BackendResult.Failure(BackendError.Network)
            if (entry.group.isChannel || entry.members.none { !it.me }) {
                return BackendResult.Failure(MISSING_KEYS)
            }
        }
        return sendContent(message)
    }

    /** Альбом: копия уходит только вместе с ключом своего файла (ADR-107). */
    private suspend fun sendAlbum(message: OutgoingMessage, change: AlbumChange): BackendResult<SentMessage> {
        val file = message.attachmentId?.let { keys?.get(it) }
        val dto = AlbumDto.of(change)
        return sendGroupData(message, dto.complete(file != null)) {
            E2eContent(g = it, svc = SVC_ALBUM, attachment = file, alb = dto)
        }
    }

    /** Покупки, календарь и альбомы шифруются всем устройствам группы, включая остальные устройства отправителя. */
    private suspend fun sendGroupData(
        message: OutgoingMessage,
        valid: Boolean,
        body: (String) -> E2eContent,
    ): BackendResult<SentMessage> {
        // Только обычная группа с подтверждённым составом.
        val groupId = GroupChat.groupId(message.contactId) ?: return BackendResult.Failure(OUTDATED)
        if (!valid || groups?.entry(groupId)?.group?.isChannel != false) {
            return BackendResult.Failure(BackendError.Network)
        }
        // Идентификаторы и название внутри шифротекста.
        val content = body(groupId)
        // Серверу доступны только конверты и флаг тихой доставки.
        val result = withGroupEnvelopes(groupId, content) {
            inner.send(message.copy(envelopes = it, language = null))
        }
        if (result is BackendResult.Success) {
            engine.keepSent(listOf(message.clientId, result.value.id), encoded(content))
        }
        return result
    }

    /**
     * Голос или закрытие опроса группы (C-0070): сервисное `vote`/`poll_close` без текста, только шифрованное;
     * `silent` уходит открыто — sync без пуша.
     */
    private suspend fun sendPollAction(message: OutgoingMessage): BackendResult<SentMessage> {
        val groupId = GroupChat.groupId(message.contactId) ?: return BackendResult.Failure(OUTDATED)
        val action = E2eContent(
            g = groupId,
            svc = if (message.choices == null) SVC_POLL_CLOSE else SVC_VOTE,
            p = message.pollId,
            c = message.choices,
        )
        return withGroupEnvelopes(groupId, action) { inner.send(message.copy(envelopes = it)) }
    }

    /**
     * Ключ кадров группового звонка (C-0071, ADR-078): сервисное `call_key`, тихое и адресное — конверты только
     * устройствам участников [members], без своих устройств; ни в ленту, ни в историю.
     */
    private suspend fun sendCallKey(key: GroupCallKey, members: List<String>, newcomers: Set<String>): Boolean {
        val content = E2eContent(
            g = key.groupId,
            svc = SVC_CALL_KEY,
            call = key.callId,
            id = key.identity,
            k = java.util.Base64.getEncoder().encodeToString(key.key),
            i = key.index,
        )
        val message = OutgoingMessage(
            clientId = java.util.UUID.randomUUID().toString(),
            contactId = GroupChat.key(key.groupId),
            text = "",
            language = null,
            replyTo = null,
            forwarded = false,
            attachmentId = null,
            only = members,
        )
        val result = withGroupEnvelopes(key.groupId, content, only = members.toSet(), callKeyNewcomers = newcomers) {
            inner.send(message.copy(envelopes = it))
        }
        if (result is BackendResult.Failure) AppLog.note("звонок группы: ключ не ушёл (${result.error})")
        return result is BackendResult.Success
    }

    /**
     * Ключи эпох канала (C-0073, ADR-080): сервисное `channel_key` с `ks` — все эпохи, тихое и адресное, пачками
     * (≤ [CHANNEL_KEY_ENVELOPES] конвертов и ≤ [CHANNEL_KEY_BYTES] тела); свой `member_id` в [members] — конверты
     * моим другим устройствам. `false` — хоть одна пачка не ушла.
     */
    private suspend fun sendChannelKeys(groupId: String, keys: Map<Int, ByteArray>, members: List<String>): Boolean {
        val entry = groups?.entry(groupId) ?: return false
        val me = entry.group.myMemberId
        val content = E2eContent(
            g = groupId,
            svc = SVC_CHANNEL_KEY,
            ks = keys.entries.sortedBy { it.key }
                .map { ChannelEpochKeyDto(it.key, java.util.Base64.getEncoder().encodeToString(it.value)) },
        )
        // Конверт ≈ содержимое в base64 с заголовком: столько, чтобы пачка влезла в тело запроса.
        val perEnvelope = encoded(content).size * BASE64_OUT / BASE64_IN + ENVELOPE_OVERHEAD
        val limit = (CHANNEL_KEY_BYTES / perEnvelope).coerceIn(1, CHANNEL_KEY_ENVELOPES)
        // Своё единственное устройство себе не шлёт.
        val targets = members.distinct().filter { it != me || (entry.member(me)?.devices?.size ?: 0) > 1 }
        val batches = mutableListOf<MutableList<String>>()
        var used = limit
        for (id in targets) {
            val devices = (entry.member(id)?.devices?.size ?: 1).coerceAtLeast(1)
            if (used + devices > limit) {
                batches += mutableListOf<String>()
                used = 0
            }
            batches.last() += id
            used += devices
        }
        var ok = true
        for (batch in batches) {
            val message = OutgoingMessage(
                clientId = java.util.UUID.randomUUID().toString(),
                contactId = GroupChat.key(groupId),
                text = "",
                language = null,
                replyTo = null,
                forwarded = false,
                attachmentId = null,
                only = batch,
            )
            val result = withGroupEnvelopes(groupId, content, only = batch.toSet(), self = me in batch) {
                inner.send(message.copy(envelopes = it))
            }
            if (result is BackendResult.Failure) {
                AppLog.note("канал: ключ не ушёл (${result.error})")
                ok = false
            }
        }
        return ok
    }

    /** Сообщение с содержимым: текст, вложение, сервисное таймера, опрос, стикер. */
    private suspend fun sendContent(message: OutgoingMessage): BackendResult<SentMessage> {
        val text = message.text.takeIf { it.isNotEmpty() }
        // Ключ шифрованного вложения (SealedAttachmentsBackend) — внутри конверта.
        val attachment = message.attachmentId?.let { keys?.get(it) }
        // Срок исчезающего (C-0068): в каждое новое сообщение; сервисное — только в личном чате.
        val dt = message.disappearSet ?: message.disappearS?.takeIf { it > 0 }
        val svc = SVC_TIMER.takeIf { message.disappearSet != null && !GroupChat.isGroup(message.contactId) }
        if (text == null && attachment == null && svc == null) return inner.send(message)
        GroupChat.groupId(message.contactId)?.let { groupId ->
            val marks = MentionDto.of(message.mentions)
            val content = E2eContent(
                text = text,
                attachment = attachment,
                g = groupId,
                n = myName(),
                m = marks,
                lp = LinkPreviewDto.sent(message.linkPreview, text, attachment),
                vn = videoNote(message, attachment),
                sk = message.stickerEmoji.takeIf { attachment != null },
                dt = message.disappearS?.takeIf { it > 0 },
                poll = message.poll?.let(PollContentDto::of),
                st = message.sticker?.let(StickerDto::of),
                ar = message.arrivalMark?.let(ArrivalDto::of),
                loc = message.location?.let(LocationDto::sent),
            )
            // Не оставлять часть семьи без сообщения, если у участника ещё нет ключей.
            val result = withGroupEnvelopes(groupId, content, requireAll = message.sealedOnly) {
                inner.send(message.copy(envelopes = it))
            }
            if (result is BackendResult.Success) {
                engine.keepSent(listOf(message.clientId, result.value.id), encoded(content))
            }
            return result
        }
        val content = E2eContent(
            text = text,
            attachment = attachment,
            lp = LinkPreviewDto.sent(message.linkPreview, text, attachment),
            vn = videoNote(message, attachment),
            sk = message.stickerEmoji.takeIf { attachment != null },
            dt = dt,
            svc = svc,
            st = message.sticker?.let(StickerDto::of),
            ar = message.arrivalMark?.let(ArrivalDto::of),
            loc = message.location?.let(LocationDto::sent),
            sos = message.sos?.let(SosDto::of),
        )
        // Для быстрых фраз исключаем открытый вариант при каждом запросе.
        val result = withEnvelopes(message.contactId, content, requireSealed = message.sealedOnly) { envelopes ->
            when {
                envelopes != null -> inner.send(message.copy(envelopes = envelopes))
                // Сервисное открыто не уходит: у собеседника старая сборка — пустое сообщение ему ни к чему.
                svc != null -> BackendResult.Failure(OUTDATED)
                else -> inner.send(message)
            }
        }
        if (result is BackendResult.Success) {
            engine.keepSent(listOf(message.clientId, result.value.id), encoded(content))
        }
        return result
    }

    override suspend fun edit(
        id: String,
        text: String,
        contactId: String,
        mentions: List<ChatMention>,
        linkPreview: LinkPreview?,
        requireSealed: Boolean,
    ): BackendResult<Unit> {
        // Правка вложение не меняет: превью — то, что решил MessageActions (prot. e2e.md § «Превью ссылок»).
        val lp = linkPreview?.takeIf { it.fits(text) }?.let(LinkPreviewDto::of)
        GroupChat.groupId(contactId)?.let { groupId ->
            val content = E2eContent(text = text, g = groupId, n = myName(), m = MentionDto.of(mentions), lp = lp)
            // Для правки действует та же проверка, что для первой отправки.
            val result = withGroupEnvelopes(groupId, content, requireAll = requireSealed, edit = true) {
                inner.editSealed(id, it)
            }
            if (result is BackendResult.Success) engine.keepSent(listOf(id), encoded(content))
            return result
        }
        val content = E2eContent(text = text, lp = lp)
        // Правка сохраняет требование исходной отправки.
        val result = withEnvelopes(contactId, content, requireSealed) { envelopes ->
            if (envelopes == null) inner.edit(id, text, contactId) else inner.editSealed(id, envelopes)
        }
        if (result is BackendResult.Success) engine.keepSent(listOf(id), encoded(content))
        return result
    }

    /**
     * Точка трансляции (C-0118): правка того же сообщения. В группе — только тем, кто был при начале и остался:
     * сервер не принимает конверты вступившим позже. Для переотправки храним лишь последнее содержимое.
     */
    override suspend fun updateLocation(update: LocationUpdate): BackendResult<Unit> {
        val groupId = GroupChat.groupId(update.contactId)
        val content = E2eContent(
            text = update.text,
            g = groupId,
            n = groupId?.let { myName() },
            loc = LocationDto.sent(update.location),
        )
        val result = if (groupId != null) {
            withGroupEnvelopes(groupId, content, only = update.members.orEmpty(), self = true) {
                inner.editSealed(update.id, it)
            }
        } else {
            withEnvelopes(update.contactId, content, requireSealed = true) {
                inner.editSealed(update.id, it.orEmpty())
            }
        }
        if (result is BackendResult.Success) engine.keepSent(listOf(update.clientId, update.id), encoded(content))
        return result
    }

    /** Конверты с координатами, прочитанные прошлыми порциями: их расшифрованный кэш больше не нужен (C-0118). */
    private val located = mutableListOf<EnvelopeInDto>()

    /** Стирает кэш точек прошлых порций: они уже в истории, а прежние координаты хранить нельзя. */
    private suspend fun forgetLocated() {
        val ready = synchronized(located) { located.toList().also { located.clear() } }
        ready.forEach { engine.forgetOpened(it) }
    }

    /** Квитанция идёт после записи истории на диск — кэш точек можно стирать. */
    override suspend fun acknowledge(ids: List<String>, read: Boolean, cursor: Long?): BackendResult<Unit> {
        forgetLocated()
        return inner.acknowledge(ids, read, cursor)
    }

    /** Не расшифровалось [id] — просим отправителя переотправить (не больше [RETRY_ASKS] раз с этого устройства). */
    private suspend fun askRetry(id: String) {
        if (engine.retryAttempts(id) >= RETRY_ASKS) return
        val reply = inner.requestRetry(id)
        if (reply is BackendResult.Success) engine.retryAttempts(id, bump = true)
        AppLog.note("e2e: просьба переотправить — ${if (reply is BackendResult.Success) "отправлена" else "не ушла"}")
    }

    /** Просьбы к этому устройству: новый сеанс с тем, кто не расшифровал, и тот же текст заново (ADR-068). */
    private suspend fun answerRetries() {
        val retries = (inner.retries() as? BackendResult.Success)?.value.orEmpty()
        for (retry in retries) {
            val target = RetryTargetDto(retry.to, retry.deviceNo, retry.memberId)
            val plain = engine.sentContent(retry.messageId, retry.clientId)
            val name = retryAddress(retry) ?: TO_SELF
            val envelope = plain?.let { engine.reseal(name, retry.to == TO_SELF, retry.deviceNo, it, retry.memberId) }
            val reply = if (envelope != null) {
                inner.reseal(retry.messageId, listOf(envelope), emptyList())
            } else {
                inner.reseal(retry.messageId, emptyList(), listOf(target))
            }
            val outcome = when {
                reply !is BackendResult.Success -> "сервер не принял"
                envelope != null -> "переотправлено"
                else -> "нечем (${if (plain == null) "нет содержимого" else "нет связки"})"
            }
            AppLog.note("e2e: просьба переотправить — $outcome")
        }
    }

    /** Адрес отправителя записи: в группе — по member_id (контакт — сеанс личного чата), своё и личное — как есть. */
    private suspend fun senderAddress(item: MessageFeedItem, groupId: String?): String? = when {
        groupId == null || item.outgoing -> item.contactId
        else -> item.senderMemberId?.let { groups?.senderAddress(groupId, it) }
    }

    /** Адрес того, кто просит переотправить: участник группы — по member_id, собеседник — contact_id. */
    private suspend fun retryAddress(retry: chat.inly.messenger.services.backend.dto.RetryRequestDto): String? {
        val groupId = retry.groupId?.lowercase() ?: return retry.contactId
        val memberId = retry.memberId?.lowercase() ?: return null
        return groups?.senderAddress(groupId, memberId)
    }

    /**
     * Группа (C-0051): шифрует [content] всем участникам и моим другим устройствам и отправляет [send];
     * devices_mismatch — состав группы и связки заново, один повтор. Открыто группы не пишут: не вышло — ошибка сети.
     * Правка ([edit]) идёт только видевшим сообщение: кого сервер назвал лишним, того повтор пропускает (ADR-109).
     * Попыток у неё три: обновлённый состав может впервые показать новичка.
     */
    private suspend fun <T> withGroupEnvelopes(
        groupId: String,
        content: E2eContent,
        only: Set<String>? = null,
        self: Boolean = only == null,
        callKeyNewcomers: Set<String>? = null,
        requireAll: Boolean = false,
        edit: Boolean = false,
        send: suspend (List<chat.inly.messenger.services.backend.dto.EnvelopeOutDto>) -> BackendResult<T>,
    ): BackendResult<T> {
        val directory = groups ?: return BackendResult.Failure(BackendError.Network)
        val bytes = encoded(content)
        val attempts = if (edit) EDIT_ATTEMPTS else 2
        val outsiders = mutableSetOf<String>()
        repeat(attempts) { attempt ->
            val all = directory.recipients(groupId) ?: return BackendResult.Failure(BackendError.Network)
            // Адресное (`only`, C-0071): только эти участники; свои устройства — если [self] (ключи канала, C-0073).
            val recipients = all.filter { (only == null || it.memberId in only) && it.memberId !in outsiders }
            val envelopes = engine.sealGroup(groupId, recipients, bytes, self, callKeyNewcomers)
                ?: return BackendResult.Failure(BackendError.Network)
            // Устройства без ключей не входят в ожидаемый сервером набор. Проверяем адресатов до POST.
            val complete = !requireAll || coversGroup(groupId, recipients, envelopes.mapNotNull { it.memberId }.toSet())
            val result = if (!complete) {
                BackendResult.Failure(MISSING_KEYS)
            } else {
                send(envelopes)
            }
            // Ответ о смене состава требует сверить и зашифровать всё заново.
            val refusal = (result as? BackendResult.Failure)?.error as? BackendError.Http
            if (refusal?.code != BackendErrorCode.DEVICES_MISMATCH || attempt == attempts - 1) return result
            if (edit) outsiders += refusal.mismatch?.outsiders(devicesOf(envelopes)).orEmpty()
            directory.refresh(groupId)
            for (r in recipients) engine.forgetDevices(r.address(groupId))
            engine.forgetDevices(E2eEngine.SELF)
        }
        error("unreachable")
    }

    /** Кому ушли конверты: участник → номера его устройств. */
    private fun devicesOf(
        envelopes: List<chat.inly.messenger.services.backend.dto.EnvelopeOutDto>,
    ): Map<String, Set<Int>> = envelopes.filter { it.memberId != null }
        .groupBy({ it.memberId.orEmpty() }, { it.deviceNo })
        .mapValues { it.value.toSet() }

    /** Не считать копию себе или части семьи успешной отправкой. При повторе запросить недостающие ключи. */
    private suspend fun coversGroup(groupId: String, recipients: List<GroupRecipient>, covered: Set<String>): Boolean {
        // Проверяем участников, поскольку у одного может быть несколько устройств.
        val missing = recipients.filterNot { it.memberId in covered }
        for (member in missing) engine.forgetDevices(member.address(groupId))
        return recipients.isNotEmpty() && missing.isEmpty()
    }

    private fun encoded(content: E2eContent): ByteArray =
        JSON.encodeToString(E2eContent.serializer(), content).toByteArray()

    /** Шифрует [content] и отправляет [send]; devices_mismatch / e2e_required — связки заново и один повтор. */
    private suspend fun <T> withEnvelopes(
        contactId: String,
        content: E2eContent,
        requireSealed: Boolean = false,
        send: suspend (List<chat.inly.messenger.services.backend.dto.EnvelopeOutDto>?) -> BackendResult<T>,
    ): BackendResult<T> {
        val bytes = encoded(content)
        repeat(2) { attempt ->
            val sealed = engine.seal(contactId, bytes)
            if (requireSealed && sealed !is SealOutcome.Sealed) {
                // Пустой ответ не кэшируем до ручного повтора. Сетевой сбой повторит очередь.
                engine.forgetDevices(contactId)
                return BackendResult.Failure(
                    if (sealed == SealOutcome.Unavailable) BackendError.Network else MISSING_KEYS,
                )
            }
            val result = send((sealed as? SealOutcome.Sealed)?.envelopes)
            val code = (result as? BackendResult.Failure)?.error.let { it as? BackendError.Http }?.code
            val mismatch = code == BackendErrorCode.DEVICES_MISMATCH || code == BackendErrorCode.E2E_REQUIRED
            if (!mismatch || attempt == 1) return result
            engine.forgetDevices(contactId)
            engine.forgetDevices(E2eEngine.SELF)
        }
        error("unreachable")
    }

    /**
     * Запись ленты с конвертом → с расшифрованным текстом; не вышло — текст-заглушка, id — в [failed] (просьба
     * переотправить). Вложение заглушки не скачивается: без ключа это шифротекст, а после «сохранил» сервер стёр
     * бы файл и переотправлять было бы нечего (ERR-0082).
     */
    @Suppress("ReturnCount") // 4 выхода — по видам записи ленты: нет конверта, удалено, не разобрано, служебное
    private suspend fun opened(item: MessageFeedItem, failed: MutableList<String>): MessageFeedItem {
        val envelope = item.envelope ?: return item
        if (item.deleted) return item.copy(envelope = null)
        val groupId = GroupChat.groupId(item.contactId)
        val plain = engine.open(senderAddress(item, groupId), item.outgoing, envelope)
        val content = plain?.let {
            runCatching { JSON.decodeFromString(E2eContent.serializer(), it.decodeToString()) }.getOrNull()
        }?.takeIf {
            // Покупки, календарь и альбомы проверяются строго в serviceItem, несовпадение не оставляет пузыря.
            it.svc in GROUP_DATA || groupId == null || it.g == null || it.g == groupId
        }
        if (content == null) {
            if (plain != null) AppLog.note("e2e: содержимое не разобрано (${plain.size} байт)")
            failed += item.id
            return item.copy(
                text = unreadable(),
                attachment = item.attachment?.copy(available = false),
                envelope = null,
            )
        }
        // Сервисное (C-0068, C-0070, C-0071): мимо ленты.
        if (content.svc == SVC_ALBUM) return albumItem(content, item, groupId)
        if (content.svc != null) return serviceItem(content, item, groupId)
        card(content, item, envelope)?.let { return it }
        // Ключ вложения — для скачивания; настоящие тип, имя и размер — вместо тех, что видел сервер.
        val key = content.attachment?.takeIf { it.id == item.attachment?.serverId }
        key?.let { keys?.put(it) }
        val attachment = openedAttachment(item.attachment, key, content)
        val marks = content.m.orEmpty().map { it.model() }
        val mentions = if (groupId == null) emptyList() else ChatMention.valid(content.text, marks)
        // Свой стикер (C-0126): подпись и превью рядом с ним не показываются.
        val words = content.text.takeIf { attachment?.stickerEmoji == null }
        return item.copy(
            text = words,
            attachment = attachment,
            envelope = null,
            senderName = content.n,
            mentions = mentions,
            linkPreview = content.lp?.received(words, attachment != null),
            disappearS = content.dt?.takeIf { it > 0 },
            poll = content.poll?.takeIf { groupId != null }?.model(),
        )
    }

    /** Карточка без вложения: стикер, отметка или геопозиция; обычное сообщение — `null`. */
    private fun card(content: E2eContent, item: MessageFeedItem, envelope: EnvelopeInDto): MessageFeedItem? {
        val bare = item.copy(
            attachment = null,
            envelope = null,
            senderName = content.n,
            disappearS = content.dt?.takeIf { it > 0 },
        )
        // Стикер (C-0072): только стикер и эмодзи — вложение, превью, упоминания и опрос рядом с ним не берутся.
        content.st?.model()?.let { return bare.copy(text = it.emoji, sticker = it) }
        return if (content.text.isNullOrBlank()) null else textCard(content, bare, envelope)
    }

    /** Карточка с запасным текстом: SOS, отметка или геопозиция. */
    private fun textCard(content: E2eContent, bare: MessageFeedItem, envelope: EnvelopeInDto): MessageFeedItem? {
        // SOS (C-0117) бывает только в личном чате; остального рядом с ним не берём.
        val sos = content.sos?.model()?.takeIf { GroupChat.groupId(bare.contactId) == null }
        if (sos != null) return bare.copy(text = content.text, sos = sos)
        // Отметка (C-0121) и геопозиция (C-0118): карточка и запасной текст, остального рядом не берём.
        val mark = content.ar?.model()
        val location = if (mark == null) content.loc?.model() else null
        if (mark == null && location == null) return null
        if (location != null) synchronized(located) { located += envelope }
        return bare.copy(text = content.text, arrivalMark = mark, location = location)
    }

    /**
     * Сервисное: `dt` — смена таймера личного чата, голос или закрытие опроса группы (применяется к опросу в
     * MessagesStore), ключ кадров звонка (в звонок; расшифрованное не храним — только память); неизвестный `svc` —
     * мимо ленты (e2e.md).
     */
    private suspend fun serviceItem(content: E2eContent, item: MessageFeedItem, groupId: String?): MessageFeedItem {
        val bare = item.copy(text = null, attachment = null, envelope = null)
        // Для покупки и события группа обязательна и должна совпасть с адресом ленты.
        val shop = content.shop?.takeIf { content.svc == SVC_SHOPPING }?.model()?.takeIf { ownGroup(content, groupId) }
        val cal = content.cal?.takeIf { content.svc == SVC_CALENDAR }?.model()?.takeIf { ownGroup(content, groupId) }
        if (content.svc == SVC_CALL_KEY) {
            callKey(content, item, groupId)?.let { callKeys?.receive(it) }
            item.envelope?.let { engine.forgetOpened(it) }
            return bare.copy(skipped = true)
        }
        if (content.svc == SVC_CHANNEL_KEY) {
            groupId?.let { acceptChannelKeys(content, item, it) }
            item.envelope?.let { engine.forgetOpened(it) }
            return bare.copy(skipped = true)
        }
        val timer = content.dt?.takeIf { content.svc == SVC_TIMER && groupId == null && it >= 0 }
        return bare.copy(
            disappearSet = timer,
            pollAction = pollAction(content, item, groupId),
            shop = shop,
            cal = cal,
            skipped = timer == null && shop == null && cal == null,
        )
    }

    /** Изменение альбома; у копии фото — вложение со своим ключом, как у обычного фото. */
    private suspend fun albumItem(content: E2eContent, item: MessageFeedItem, groupId: String?): MessageFeedItem {
        val key = content.attachment?.takeIf { it.id == item.attachment?.serverId }
        val attachment = openedAttachment(item.attachment, key, content)
            ?.takeIf { key != null && it.kind == AttachmentKind.IMAGE }
        val alb = content.alb?.takeIf { it.complete(attachment != null) && ownGroup(content, groupId) }?.model()
        if (alb != null) key?.let { keys?.put(it) }
        return item.copy(
            text = null,
            attachment = attachment.takeIf { alb != null },
            envelope = null,
            alb = alb,
            skipped = alb == null,
        )
    }

    /** Содержимое адресовано обычной группе [groupId], из ленты которой пришло. */
    private suspend fun ownGroup(content: E2eContent, groupId: String?): Boolean =
        groupId != null && content.g == groupId && groups?.entry(groupId)?.group?.isChannel == false

    /**
     * Ключ кадров из `call_key`: только из группы, от своего участника (identity начинается с его member_id),
     * 32 байта, индекс 0…15; иначе `null` (group-calls.md).
     */
    private fun callKey(content: E2eContent, item: MessageFeedItem, groupId: String?): GroupCallKey? {
        val group = groupId ?: return null
        val member = item.senderMemberId?.lowercase() ?: return null
        val identity = content.id?.lowercase()?.takeIf { memberOf(it) == member } ?: return null
        val call = content.call?.lowercase() ?: return null
        val index = content.i?.takeIf { it in 0 until CALL_KEY_RING } ?: return null
        val bytes = content.k?.let { runCatching { java.util.Base64.getDecoder().decode(it) }.getOrNull() }
            ?.takeIf { it.size == CALL_KEY_BYTES } ?: return null
        return GroupCallKey(group, call, member, identity, bytes, index)
    }

    /**
     * Ключи эпох из `channel_key` (C-0073): только канал и только от автора (owner/admin; состав мог устареть —
     * перечитать один раз); эпоха ≥ 1, ключ 32 байта, остальное мимо (channels.md § «Ключ канала»).
     */
    private suspend fun acceptChannelKeys(content: E2eContent, item: MessageFeedItem, groupId: String) {
        val store = channelKeys ?: return
        val directory = groups ?: return
        // Моё с другого устройства (`to: self`) — от меня самого.
        val sender = if (item.outgoing) directory.entry(groupId)?.group?.myMemberId else item.senderMemberId
        val member = sender?.lowercase() ?: return
        var entry = directory.entry(groupId)
        if (entry?.member(member)?.role?.canManage != true) {
            directory.refresh(groupId)
            entry = directory.entry(groupId)
        }
        if (entry == null || !entry.group.isChannel || entry.member(member)?.role?.canManage != true) {
            AppLog.note("канал: ключ не от автора — мимо")
            return
        }
        val keys = content.ks.orEmpty().mapNotNull { k ->
            val bytes = runCatching { java.util.Base64.getDecoder().decode(k.k) }.getOrNull()
            bytes?.takeIf { k.ep >= 1 && it.size == CALL_KEY_BYTES }?.let { k.ep to it }
        }.toMap()
        if (store.receive(groupId, keys)) AppLog.note("канал: ключи приняты (${keys.size})")
    }

    /** Голос (`vote`) или закрытие (`poll_close`) опроса группы из содержимого; иначе `null`. */
    private fun pollAction(content: E2eContent, item: MessageFeedItem, groupId: String?): PollAction? {
        val pollId = content.p?.lowercase() ?: return null
        val member = item.senderMemberId ?: return null
        if (groupId == null) return null
        return when (content.svc) {
            SVC_VOTE -> PollAction(pollId, member, PollBallot(content.c.orEmpty(), item.createdAt, item.seq))
            SVC_POLL_CLOSE -> PollAction(pollId, member, null)
            else -> null
        }
    }

    /** Вложение после расшифровки: тип, имя и размер из ключа [key]; `vn` — кружок, `sk` — свой стикер. */
    private fun openedAttachment(seen: ChatAttachment?, key: AttachmentKey?, content: E2eContent): ChatAttachment? {
        val real = key?.let { k -> seen?.copy(mime = k.mime, name = k.name, size = k.size) } ?: seen
        return when {
            real == null -> null
            content.vn == true && real.isSquareVideo -> real.copy(videoNote = true)
            ChatSticker.isEmoji(content.sk) && real.canBeSticker -> real.copy(stickerEmoji = content.sk)
            else -> real
        }
    }

    /** `vn` отправляемого: только если уходит шифрованное вложение-кружок (e2e.md § «Видеокружок»). */
    private fun videoNote(message: OutgoingMessage, attachment: AttachmentKey?): Boolean? =
        true.takeIf { message.videoNote && attachment != null }

    /** Значения обёртки. */
    internal companion object {
        /**
         * Текст сообщения, которое не удалось расшифровать, на языке [language] (ru/de, иначе en); тексты — как
         * `chat.message.unreadable` на iOS. Ресурсов здесь нет (модуль общий с десктопом) — выбор по языку.
         */
        fun unreadable(language: String = Locale.getDefault().language): String = when (language) {
            "ru" -> "🔒 Не удалось расшифровать сообщение"
            "de" -> "🔒 Nachricht konnte nicht entschlüsselt werden"
            else -> "🔒 Couldn't decrypt this message"
        }

        /** Сколько раз одно устройство просит переотправить одно сообщение (сервер — до 3). */
        private const val RETRY_ASKS = 2
        private const val TO_SELF = "self"

        /** Правка в группе: смена устройств, затем новичок из обновлённого состава, затем верный набор. */
        private const val EDIT_ATTEMPTS = 3

        /** Сервисное «таймер исчезающих» (`svc`, e2e.md § «Исчезающие сообщения»). */
        const val SVC_TIMER = "dt"

        /** Сервисное «голос в опросе» (C-0070). */
        const val SVC_VOTE = "vote"

        /** Общее изменение покупок группы (C-0112). */
        const val SVC_SHOPPING = "shopping"

        /** Общее изменение календаря группы (C-0115). */
        const val SVC_CALENDAR = "calendar"

        /** Общее изменение альбома группы (C-0116). */
        const val SVC_ALBUM = "album"

        /** Общие данные группы: адрес группы внутри конверта обязателен. */
        val GROUP_DATA = setOf(SVC_SHOPPING, SVC_CALENDAR, SVC_ALBUM)

        /** Сервисное «опрос закрыт» (C-0070). */
        const val SVC_POLL_CLOSE = "poll_close"

        /** Сервисное «ключ кадров группового звонка» (C-0071). */
        const val SVC_CALL_KEY = "call_key"

        /** Сервисное «ключи эпох канала» (C-0073, channels.md § «Ключ канала»). */
        const val SVC_CHANNEL_KEY = "channel_key"

        /** Пачка `channel_key`: не больше конвертов (сервер — до 320 со своими). */
        const val CHANNEL_KEY_ENVELOPES = 280

        /** Пачка `channel_key`: тело запроса с запасом до 1 МБ. */
        const val CHANNEL_KEY_BYTES = 800_000

        /** base64: 3 байта → 4 знака. */
        const val BASE64_IN = 3
        const val BASE64_OUT = 4

        /** Заголовок конверта и шифр libsignal сверх содержимого, байт. */
        const val ENVELOPE_OVERHEAD = 400
        private const val CALL_KEY_RING = 16
        private const val CALL_KEY_BYTES = 32
        private val OUTDATED = BackendError.Http(409, BackendErrorCode.PEER_OUTDATED, "peer_outdated")

        /** Локальный отказ без понижения защиты, допускающий ручной повтор. */
        private val MISSING_KEYS = BackendError.Http(409, BackendErrorCode.E2E_REQUIRED, "e2e_required")

        private val JSON = Json {
            ignoreUnknownKeys = true
            explicitNulls = false
            encodeDefaults = true // `v` обязан быть в JSON (e2e.md) — iOS без него не разбирал содержимое
        }
    }
}

/**
 * Содержимое конверта (protocol/e2e.md § Содержимое): версия, текст и ключ шифрованного вложения.
 *
 * @property v версия формата.
 * @property text текст или подпись.
 * @property attachment ключ, тип, имя и размер шифрованного вложения.
 * @property g группа (C-0051): id группы — сверка, что конверт из этой группы.
 * @property n группа: имя отправителя (для тех, у кого он не в контактах).
 * @property m группа: упоминания участников (C-0052).
 * @property lp превью ссылки (C-0053, ADR-073).
 * @property vn видеокружок (C-0054, ADR-074): вложение — квадратное видео, показывается кругом.
 * @property sk свой стикер (C-0126, ADR-115): эмодзи; вложение-картинка показывается стикером.
 * @property dt срок исчезающего, секунды (C-0068, ADR-075); у сервисного — новый таймер чата.
 * @property svc сервисное сообщение: `dt` — таймер личного чата, `vote`/`poll_close` — опрос группы; иное — мимо.
 * @property poll опрос группы (C-0070, ADR-077).
 * @property st стикер (C-0072, ADR-079): `text` — его эмодзи.
 * @property p голос/закрытие: id опроса.
 * @property c голос: номера вариантов (пусто — отозвать).
 * @property ks ключи эпох канала (`channel_key`, C-0073): все эпохи.
 * @property shop тихое изменение списка покупок группы (C-0112).
 * @property cal тихое изменение календаря группы (C-0115).
 * @property alb тихое изменение альбома группы (C-0116).
 * @property ar отметка «Я дома / доехал» (C-0121).
 * @property loc геопозиция (C-0118).
 * @property sos SOS или отбой (C-0117).
 */
@Serializable
internal data class E2eContent(
    val v: Int = 1,
    val text: String? = null,
    val attachment: AttachmentKey? = null,
    val g: String? = null,
    val n: String? = null,
    val m: List<MentionDto>? = null,
    val lp: LinkPreviewDto? = null,
    val vn: Boolean? = null,
    val sk: String? = null,
    val dt: Int? = null,
    val svc: String? = null,
    val poll: PollContentDto? = null,
    val p: String? = null,
    val c: List<Int>? = null,
    val call: String? = null,
    val id: String? = null,
    val k: String? = null,
    val i: Int? = null,
    val st: StickerDto? = null,
    val shop: ShoppingDto? = null,
    val cal: CalendarDto? = null,
    val alb: AlbumDto? = null,
    val ks: List<ChannelEpochKeyDto>? = null,
    val ar: ArrivalDto? = null,
    val loc: LocationDto? = null,
    val sos: SosDto? = null,
)

/**
 * Упоминание в содержимом группы (`m`, protocol/groups.md § «Упоминания», C-0052).
 *
 * @property id `member_id` упомянутого.
 * @property o смещение «@Имя» в тексте (UTF-16).
 * @property l длина отрезка.
 */
@Serializable
internal data class MentionDto(val id: String, val o: Int, val l: Int) {
    /** Модель упоминания. */
    fun model(): ChatMention = ChatMention(id.lowercase(), o, l)

    /** Преобразование из моделей. */
    companion object {
        /** Список для содержимого; пустой — поля нет. */
        fun of(mentions: List<ChatMention>): List<MentionDto>? =
            mentions.takeIf { it.isNotEmpty() }?.map { MentionDto(it.memberId, it.offset, it.length) }
    }
}

/**
 * Превью ссылки в содержимом (`lp`, protocol/e2e.md § «Превью ссылок», C-0053).
 *
 * @property u ссылка ровно как в тексте.
 * @property t заголовок.
 * @property d описание.
 * @property s сайт.
 * @property img картинка превью — вложение этого сообщения.
 */
@Serializable
internal data class LinkPreviewDto(
    val u: String,
    val t: String? = null,
    val d: String? = null,
    val s: String? = null,
    val img: Boolean? = null,
) {
    /** Принятое превью: только годное для [text]; «картинка» — только если вложение и правда есть (ADR-073). */
    fun received(text: String?, hasAttachment: Boolean): LinkPreview? =
        model().takeIf { it.fits(text) }?.let { if (it.image && !hasAttachment) it.copy(image = false) else it }

    /** Модель превью; поля — в пределах протокола. */
    fun model(): LinkPreview = LinkPreview(
        url = u,
        title = t?.take(LinkPreview.TITLE_MAX),
        description = d?.take(LinkPreview.DESCRIPTION_MAX),
        site = s?.take(LinkPreview.SITE_MAX),
        image = img == true,
    )

    /** Преобразование из модели. */
    companion object {
        /** Запись модели. */
        fun of(preview: LinkPreview): LinkPreviewDto =
            LinkPreviewDto(preview.url, preview.title, preview.description, preview.site, preview.image.takeIf { it })

        /** `lp` отправляемого: годное для [text]; `img` — только если вложение [attachment] и правда уходит. */
        fun sent(preview: LinkPreview?, text: String?, attachment: AttachmentKey?): LinkPreviewDto? =
            preview?.takeIf { it.fits(text) }?.let { of(if (attachment == null) it.copy(image = false) else it) }
    }
}
