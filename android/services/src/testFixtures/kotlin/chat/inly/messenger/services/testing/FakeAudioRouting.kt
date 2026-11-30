/*
 * FakeAudioRouting.kt
 * Inly Android · Services · Общие фейки для тестов
 *
 * Что делает: отдаёт звуковые устройства, заданные тестом.
 * Зачем: тесты пробы и экранов проверяют поведение без гарнитуры, без динамика и с обычным набором.
 * Связи: подменяет AudioRouting; образцы устройств — FakeAudioEndpoints.
 */

package chat.inly.messenger.services.testing

import chat.inly.messenger.services.audio.route.AudioEndpoint
import chat.inly.messenger.services.audio.route.AudioHeadset
import chat.inly.messenger.services.audio.route.AudioRouting

/**
 * Звуковые устройства для тестов; по умолчанию — телефон с подключёнными AirPods.
 *
 * @property headsetValue гарнитура или `null`, если её «нет».
 * @property speaker динамик телефона.
 * @property microphone микрофон телефона.
 * @property earpiece разговорный динамик у уха; `null` — его «нет» (по умолчанию, как в прежних тестах).
 */
public class FakeAudioRouting(
    public var headsetValue: AudioHeadset? = FakeAudioEndpoints.airPods,
    public var speaker: AudioEndpoint? = FakeAudioEndpoints.speaker,
    public var microphone: AudioEndpoint? = FakeAudioEndpoints.bottomMicrophone,
    public var earpiece: AudioEndpoint? = null,
) : AudioRouting {
    /** Выходы: динамик, разговорный динамик и выход гарнитуры, если они заданы. */
    override fun outputs(): List<AudioEndpoint> = listOfNotNull(speaker, earpiece, headsetValue?.output)

    /** Входы: микрофон телефона и микрофон гарнитуры, если они заданы. */
    override fun inputs(): List<AudioEndpoint> = listOfNotNull(microphone, headsetValue?.input)

    /** Заданная гарнитура. */
    override fun headset(): AudioHeadset? = headsetValue

    /** Заданный динамик. */
    override fun builtInSpeaker(): AudioEndpoint? = speaker

    /** Заданный микрофон. */
    override fun builtInMicrophone(): AudioEndpoint? = microphone
}
