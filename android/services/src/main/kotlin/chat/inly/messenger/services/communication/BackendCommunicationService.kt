/*
 * BackendCommunicationService.kt
 * Inly Android · Services · Общение
 *
 * Что делает: исполняет операции «Общения» через сервер: контакты, приглашения, погашение, блоки; метки и имя берёт
 * из локального хранилища.
 * Зачем: единственное место, где отказ сервера превращается в причину с текстом, а список контактов обновляется
 * после каждого изменения.
 * Связи: реализует CommunicationService; пользуется CommunicationBackend и CommunicationPreferences; язык
 * интерфейса — через [interfaceLanguage].
 */

package chat.inly.messenger.services.communication

import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.models.communication.ActiveInvite
import chat.inly.messenger.models.communication.BlockRecord
import chat.inly.messenger.models.communication.InviteTicket
import chat.inly.messenger.models.communication.LinkInfo
import chat.inly.messenger.models.communication.RedeemResult
import chat.inly.messenger.services.backend.BackendResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Контакты и приглашения через сервер.
 *
 * @property backend маршруты сервера.
 * @property preferences локальные данные: имя, метки.
 * @property interfaceLanguage язык интерфейса — «свой язык» приглашения, если не выбран другой.
 */
@Suppress("TooManyFunctions") // реализует весь CommunicationService
internal class BackendCommunicationService(
    private val backend: CommunicationBackend,
    private val preferences: CommunicationPreferences,
    private val interfaceLanguage: () -> String,
) : CommunicationService {
    /** Состояние контактов. */
    private val _state = MutableStateFlow(CommunicationState())

    /** Состояние контактов только для чтения. */
    override val state: StateFlow<CommunicationState> = _state.asStateFlow()

    /** Замок загрузки списка: два экрана не грузят его одновременно. */
    private val refreshLock = Mutex()

    /** Загрузка списка: идущая загрузка не дублируется. */
    override suspend fun refresh() {
        if (refreshLock.isLocked) return
        refreshLock.withLock {
            _state.update { it.copy(isLoading = true) }
            when (val reply = backend.contacts()) {
                is BackendResult.Success -> _state.value = CommunicationState(reply.value, isLoaded = true)
                is BackendResult.Failure -> {
                    // Причина отказа.
                    val failure = CommunicationFailure.from(reply.error)
                    AppLog.note("общение: список контактов не загружен ($failure)")
                    _state.update { it.copy(isLoading = false, failure = failure) }
                }
            }
        }
    }

    /** Новый код: имя — из настроек, язык — свой или интерфейса. */
    override suspend fun createInvite(): CommunicationResult<InviteTicket> {
        // Локальные данные: имя пригласившего и свой язык.
        val prefs = preferences.prefs.value
        return result(
            backend.createInvite(
                language = prefs.myLanguage ?: interfaceLanguage(),
                label = prefs.trimmedName,
            ),
        )
    }

    /** Действующие приглашения устройства. */
    override suspend fun invites(): CommunicationResult<List<ActiveInvite>> = result(backend.listInvites())

    /** Отзыв кода: итог нужен листу «Мои приглашения», чтобы показать причину отказа. */
    override suspend fun revokeInvite(code: String): CommunicationResult<Unit> =
        result(backend.revokeInvite(code))

    /** Ссылка глазами устройства. */
    override suspend fun link(code: String): CommunicationResult<LinkInfo> = result(backend.link(code))

    /** Погашение; контакт сразу попадает в список. */
    override suspend fun redeem(code: String, via: String): CommunicationResult<RedeemResult> {
        // Итог сервера.
        val outcome = result(backend.redeem(code))
        if (outcome is CommunicationResult.Done) {
            AppLog.note("общение: контакт добавлен")
            refresh()
        }
        return outcome
    }

    /** Блок или разблок. */
    override suspend fun setBlocked(contactId: String, blocked: Boolean): CommunicationResult<Unit> {
        // Итог сервера.
        val outcome = result(backend.setBlocked(contactId, blocked))
        return refreshed(outcome)
    }

    /** «Без звука» у контакта. */
    override suspend fun updateContact(contactId: String, muted: Boolean?): CommunicationResult<Unit> =
        refreshed(result(backend.updateContact(contactId, muted = muted)))

    /** Удаление контакта вместе с меткой. */
    override suspend fun deleteContact(contactId: String): CommunicationResult<Unit> {
        // Итог сервера.
        val outcome = result(backend.deleteContact(contactId))
        if (outcome is CommunicationResult.Done) preferences.setLabel(contactId, "")
        return refreshed(outcome)
    }

    /** Блоки устройства. */
    override suspend fun blocks(): CommunicationResult<List<BlockRecord>> = result(backend.blocks())

    /** Снятие блока. */
    override suspend fun unblock(blockId: String): CommunicationResult<Unit> =
        refreshed(result(backend.unblock(blockId)))

    /** После успешного изменения обновляет список; отказ возвращает как есть. */
    private suspend fun <T> refreshed(outcome: CommunicationResult<T>): CommunicationResult<T> {
        if (outcome is CommunicationResult.Done) refresh()
        return outcome
    }

    /** Итог клиента сервера как итог «Общения». */
    private fun <T> result(reply: BackendResult<T>): CommunicationResult<T> = when (reply) {
        is BackendResult.Success -> CommunicationResult.Done(reply.value)
        is BackendResult.Failure -> CommunicationResult.Failed(CommunicationFailure.from(reply.error))
    }
}
