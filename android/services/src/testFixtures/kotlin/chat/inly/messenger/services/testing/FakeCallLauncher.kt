/*
 * FakeCallLauncher.kt
 * Inly Android · Services · Тестовые заглушки
 *
 * Что делает: начало звонков в памяти для тестов ViewModel и превью: записывает, кому звонили.
 * Зачем: экраны «Общения» проверяются без движка звонков.
 * Связи: подменяет CallLauncher; используют тесты ChatsViewModel, ContactViewModel, IncomingLinkViewModel.
 */

package chat.inly.messenger.services.testing

import chat.inly.messenger.services.call.CallLauncher
import chat.inly.messenger.services.call.CallPlacement

/** Начало звонков в памяти. */
public class FakeCallLauncher : CallLauncher {
    /** Видеозвонок возможен на этом «телефоне». */
    override var videoSupported: Boolean = true

    /** Звонки по порядку. */
    public val placements: MutableList<CallPlacement> = mutableListOf()

    /** Ссылки-звонки, которые отклонили. */
    public val declined: MutableList<String> = mutableListOf()

    /** Запоминает звонок. */
    override suspend fun place(placement: CallPlacement) {
        placements += placement
    }

    /** Запоминает отклонение. */
    override suspend fun declineLinkCall(callId: String) {
        declined += callId
    }
}
