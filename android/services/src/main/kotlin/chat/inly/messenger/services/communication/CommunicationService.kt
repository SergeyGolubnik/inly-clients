/*
 * CommunicationService.kt
 * Inly Android · Services · Общение
 *
 * Что делает: описывает «Общение» для экранов: список контактов, приглашения (код, ссылка, QR), погашение кода,
 * блок и удаление контакта, «Заблокированные».
 * Зачем: ViewModel работают с интерфейсом; сеть, токен устройства и локальные данные скрыты внутри.
 * Связи: реализует BackendCommunicationService; пользуются Чаты, Приглашение, Контакт, Настройки; локальные метки —
 * CommunicationPreferences. Аналог на iOS — CommunicationService.swift.
 */

package chat.inly.messenger.services.communication

import chat.inly.messenger.models.communication.ActiveInvite
import chat.inly.messenger.models.communication.BlockRecord
import chat.inly.messenger.models.communication.InviteTicket
import chat.inly.messenger.models.communication.LinkInfo
import chat.inly.messenger.models.communication.RedeemResult
import kotlinx.coroutines.flow.StateFlow

/** Контакты и приглашения. */
@Suppress("TooManyFunctions") // контакты, приглашения, блоки и событие «ссылка отправлена» — один сервис «Общения»
public interface CommunicationService {
    /** Список контактов. */
    public val state: StateFlow<CommunicationState>

    /** Загружает контакты с сервера; параллельный вызов ждёт идущего. */
    public suspend fun refresh()

    /**
     * Новый код контакта для «Моего QR»: свой язык и имя — из настроек.
     * Не отменяется сменой экрана: вызывающий запускает его в `viewModelScope` (ERR-0235 iOS).
     */
    public suspend fun createInvite(): CommunicationResult<InviteTicket>

    /** Действующие приглашения устройства: «Мои приглашения» на экране «Добавить контакт». */
    public suspend fun invites(): CommunicationResult<List<ActiveInvite>>

    /** Отзывает свой код [code] и возвращает итог: лист «Мои приглашения» показывает причину отказа. */
    public suspend fun revokeInvite(code: String): CommunicationResult<Unit>

    /** Состояние ссылки [code] глазами этого устройства. */
    public suspend fun link(code: String): CommunicationResult<LinkInfo>

    /**
     * Гасит код [code]; при успехе список контактов обновляется. [via] — как получен код (`qr`, `link` или
     * `manual_code`): уходит в аналитику без самого кода.
     */
    public suspend fun redeem(code: String, via: String = "manual_code"): CommunicationResult<RedeemResult>

    /** Блокирует или разблокирует контакт [contactId]; при успехе список обновляется. */
    public suspend fun setBlocked(contactId: String, blocked: Boolean): CommunicationResult<Unit>

    /**
     * Меняет поля контакта [contactId]: «Без звука» [muted] (сервер не шлёт пуш); `null` — поле не меняется.
     * При успехе список обновляется.
     */
    public suspend fun updateContact(contactId: String, muted: Boolean? = null): CommunicationResult<Unit>

    /** Удаляет контакт [contactId] и его метку; при успехе список обновляется. */
    public suspend fun deleteContact(contactId: String): CommunicationResult<Unit>

    /** «Заблокированные»: контакты и гости по ссылке. */
    public suspend fun blocks(): CommunicationResult<List<BlockRecord>>

    /** Снимает блок [blockId]; при успехе список контактов обновляется. */
    public suspend fun unblock(blockId: String): CommunicationResult<Unit>
}
