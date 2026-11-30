/*
 * StubVideoPeerLink.kt
 * Inly Android · Services · Отладка · Сервер-заглушка
 *
 * Что делает: peer connection без сети: предложение и ответ — условные строки, ICE «соединяется» через треть секунды,
 * путь — напрямую.
 * Зачем: ход видеосессии (предложение, таймеры, `video_path`) идёт на эмуляторе так же, как с живым собеседником.
 * Связи: создаёт StubVideoMedia; события отдаёт VideoPeerListener (главный поток).
 */

package chat.inly.messenger.services.stub

import android.os.Handler
import android.os.Looper
import chat.inly.messenger.services.call.video.VideoIceState
import chat.inly.messenger.services.call.video.VideoPath
import chat.inly.messenger.services.call.video.VideoPeerLink
import chat.inly.messenger.services.call.video.VideoPeerListener

/**
 * Peer connection-заглушка.
 *
 * @property listener события для сессии.
 * @property onConnected ICE «соединился»: заглушка собеседника начинает слать кадры.
 */
internal class StubVideoPeerLink(
    private val listener: VideoPeerListener,
    private val onConnected: () -> Unit,
) : VideoPeerLink {
    /** Главный поток. */
    private val main = Handler(Looper.getMainLooper())

    /** Закрыт. */
    private var closed = false

    /** Предложение: условная строка, ICE соединится. */
    override suspend fun createOffer(restart: Boolean): String {
        connectSoon()
        return STUB_SDP
    }

    /** Ответ: условная строка, ICE соединится. */
    override suspend fun acceptOffer(sdp: String): String {
        connectSoon()
        return STUB_SDP
    }

    /** Ответ собеседника принят. */
    override suspend fun acceptAnswer(sdp: String): Boolean = true

    /** Кандидаты не нужны. */
    override fun addCandidate(candidate: String, mid: String?, index: Int) = Unit

    /** Камера идёт — заглушке всё равно. */
    override fun setSending(on: Boolean) = Unit

    /** Путь: напрямую. */
    override suspend fun path(): VideoPath = VideoPath.P2P

    /** Микрофон заглушки: ничего не делает. */
    override fun setAudioEnabled(on: Boolean) = Unit

    /** Закрывает заглушку. */
    override fun close() {
        closed = true
    }

    /** Через треть секунды ICE «соединён». */
    private fun connectSoon() {
        main.postDelayed(
            {
                if (!closed) {
                    onConnected()
                    listener.onIceState(VideoIceState.CONNECTED)
                }
            },
            CONNECT_MILLIS,
        )
    }

    /** Значения заглушки. */
    private companion object {
        /** Условное описание сессии. */
        const val STUB_SDP = "v=0 stub"

        /** Через сколько «соединяемся», мс. */
        const val CONNECT_MILLIS = 300L
    }
}
