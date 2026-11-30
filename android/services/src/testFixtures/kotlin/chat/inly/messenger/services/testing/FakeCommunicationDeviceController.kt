/*
 * FakeCommunicationDeviceController.kt
 * Inly Android · Services · Общие фейки для тестов
 *
 * Что делает: «включает» устройство связи так, как велел тест, и запоминает обращения.
 * Зачем: тесты проверяют, что код просит нужное устройство и всегда возвращает звук системе.
 * Связи: подменяет CommunicationDeviceController.
 */

package chat.inly.messenger.services.testing

import chat.inly.messenger.services.audio.route.AudioEndpoint
import chat.inly.messenger.services.audio.route.CommunicationDeviceController

/**
 * Устройство связи для тестов.
 *
 * @property accepts ответ на просьбу включить устройство: `true` — включилось, `false` — система отказала.
 */
public class FakeCommunicationDeviceController(public var accepts: Boolean = true) : CommunicationDeviceController {
    /** Устройства, которые просили включить, по порядку. */
    public val selected: MutableList<AudioEndpoint> = mutableListOf()

    /** Сколько раз звук возвращали системе. */
    public var clearCount: Int = 0
        private set

    /** Запоминает просьбу и отвечает заданным образом. */
    override suspend fun select(endpoint: AudioEndpoint): Boolean {
        selected.add(endpoint)
        return accepts
    }

    /** Считает возвраты звука системе. */
    override fun clear() {
        clearCount += 1
    }
}
