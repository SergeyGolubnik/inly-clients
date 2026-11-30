/*
 * AudioRouteSelector.kt
 * Inly Android · Services · Маршруты звука
 *
 * Что делает: выбирает из списков устройств гарнитуру, динамик и микрофон телефона.
 * Зачем: правила выбора — чистая логика без Android, поэтому проверяются юнит-тестами, а не только на телефоне.
 * Связи: использует AndroidAudioRouting; правила совпадают с iOS (AudioRouting.swift: маркеры часов и очков).
 */

package chat.inly.messenger.services.audio.route

/** Правила выбора звуковых устройств. */
internal object AudioRouteSelector {
    /**
     * Маркеры часов и браслетов в имени устройства — те же, что на iOS.
     *
     * У них есть профиль громкой связи, но для приложения это не гарнитура (владелец, 19.09).
     */
    private val ignoredAccessoryMarkers =
        listOf("watch", "band", "fitbit", "garmin", "amazfit", "wear os", "galaxy fit", "mi smart")

    /** Маркеры очков Ray-Ban и Oakley Meta в имени устройства; эвристика, а не доказательство модели. */
    private val glassesMarkers = listOf("ray-ban", "ray ban", "meta", "oakley")

    /** Виды гарнитур с микрофоном в порядке предпочтения: Bluetooth раньше USB и провода. */
    private val headsetKinds = listOf(
        AudioEndpointKind.BLUETOOTH_SCO,
        AudioEndpointKind.BLE_HEADSET,
        AudioEndpointKind.USB_HEADSET,
        AudioEndpointKind.WIRED_HEADSET,
    )

    /** Место нижнего микрофона в адресе встроенного микрофона. */
    private const val BOTTOM_MICROPHONE_ADDRESS = "bottom"

    /** Имя устройства похоже на часы или браслет. */
    fun isIgnoredAccessory(name: String): Boolean {
        // Имя в нижнем регистре — маркеры записаны строчными буквами.
        val lower = name.lowercase()
        return ignoredAccessoryMarkers.any { lower.contains(it) }
    }

    /** Имя устройства похоже на очки Meta. */
    fun looksLikeGlasses(name: String): Boolean {
        // Имя в нижнем регистре — маркеры записаны строчными буквами.
        val lower = name.lowercase()
        return glassesMarkers.any { lower.contains(it) }
    }

    /**
     * Гарнитура с микрофоном: первый подходящий выход, у которого нашёлся свой вход.
     *
     * Часы и браслеты пропускаются, очки идут первыми, выход без микрофона (музыкальная колонка,
     * наушники без микрофона) гарнитурой не считается.
     */
    fun headset(outputs: List<AudioEndpoint>, inputs: List<AudioEndpoint>): AudioHeadset? {
        // Выходы гарнитурного вида без часов и браслетов: сначала по виду (Bluetooth раньше провода), потом очки.
        val candidates = outputs
            .filter { it.kind in headsetKinds && !isIgnoredAccessory(it.name) }
            .sortedWith(compareBy({ headsetKinds.indexOf(it.kind) }, { !looksLikeGlasses(it.name) }))
        // Первый выход, у которого нашёлся свой микрофон, и есть гарнитура.
        return candidates.firstNotNullOfOrNull { output ->
            microphoneOf(output, inputs)?.let { input -> AudioHeadset(output, input) }
        }
    }

    /** Громкий динамик телефона среди выходов. */
    fun builtInSpeaker(outputs: List<AudioEndpoint>): AudioEndpoint? =
        outputs.firstOrNull { it.kind == AudioEndpointKind.BUILTIN_SPEAKER }

    /** Встроенный микрофон среди входов: нижний, а если место не указано — первый. */
    fun builtInMicrophone(inputs: List<AudioEndpoint>): AudioEndpoint? {
        // Все встроенные микрофоны: у раскладушек и флагманов их несколько.
        val builtIn = inputs.filter { it.kind == AudioEndpointKind.BUILTIN_MICROPHONE }
        return builtIn.firstOrNull { it.address == BOTTOM_MICROPHONE_ADDRESS } ?: builtIn.firstOrNull()
    }

    /**
     * Микрофон той же гарнитуры, что и выход [output].
     *
     * Совпасть должны вид и адрес: микрофон другой Bluetooth-гарнитуры в пару не годится. Если адресов нет
     * (проводная гарнитура), хватает вида.
     */
    private fun microphoneOf(output: AudioEndpoint, inputs: List<AudioEndpoint>): AudioEndpoint? {
        // Входы того же вида, что и выход.
        val sameKind = inputs.filter { it.kind == output.kind }
        // Вход с тем же адресом — микрофон той же гарнитуры.
        val sameAddress = sameKind.firstOrNull { it.address == output.address }
        // Запасной вариант для устройств без адреса (проводная гарнитура).
        val addressless = sameKind.firstOrNull { it.address.isEmpty() || output.address.isEmpty() }
        return sameAddress ?: addressless
    }
}
