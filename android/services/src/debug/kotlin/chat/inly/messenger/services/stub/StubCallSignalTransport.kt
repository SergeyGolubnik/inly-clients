/*
 * StubCallSignalTransport.kt
 * Inly Android · Services · Отладка · Сервер-заглушка
 *
 * Что делает: разыгрывает сигналинг звонка без сети по сценарию из адреса (`?mode=…`): собеседник отвечает через пару
 * секунд, звонок по ссылке (гость открывает её и отвечает), не отвечает, отклоняет, связь обрывается один раз; звук и
 * видео идут в WebRTC, по сокету — только сигналы.
 * Зачем: `--ez stubBackend true` — звонок, экран звонка, переподключение и конец проверяются на эмуляторе без боевого
 * сервера и без второго телефона (блок E паритета).
 * Связи: реализует CallSignalTransport; создаёт stubCallSignalTransport (граф сервисов); сценарии — StubCallRoutes.
 */

package chat.inly.messenger.services.stub

import chat.inly.messenger.services.call.CallSignalTransport
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** Фабрика сокетов-заглушек: один новый сокет на звонок. */
internal fun stubCallSignalTransport(): (() -> CallSignalTransport)? = { StubCallSignalTransport() }

/** Реле-заглушка со сценариями. */
internal class StubCallSignalTransport : CallSignalTransport {
    /** Поток сценария: задержки в секундах, как у живого собеседника. */
    private val timer = Executors.newSingleThreadScheduledExecutor { task ->
        Thread(task, "stub-call-relay").apply { isDaemon = true }
    }

    /** Слушатель текущего подключения; `null` — закрыто. */
    @Volatile
    private var listener: CallSignalTransport.Listener? = null

    /** Сценарий текущего звонка. */
    private var mode = ""

    /** Сколько раз подключались (второе — переподключение после обрыва). */
    private var connects = 0

    /** Звонок «Видео»: собеседник включает камеру сразу после ответа. */
    private var videoCall = false

    /** Разговор идёт: «собеседник» отвечает на команды камеры и на отбой. */
    @Volatile
    private var talking = false

    /** Открывает «сокет» и запускает сценарий. */
    override fun connect(url: String, token: String, listener: CallSignalTransport.Listener) {
        this.listener = listener
        mode = url.substringAfter("mode=", MODE_ANSWER).substringBefore('&')
        videoCall = url.contains("video=1")
        connects += 1
        // Подключение, а не первое: разговор продолжается без новых представлений.
        val reconnect = connects > 1
        timer.schedule({ opened(reconnect) }, OPEN_DELAY_MILLIS, TimeUnit.MILLISECONDS)
    }

    /** Команды приложения: отбой кончает звонок, остальное принимается молча. */
    override fun sendText(text: String): Boolean {
        // Слушатель текущего подключения; закрыто — отправлять некуда.
        val target = listener ?: return false
        if (text.contains("\"type\":\"video\"") && text.contains("\"on\":true") && talking) {
            // Моя камера включилась — «собеседник» отвечает своей.
            timer.schedule({ if (talking) target.onText(PEER_CAMERA_ON) }, REPLY_DELAY_MILLIS, TimeUnit.MILLISECONDS)
        }
        if (text.contains("\"hangup\"")) {
            talking = false
            target.onText(state("ended", "hangup_caller"))
        }
        return true
    }

    /** Закрывает «сокет» без события. */
    override fun close() {
        listener = null
        talking = false
        timer.shutdown()
    }

    /** Сокет «открылся»: разыгрываем сценарий. */
    private fun opened(reconnect: Boolean) {
        // Слушатель текущего подключения; закрыто — сценарий не нужен.
        val target = listener ?: return
        target.onOpen()
        if (reconnect) {
            // После обрыва сервер повторно называет состояние: звонок идёт.
            talking = true
            target.onText(hello("active"))
            return
        }
        when (mode) {
            MODE_ANSWERED -> activate(0)
            MODE_LINK -> ring {
                later(LINK_OPENS_SECONDS) { listener?.onText("""{"type":"peer_joined"}""") }
                activate(LINK_ANSWER_SECONDS)
            }
            MODE_NO_ANSWER -> ring { end(NO_ANSWER_SECONDS, "ring_timeout") }
            MODE_DECLINE -> ring { end(DECLINE_SECONDS, "declined") }
            MODE_FLAKY -> ring {
                activate(ANSWER_SECONDS)
                later(ANSWER_SECONDS + FLAKY_DROPS_AFTER_SECONDS) { listener?.onClosed(CODE_ABNORMAL, "stub drop") }
            }
            else -> ring { activate(ANSWER_SECONDS) }
        }
    }

    /** Вызываем: `hello` со звонящим и затем сценарий [next]. */
    private fun ring(next: () -> Unit) {
        listener?.onText(hello("ringing"))
        next()
    }

    /** Через [seconds] собеседник отвечает. */
    private fun activate(seconds: Int) {
        later(seconds) {
            talking = true
            listener?.onText(state("active", null))
            // Звонок «Видео»: камера собеседника включается сразу.
            if (videoCall) later(PEER_VIDEO_SECONDS) { listener?.onText(PEER_CAMERA_ON) }
        }
    }

    /** Через [seconds] звонок кончается причиной [reason]. */
    private fun end(seconds: Int, reason: String) {
        later(seconds) {
            talking = false
            listener?.onText(state("ended", reason))
        }
    }

    /** Выполняет [task] через [seconds]. */
    private fun later(seconds: Int, task: () -> Unit) {
        timer.schedule({ if (listener != null) task() }, seconds.toLong(), TimeUnit.SECONDS)
    }

    /** `hello` сервера: нога и состояние. */
    private fun hello(state: String): String =
        """{"type":"hello","leg":"caller","state":"$state","answered_at":${epochSeconds()}}"""

    /** `state` сервера. */
    private fun state(state: String, reason: String?): String = buildString {
        append("""{"type":"state","state":"$state","answered_at":${epochSeconds()}""")
        if (reason != null) append(""","reason":"$reason"""")
        append("}")
    }

    /** Секунды Unix. */
    private fun epochSeconds(): Long = System.currentTimeMillis() / MILLIS_IN_SECOND

    /** Постоянные значения заглушки. */
    private companion object {
        /** Сценарий: собеседник отвечает. */
        const val MODE_ANSWER = "answer"

        /** Сценарий: ответили мы. */
        const val MODE_ANSWERED = "answered"

        /** Сценарий: звонок по ссылке. */
        const val MODE_LINK = "link"

        /** Сценарий: не отвечает. */
        const val MODE_NO_ANSWER = "noanswer"

        /** Сценарий: отклоняет. */
        const val MODE_DECLINE = "decline"

        /** Сценарий: связь обрывается один раз. */
        const val MODE_FLAKY = "flaky"

        /** Камера «собеседника» включилась (WebRTC). */
        const val PEER_CAMERA_ON = """{"type":"video","on":true,"transport":"webrtc"}"""

        /** Через сколько секунд после ответа «собеседник» включает камеру в звонке «Видео». */
        const val PEER_VIDEO_SECONDS = 1

        /** Через сколько мс «сокет открывается». */
        const val OPEN_DELAY_MILLIS = 50L

        /** Через сколько мс «собеседник» отвечает на команду. */
        const val REPLY_DELAY_MILLIS = 300L

        /** Через сколько секунд отвечает контакт. */
        const val ANSWER_SECONDS = 2

        /** Через сколько секунд гость открывает ссылку. */
        const val LINK_OPENS_SECONDS = 4

        /** Через сколько секунд гость отвечает по ссылке. */
        const val LINK_ANSWER_SECONDS = 5

        /** Через сколько секунд «не отвечает» кончается. */
        const val NO_ANSWER_SECONDS = 8

        /** Через сколько секунд собеседник отклоняет. */
        const val DECLINE_SECONDS = 2

        /** Через сколько секунд после ответа связь обрывается. */
        const val FLAKY_DROPS_AFTER_SECONDS = 4

        /** Код обрыва без закрытия. */
        const val CODE_ABNORMAL = 1006

        /** Миллисекунд в секунде. */
        const val MILLIS_IN_SECOND = 1_000L
    }
}
