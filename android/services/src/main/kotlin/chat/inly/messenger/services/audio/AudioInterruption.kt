/*
 * AudioInterruption.kt
 * Inly Android · Services · Звук
 *
 * Что делает: перечисляет причины, по которым идущий звук разговора оборвался не по просьбе приложения.
 * Зачем: движок завершает разговор и показывает причину; текст по ней выбирает экран.
 * Связи: несёт AudioPipelineEvent.Interrupted. Аналог на iOS — тексты `L10n.Audio.interruption*`.
 */

package chat.inly.messenger.services.audio

/** Причина обрыва звука. */
internal enum class AudioInterruption {
    /** Система забрала звук: телефонный звонок или другое приложение. */
    SYSTEM,

    /** Микрофон перестал отдавать звук. */
    MICROPHONE_LOST,
}
