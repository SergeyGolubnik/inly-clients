/*
 * LiveCallLauncher.kt
 * Inly Android · Services · Звонки
 *
 * Что делает: собирает заявку на звонок и отдаёт её движку: выбор из листа набора (кому, видео) плюс имя для страницы
 * собеседника (если разрешено) и признак «имя в превью».
 * Зачем: имя уходит на сервер только по явному «Показывать моё имя», а ключ идемпотентности делает повтор запроса тем
 * же звонком.
 * Связи: реализует CallLauncher; пользуется CallService, CommunicationPreferences, CallBackend.
 */

package chat.inly.messenger.services.call

import chat.inly.messenger.models.call.CallRequest
import chat.inly.messenger.services.communication.CommunicationPreferences
import java.util.UUID

/**
 * Начало звонков.
 *
 * @property calls движок звонков.
 * @property preferences имя и «Показывать моё имя» на телефоне.
 * @property backend сервер звонков: «Отклонить» ссылку.
 * @property newId новый ключ идемпотентности (UUID); тесты подставляют свой.
 */
internal class LiveCallLauncher(
    private val calls: CallService,
    private val preferences: CommunicationPreferences,
    private val backend: CallBackend,
    private val newId: () -> String = { UUID.randomUUID().toString().lowercase() },
) : CallLauncher {
    /** Видеозвонок возможен на этом телефоне. */
    override val videoSupported: Boolean
        get() = calls.supportsVideo

    /** Звонок по выбору [placement]. */
    override suspend fun place(placement: CallPlacement) {
        calls.call(request(placement))
    }

    /** «Отклонить» ссылку-звонок. */
    override suspend fun declineLinkCall(callId: String) {
        backend.decline(callId)
    }

    /** Заявка на звонок: выбор человека, имя — только при «Показывать моё имя». */
    private fun request(placement: CallPlacement): CallRequest {
        // Данные «Общения» на телефоне: имя и «Показывать моё имя».
        val prefs = preferences.prefs.value
        return CallRequest(
            target = placement.target,
            clientId = newId(),
            label = prefs.trimmedName?.takeIf { prefs.showName },
            previewName = prefs.showName,
            video = placement.video,
        )
    }
}
