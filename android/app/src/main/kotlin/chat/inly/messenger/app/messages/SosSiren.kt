/*
 * SosSiren.kt
 * Inly Android · App · Сообщения
 *
 * Что делает: играет сигнал чужого SOS с громкостью будильника, пока уведомление на месте, но не дольше самой записи.
 * Зачем: One UI на Samsung при вибрации не играет звук уведомлений, даже с USAGE_ALARM (ERR-0381). Поэтому канал SOS
 * беззвучный, а сигнал приложение ведёт само, одинаково на всех телефонах.
 * Связи: вызывает MessagePushHandler; канал — NotificationChannels.
 */

package chat.inly.messenger.app.messages

import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import chat.inly.messenger.core.R
import chat.inly.messenger.core.constants.NotificationIds
import chat.inly.messenger.core.logging.AppLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.IOException

/**
 * Сигнал чужого SOS.
 *
 * @property context контекст приложения.
 * @property scope область приложения: в ней идёт наблюдение за уведомлением.
 */
class SosSiren(private val context: Context, private val scope: CoroutineScope) {
    /** Играющая запись. */
    private var player: MediaPlayer? = null

    /** Наблюдение за уведомлением: сняли — сигнал замолкает. */
    private var watch: Job? = null

    /** Начинает сигнал для уже показанного уведомления с меткой [tag]; новый SOS начинает запись сначала. */
    @Synchronized
    fun start(tag: String) {
        stop()
        val manager = context.getSystemService(NotificationManager::class.java)
        // Канал выключен человеком в настройках телефона: он не хочет ни уведомления, ни звука.
        val importance = manager.getNotificationChannel(NotificationIds.SOS_CHANNEL)?.importance
        if (importance == NotificationManager.IMPORTANCE_NONE) return
        val next = MediaPlayer()
        try {
            next.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            context.resources.openRawResourceFd(R.raw.sos_alert).use {
                next.setDataSource(it.fileDescriptor, it.startOffset, it.length)
            }
            next.setOnCompletionListener { finished(it) }
            next.prepare()
            next.start()
        } catch (error: IOException) {
            next.release()
            AppLog.note("sos: сигнал не запущен (${error.javaClass.simpleName})")
            return
        }
        player = next
        watch = scope.launch {
            // Уведомление появляется в списке не сразу после показа.
            delay(SETTLE_MS)
            while (manager.activeNotifications.any { it.id == NotificationIds.SOS_NOTIFICATION && it.tag == tag }) {
                delay(CHECK_MS)
            }
            finished(next)
        }
    }

    /** Замолкает; вызывать только под замком. */
    private fun stop() {
        watch?.cancel()
        watch = null
        player?.release()
        player = null
    }

    /** Останавливает [ended], если с тех пор не начался новый сигнал. */
    @Synchronized
    private fun finished(ended: MediaPlayer) {
        if (player === ended) stop()
    }

    /** Паузы наблюдения. */
    private companion object {
        const val SETTLE_MS = 1000L
        const val CHECK_MS = 500L
    }
}
