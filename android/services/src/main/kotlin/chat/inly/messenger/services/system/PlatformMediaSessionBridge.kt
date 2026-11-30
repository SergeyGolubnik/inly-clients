/*
 * PlatformMediaSessionBridge.kt
 * Inly Android · Services · Система
 *
 * Что делает: держит `android.media.session.MediaSession` в состоянии «играет», пока идёт сессия; «Пауза»,
 * «Играть/пауза», «Стоп» и одиночное нажатие кнопки гарнитуры заканчивают сессию.
 * Зачем: система отдаёт кнопку гарнитуры последней активной медиасессии, которая «играет»; без неё нажатие
 * запустило бы музыку в другом приложении посреди разговора. Платформенный класс без androidx.media: minSdk 29
 * даёт всё нужное, а лишняя библиотека — лишний вес.
 * Связи: реализует MediaSessionBridge; создаёт ServicesGraph. Кнопку гарнитуры система переводит в `onPause`
 * (одно нажатие при состоянии «играет»), двойное нажатие — в `onSkipToNext`, его не объявляем.
 */

package chat.inly.messenger.services.system

import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import chat.inly.messenger.core.logging.AppLog

/**
 * Медиасессия на платформенном API.
 *
 * @property context контекст приложения.
 */
internal class PlatformMediaSessionBridge(private val context: Context) : MediaSessionBridge {
    /** Главный поток: колбэки и жизнь медиасессии — на нём, чтобы включение и выключение не пересекались. */
    private val main = Handler(Looper.getMainLooper())

    /** Медиасессия, пока идёт сессия приложения; `null` — кнопка у других приложений. Трогается только на [main]. */
    private var session: MediaSession? = null

    /** Включает медиасессию на главном потоке. */
    override fun activate(title: String, controls: SessionControlling) {
        main.post { activateOnMain(title, controls) }
    }

    /** Выключает и освобождает медиасессию на главном потоке. */
    override fun deactivate() {
        main.post {
            // Сессии нет — выключать нечего.
            val current = session ?: return@post
            current.isActive = false
            current.release()
            session = null
            AppLog.note("медиасессия выключена: кнопка гарнитуры у других приложений")
        }
    }

    /** Создаёт медиасессию (или переиспользует), ставит состояние «играет» и адресата кнопок. */
    private fun activateOnMain(title: String, controls: SessionControlling) {
        // Существующая сессия или новая: повторное включение не плодит медиасессии.
        val current = session ?: MediaSession(context, SESSION_TAG).also { session = it }
        current.setCallback(ButtonCallback(controls), main)
        current.setMetadata(MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, title).build())
        current.setPlaybackState(
            PlaybackState.Builder()
                .setActions(SUPPORTED_ACTIONS)
                .setState(PlaybackState.STATE_PLAYING, PlaybackState.PLAYBACK_POSITION_UNKNOWN, 1f)
                .build(),
        )
        current.isActive = true
        AppLog.note("медиасессия включена: кнопка гарнитуры заканчивает сессию")
    }

    /**
     * Адресат кнопок: всё, что значит «остановить», заканчивает сессию; «Играть» во время сессии ничего не
     * делает.
     *
     * @property controls управление идущей сессией.
     */
    private class ButtonCallback(private val controls: SessionControlling) : MediaSession.Callback() {
        /** «Пауза» и одиночное нажатие кнопки гарнитуры. */
        override fun onPause() {
            AppLog.note("кнопка гарнитуры: пауза — сессия заканчивается")
            controls.stopSession()
        }

        /** «Стоп» на карточке или пульте. */
        override fun onStop() {
            AppLog.note("кнопка гарнитуры: стоп — сессия заканчивается")
            controls.stopSession()
        }
    }

    /** Константы медиасессии. */
    private companion object {
        /** Метка медиасессии в системном журнале (`dumpsys media_session`). */
        const val SESSION_TAG = "InlyCallSession"

        /** Объявленные действия: без «Пауза» и «Играть/пауза» система не отдаст кнопку гарнитуры в `onPause`. */
        const val SUPPORTED_ACTIONS =
            PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_STOP
    }
}
