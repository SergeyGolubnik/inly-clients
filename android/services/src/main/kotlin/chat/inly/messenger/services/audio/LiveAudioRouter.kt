/*
 * LiveAudioRouter.kt
 * Inly Android · Services · Звук
 *
 * Что делает: выбирает и включает маршрут разговора: гарнитуру с микрофоном, если её просили и она подключена, иначе
 * громкий динамик и микрофон телефона.
 * Зачем: без явного устройства связи Android в режиме разговора играет в тихий динамик у уха; гарнитура, которая не
 * включилась, не должна срывать разговор — он идёт на телефоне. Просьба системе — не факт: маршрут считается
 * включённым только после подтверждения (ADR-A05).
 * Связи: устройства — AudioRouting, включение — CommunicationDeviceController (оба — `audio/route`, проверены на
 * телефоне); пользуется LiveAudioPipeline. Аналог на iOS — `applyRoutePreference` в LiveAudioPipeline.swift.
 */

package chat.inly.messenger.services.audio

import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.services.audio.route.AudioEndpoint
import chat.inly.messenger.services.audio.route.AudioEndpointKind
import chat.inly.messenger.services.audio.route.AudioRouting
import chat.inly.messenger.services.audio.route.CommunicationDeviceController

/**
 * Выбор маршрута разговора.
 *
 * @property routing звуковые устройства телефона.
 * @property controller включение устройства связи.
 */
internal class LiveAudioRouter(
    private val routing: AudioRouting,
    private val controller: CommunicationDeviceController,
) {
    /** Маршрут, который подошёл бы сейчас, без просьб системе; `null` — у телефона нет даже динамика. */
    fun wanted(preference: AudioInputPreference): LiveAudioRoute? {
        // Подключённая гарнитура с микрофоном: часы и браслеты ею не считаются, очки идут первыми.
        val headset = routing.headset()
        // Предпочтение просит гарнитуру: ассистент, переводчик «рядом» и звонок.
        val wantsHeadset = preference == AudioInputPreference.HEADSET_FIRST || preference == AudioInputPreference.CALL
        // Звонок у уха: разговорный динамик, если он есть; иначе — громкий (планшеты без трубки).
        val earpiece = earpiece()
        // Предпочтение просит разговорный динамик: звонок и пункт «Телефон».
        val wantsEarpiece = preference == AudioInputPreference.CALL || preference == AudioInputPreference.EARPIECE
        return when {
            wantsHeadset && headset != null ->
                LiveAudioRoute(output = headset.output, input = headset.input, headset = headset)
            wantsEarpiece && earpiece != null ->
                LiveAudioRoute(output = earpiece, input = routing.builtInMicrophone(), headset = headset)
            // Громкий динамик телефона: без него играть некуда.
            else -> routing.builtInSpeaker()?.let { speaker ->
                LiveAudioRoute(output = speaker, input = routing.builtInMicrophone(), headset = headset)
            }
        }
    }

    /**
     * Включает маршрут по предпочтению и ждёт подтверждения системы. Гарнитура, которая не включилась,
     * заменяется телефоном.
     *
     * @return включённый маршрут; `null` — система не включила и телефон.
     */
    suspend fun apply(preference: AudioInputPreference): LiveAudioRoute? {
        // Маршрут по предпочтению.
        val first = wanted(preference) ?: return null
        if (controller.select(first.output)) return first
        if (first.output == first.headset?.output) {
            AppLog.note("гарнитура не включилась — разговор идёт на телефоне")
            // Запасной маршрут: динамик и микрофон телефона.
            val phone = wanted(AudioInputPreference.PHONE)
            if (phone != null && controller.select(phone.output)) return phone
        }
        return null
    }

    /**
     * Включает ровно тот маршрут, который просили, без запасного: меню «Звук» в звонке не должно само перейти на
     * громкий динамик, если гарнитура не включилась.
     *
     * @return включённый маршрут; `null` — такого маршрута нет или система его не включила (звук остаётся прежним).
     */
    suspend fun applyExactly(preference: AudioInputPreference): LiveAudioRoute? {
        // Маршрут по предпочтению.
        val route = wanted(preference) ?: return null
        return if (controller.select(route.output)) route else null
    }

    /** Разговорный динамик у уха; `null` — у устройства его нет. */
    private fun earpiece(): AudioEndpoint? =
        routing.outputs().firstOrNull { it.kind == AudioEndpointKind.BUILTIN_EARPIECE }

    /** Возвращает маршрут и режим звука системе. */
    fun release() {
        controller.clear()
    }
}
