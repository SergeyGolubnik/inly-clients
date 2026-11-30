/*
 * FakeCallService.kt
 * Inly Android · Services · Тестовые заглушки
 *
 * Что делает: звонки в памяти для тестов ViewModel и превью: состояние задаёт тест, обращения записываются.
 * Зачем: экран звонка проверяется без движка, сокета и звука.
 * Связи: подменяет CallService; используют тесты CallViewModel и превью экрана звонка.
 */

package chat.inly.messenger.services.testing

import chat.inly.messenger.models.call.CallIncoming
import chat.inly.messenger.models.call.CallPhase
import chat.inly.messenger.models.call.CallRequest
import chat.inly.messenger.services.call.CallControl
import chat.inly.messenger.services.call.CallService
import chat.inly.messenger.services.call.CallState
import chat.inly.messenger.services.call.video.CallVideoSurfaces
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Звонки в памяти.
 *
 * @param initial состояние звонка на старте.
 */
public class FakeCallService(initial: CallState = CallState()) : CallService {
    /** Изменяемое состояние; тест задаёт его напрямую. */
    public val mutableState: MutableStateFlow<CallState> = MutableStateFlow(initial)

    /** Состояние звонка. */
    override val state: StateFlow<CallState> = mutableState

    /** Экраны видео текущего «звонка»; `null` — видео нет. */
    override var videoSurfaces: CallVideoSurfaces? = null

    /** Заявки на исходящие звонки по порядку. */
    public val calls: MutableList<CallRequest> = mutableListOf()

    /** Входящие, о которых сообщили. */
    public val incomings: MutableList<CallIncoming> = mutableListOf()

    /** Управление, которое просили, по порядку. */
    public val controls: MutableList<CallControl> = mutableListOf()

    /** Сколько раз отвечали на входящий. */
    public var answers: Int = 0
        private set

    /** Ответы по ссылке: id звонка и имя. */
    public val linkAnswers: MutableList<Pair<String, String?>> = mutableListOf()

    /** Сколько раз клали трубку. */
    public var hangUps: Int = 0
        private set

    /** «Перезвонить»: с переводом или без. */
    public val recalls: MutableList<Int> = mutableListOf()

    /** Сколько раз закрывали экран конца. */
    public var dismissals: Int = 0
        private set

    /** Блок гостя удался. */
    public var blockGuestResult: Boolean = true

    /** Запоминает заявку. */
    override suspend fun call(request: CallRequest) {
        calls += request
    }

    /** Запоминает входящий. */
    override suspend fun receiveIncoming(incoming: CallIncoming) {
        incomings += incoming
    }

    /** Отвечает. */
    override suspend fun answerIncoming(): Boolean {
        answers += 1
        return true
    }

    /** Запоминает ответ по ссылке. */
    override suspend fun answerByLink(callId: String, peerName: String?) {
        linkAnswers += callId to peerName
    }

    /** Кладёт трубку: звонок кончен. */
    override fun hangUp() {
        hangUps += 1
    }

    /** Запоминает управление. */
    override fun perform(control: CallControl) {
        controls += control
    }

    /** Запоминает «Перезвонить». */
    override suspend fun recall() {
        recalls += 1
    }

    /** Закрывает экран конца. */
    override fun dismissEnded() {
        dismissals += 1
        // Состояние до закрытия: закрывается только экран конца.
        val current = mutableState.value
        if (current.phase is CallPhase.Ended) mutableState.value = CallState(serial = current.serial)
    }

    /** Блок гостя. */
    override suspend fun blockGuest(): Boolean = blockGuestResult
}
