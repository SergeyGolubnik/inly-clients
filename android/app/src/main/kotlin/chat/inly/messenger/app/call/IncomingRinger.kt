package chat.inly.messenger.app.call

import android.content.Context
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator

/** Мелодия и вибрация входящего, пока окно звонка на экране и уведомление снято (ERR-0069). */
class IncomingRinger(private val context: Context) {
    /** Играющая мелодия. */
    private var ringtone: Ringtone? = null

    /** Вибромотор, если вибрация идёт. */
    private var vibrator: Vibrator? = null

    /** Начинает звонить; повторный вызов ничего не делает. */
    fun start() {
        if (ringtone != null) return
        // Мелодия звонка по умолчанию.
        val tone = RingtoneManager.getRingtone(context, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE))
        tone?.audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) tone?.isLooping = true
        tone?.play()
        ringtone = tone
        // Вибромотор телефона.
        val motor = context.getSystemService(Vibrator::class.java)
        motor?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, PULSE_MS, PAUSE_MS), 0))
        vibrator = motor
    }

    /** Замолкает. */
    fun stop() {
        ringtone?.stop()
        ringtone = null
        vibrator?.cancel()
        vibrator = null
    }

    /** Ритм вибрации. */
    private companion object {
        const val PULSE_MS = 1000L
        const val PAUSE_MS = 1000L
    }
}
