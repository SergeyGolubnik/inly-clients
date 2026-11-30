/*
 * CallSignal.kt
 * Inly Android · Services · Звонки
 *
 * Что делает: JSON-сообщение реле от сервера (GlassesVoice `backend/API.md` «Реле»): hello/state, присоединение и
 * обрыв собеседника, удержание, «звук выкл.», субтитры, предупреждения о пределе, ошибка.
 * Зачем: движок реагирует на типизированные события, а не на словари; неизвестный тип пропускается — новые поля и
 * сообщения сервера старым сборкам не мешают (ADR-A11).
 * Связи: разбирает CallSignalParser; читают CallSignalClient и LiveCallEngine. Аналог на iOS — CallSignal.swift.
 */

package chat.inly.messenger.services.call

/** Сообщение реле от сервера. */
internal sealed interface CallSignal {
    /**
     * Подключение к реле принято.
     *
     * @property leg моя нога: `caller` или `callee`.
     * @property state состояние звонка.
     */
    data class Hello(val leg: String, val state: CallServerState) : CallSignal

    /**
     * Состояние звонка изменилось.
     *
     * @property state новое состояние.
     */
    data class State(val state: CallServerState) : CallSignal

    /**
     * Собеседник подключился или вернулся после обрыва.
     *
     * @property restored вернулся после обрыва.
     */
    data class PeerJoined(val restored: Boolean) : CallSignal

    /** Связь собеседника оборвалась — ждём его переподключения. */
    data object PeerDegraded : CallSignal

    /**
     * Собеседник поставил звонок на удержание или снял.
     *
     * @property on на удержании.
     */
    data class PeerHold(val on: Boolean) : CallSignal

    /**
     * Собеседник выключил или включил микрофон.
     *
     * @property on микрофон выключен.
     */
    data class PeerMute(val on: Boolean) : CallSignal

    /**
     * Предупреждение сервера.
     *
     * @property kind `free_limit_warning` или `max_duration_warning`.
     * @property secondsLeft сколько секунд осталось.
     */
    data class Warning(val kind: String, val secondsLeft: Int) : CallSignal

    /**
     * Собеседник включил или выключил камеру; звонящий мог перевести видео на реле (этап G).
     *
     * @property on камера включена.
     * @property transport `webrtc`, `relay` или `null` — собеседник не называет транспорт (его решает звонящий).
     */
    data class Video(val on: Boolean, val transport: String?) : CallSignal

    /**
     * Предложение WebRTC от звонящего.
     *
     * @property sdp описание сессии.
     */
    data class SdpOffer(val sdp: String) : CallSignal

    /**
     * Ответ WebRTC от вызываемого.
     *
     * @property sdp описание сессии.
     */
    data class SdpAnswer(val sdp: String) : CallSignal

    /**
     * Кандидат ICE собеседника (trickle).
     *
     * @property candidate строка кандидата.
     * @property mid идентификатор медиа-секции.
     * @property index номер медиа-секции.
     */
    data class Ice(val candidate: String, val mid: String?, val index: Int) : CallSignal

    /** Собеседник просит ключевой кадр (видео через реле). */
    data object Keyframe : CallSignal

    /**
     * Ошибка сервера в сокете.
     *
     * @property code код ошибки.
     */
    data class Error(val code: String) : CallSignal
}
