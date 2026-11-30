/*
 * FakeAudioEndpoints.kt
 * Inly Android · Services · Общие фейки для тестов
 *
 * Что делает: даёт готовые звуковые точки: динамик и микрофоны телефона, AirPods, очки, часы, проводную гарнитуру.
 * Зачем: тесты выбора маршрутов и пробы говорят об одних и тех же устройствах в формате настоящих
 * (виды, имена и адреса — как их отдаёт Android).
 * Связи: используют тесты AudioRouteSelector и LiveAudioPipeline.
 */

package chat.inly.messenger.services.testing

import chat.inly.messenger.services.audio.route.AudioEndpoint
import chat.inly.messenger.services.audio.route.AudioEndpointKind
import chat.inly.messenger.services.audio.route.AudioHeadset

/** Образцы звуковых точек. */
public object FakeAudioEndpoints {
    /** Обезличенный адрес AirPods: так Android отдаёт MAC приложению без разрешения на Bluetooth. */
    private const val AIRPODS_ADDRESS = "XX:XX:XX:XX:A1:B2"

    /** Обезличенный адрес очков. */
    private const val GLASSES_ADDRESS = "XX:XX:XX:XX:C3:D4"

    /** Обезличенный адрес часов. */
    private const val WATCH_ADDRESS = "XX:XX:XX:XX:E5:F6"

    /** Громкий динамик телефона. */
    public val speaker: AudioEndpoint = output(id = 2, AudioEndpointKind.BUILTIN_SPEAKER, "SM-F741B")

    /** Разговорный динамик телефона. */
    public val earpiece: AudioEndpoint = output(id = 1, AudioEndpointKind.BUILTIN_EARPIECE, "SM-F741B")

    /** Нижний микрофон телефона. */
    public val bottomMicrophone: AudioEndpoint =
        input(id = 15, AudioEndpointKind.BUILTIN_MICROPHONE, "SM-F741B", "bottom")

    /** Задний микрофон телефона. */
    public val backMicrophone: AudioEndpoint = input(id = 16, AudioEndpointKind.BUILTIN_MICROPHONE, "SM-F741B", "back")

    /** AirPods: разговорный выход. */
    public val airPodsOutput: AudioEndpoint =
        output(id = 101, AudioEndpointKind.BLUETOOTH_SCO, "AirPods Pro", AIRPODS_ADDRESS)

    /** AirPods: микрофон. */
    public val airPodsInput: AudioEndpoint =
        input(id = 102, AudioEndpointKind.BLUETOOTH_SCO, "AirPods Pro", AIRPODS_ADDRESS)

    /** AirPods: музыкальный выход (без микрофона). */
    public val airPodsMusic: AudioEndpoint =
        output(id = 103, AudioEndpointKind.BLUETOOTH_A2DP, "AirPods Pro", AIRPODS_ADDRESS)

    /** Очки Meta: разговорный выход. */
    public val glassesOutput: AudioEndpoint =
        output(id = 111, AudioEndpointKind.BLUETOOTH_SCO, "Ray-Ban Meta 01AB", GLASSES_ADDRESS)

    /** Очки Meta: микрофон. */
    public val glassesInput: AudioEndpoint =
        input(id = 112, AudioEndpointKind.BLUETOOTH_SCO, "Ray-Ban Meta 01AB", GLASSES_ADDRESS)

    /** Часы: разговорный выход; гарнитурой не считаются. */
    public val watchOutput: AudioEndpoint =
        output(id = 121, AudioEndpointKind.BLUETOOTH_SCO, "Galaxy Watch7 (1A2B)", WATCH_ADDRESS)

    /** Часы: микрофон. */
    public val watchInput: AudioEndpoint =
        input(id = 122, AudioEndpointKind.BLUETOOTH_SCO, "Galaxy Watch7 (1A2B)", WATCH_ADDRESS)

    /** Проводная гарнитура: выход; адреса у неё нет. */
    public val wiredOutput: AudioEndpoint = output(id = 131, AudioEndpointKind.WIRED_HEADSET, "h2w")

    /** Проводная гарнитура: микрофон. */
    public val wiredInput: AudioEndpoint = input(id = 132, AudioEndpointKind.WIRED_HEADSET, "h2w")

    /** Проводные наушники без микрофона. */
    public val wiredHeadphones: AudioEndpoint = output(id = 141, AudioEndpointKind.WIRED_HEADPHONES, "h2w")

    /** AirPods как гарнитура — пара выхода и микрофона. */
    public val airPods: AudioHeadset = AudioHeadset(airPodsOutput, airPodsInput)

    /** Выход с заданными полями. */
    private fun output(id: Int, kind: AudioEndpointKind, name: String, address: String = ""): AudioEndpoint =
        AudioEndpoint(id = id, kind = kind, name = name, address = address, isInput = false)

    /** Вход с заданными полями. */
    private fun input(id: Int, kind: AudioEndpointKind, name: String, address: String = ""): AudioEndpoint =
        AudioEndpoint(id = id, kind = kind, name = name, address = address, isInput = true)
}
