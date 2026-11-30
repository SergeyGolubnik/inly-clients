/*
 * FakeVideoMedia.kt
 * Inly Android · Services · Тесты · Видеозвонок
 *
 * Что делает: заменяет «железо» видео в тестах — камеру, peer connection и экраны: записывает обращения и отвечает
 * так, как задал тест.
 * Зачем: логика видеосессии (предложение и ответ, таймеры ICE) проверяется без libwebrtc и камеры.
 * Связи: подменяет VideoMedia и VideoMediaProvider; используют VideoCallSessionTest, LiveCallEngineVideoTest.
 */

package chat.inly.messenger.services.call.video

import android.content.Context
import android.view.View

/** «Железо» видео в памяти. */
internal class FakeVideoMedia : VideoMedia {
    /** Экран-пустышка. */
    private class Surface : CallVideoSurface {
        /** В тестах `View` не создаётся. */
        override fun createView(context: Context): View = error("в тестах экран не создаётся")

        /** Освобождать нечего. */
        override fun releaseView(view: View) = Unit
    }

    /**
     * Peer connection в памяти.
     *
     * @property listener события, которые тест отдаёт сессии.
     */
    inner class Link(val listener: VideoPeerListener) : VideoPeerLink {
        /** Предложения, которые просили. */
        val offers = mutableListOf<Boolean>()

        /** Принятые предложения. */
        val acceptedOffers = mutableListOf<String>()

        /** Принятые ответы. */
        val acceptedAnswers = mutableListOf<String>()

        /** Кандидаты собеседника. */
        val candidates = mutableListOf<Triple<String, String?, Int>>()

        /** Моя камера идёт в peer connection. */
        var cameraSent = false

        /** Закрыт. */
        var closed = false

        /** Предложение не создаётся. */
        var offerFails = false

        /** Путь по выбранной паре. */
        var path: VideoPath? = VideoPath.P2P

        /** Предложение. */
        override suspend fun createOffer(restart: Boolean): String? {
            offers += restart
            return if (offerFails) null else "offer-${offers.size}"
        }

        /** Ответ на предложение. */
        override suspend fun acceptOffer(sdp: String): String {
            acceptedOffers += sdp
            return "answer"
        }

        /** Ответ собеседника. */
        override suspend fun acceptAnswer(sdp: String): Boolean {
            acceptedAnswers += sdp
            return true
        }

        /** Кандидат собеседника. */
        override fun addCandidate(candidate: String, mid: String?, index: Int) {
            candidates += Triple(candidate, mid, index)
        }

        /** Микрофон в peer connection. */
        var audioSent = true

        /** Микрофон идёт или нет. */
        override fun setAudioEnabled(on: Boolean) {
            audioSent = on
        }

        /** Моя камера идёт или нет. */
        override fun setSending(on: Boolean) {
            cameraSent = on
        }

        /** Путь. */
        override suspend fun path(): VideoPath? = path

        /** Закрыть. */
        override fun close() {
            closed = true
        }
    }

    /** Экран собеседника. */
    override val remote: CallVideoSurface = Surface()

    /** Экран своей камеры. */
    override val local: CallVideoSurface = Surface()

    /** Первый кадр собеседника. */
    override var onRemoteFrame: (() -> Unit)? = null

    /** Разрешение камеры выдано. */
    var cameraGranted = true

    /** Камера открывается. */
    var cameraOpens = true

    /** Камера включена сейчас. */
    var cameraOn = false

    /** Какая камера: фронтальная. */
    var front = true

    /** Сколько раз камеру открывали. */
    var cameraStarts = 0

    /** Маршруты кадров камеры: идёт ли отправка, по порядку. */
    val routes = mutableListOf<Boolean>()

    /** Все peer connection по порядку. */
    val links = mutableListOf<Link>()

    /** Peer connection не создаётся. */
    var peerFails = false

    /** Сколько раз очищали экран собеседника. */
    var clears = 0

    /** Закрыто. */
    var closed = false

    /** Последний peer connection. */
    val link: Link
        get() = links.last()

    /** Разрешение камеры. */
    override fun cameraAllowed(): Boolean = cameraGranted

    /** Включение камеры. */
    override suspend fun startCamera(front: Boolean): Boolean {
        cameraStarts += 1
        this.front = front
        cameraOn = cameraOpens
        return cameraOpens
    }

    /** Выключение камеры. */
    override fun stopCamera() {
        cameraOn = false
    }

    /** Маршрут кадров. */
    override fun routeLocal(sending: Boolean) {
        routes += sending
    }

    /** Новый peer connection. */
    override suspend fun openPeer(ice: VideoIceConfig, listener: VideoPeerListener): VideoPeerLink? {
        if (peerFails) return null
        return Link(listener).also { links += it }
    }

    /** Очистка экрана собеседника. */
    override fun clearRemote() {
        clears += 1
    }

    /** Закрытие. */
    override fun close() {
        closed = true
    }
}
