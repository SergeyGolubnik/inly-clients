/*
 * FakeVideoMediaProvider.kt
 * Inly Android · Services · Видеозвонок
 *
 * Что делает: заменяет поставщика «железа» видео в тестах движка: отдаёт один FakeVideoMedia и запоминает роли.
 * Зачем: движок звонка проверяется с видео без libwebrtc и камеры.
 * Связи: подменяет VideoMediaProvider; используют LiveCallEngineVideoTest и CallHarness.
 */

package chat.inly.messenger.services.call.video

/**
 * Поставщик «железа» в памяти.
 *
 * @property media «железо», которое получит каждый звонок.
 * @property isSupported видео возможно на «телефоне».
 */
internal class FakeVideoMediaProvider(
    val media: FakeVideoMedia = FakeVideoMedia(),
    override var isSupported: Boolean = true,
) : VideoMediaProvider {
    /** Роли, для которых «железо» создавали. */
    val created = mutableListOf<Boolean>()

    /** «Железо» звонка. */
    override fun create(isCaller: Boolean): VideoMedia {
        created += isCaller
        return media
    }
}
