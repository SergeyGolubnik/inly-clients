/*
 * AudioRouteSelectorTest.kt
 * Inly Android · Services · Тесты маршрутов звука
 *
 * Что делает: проверяет правила выбора гарнитуры, динамика и микрофона телефона.
 * Зачем: правила общие с iOS (часы — не гарнитура, очки первыми) и не должны сломаться незаметно.
 * Связи: проверяет AudioRouteSelector на образцах FakeAudioEndpoints.
 */

package chat.inly.messenger.services.audio.route

import chat.inly.messenger.services.testing.FakeAudioEndpoints
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Тесты выбора звуковых устройств. */
class AudioRouteSelectorTest {
    /** Выходы телефона без гарнитуры. */
    private val phoneOutputs = listOf(FakeAudioEndpoints.earpiece, FakeAudioEndpoints.speaker)

    /** Входы телефона без гарнитуры. */
    private val phoneInputs = listOf(FakeAudioEndpoints.backMicrophone, FakeAudioEndpoints.bottomMicrophone)

    /** AirPods выбираются парой: разговорный выход и микрофон с тем же адресом. */
    @Test
    fun bluetoothHeadsetIsPairedByAddress() {
        // Дано: к телефону подключены AirPods — музыкальный и разговорный выходы и микрофон.
        val outputs = phoneOutputs + FakeAudioEndpoints.airPodsMusic + FakeAudioEndpoints.airPodsOutput
        val inputs = phoneInputs + FakeAudioEndpoints.airPodsInput

        // Тогда: гарнитура — разговорный выход AirPods и их микрофон.
        assertEquals(FakeAudioEndpoints.airPods, AudioRouteSelector.headset(outputs, inputs))
    }

    /** Без гарнитуры гарнитуры нет: встроенные динамики ею не считаются. */
    @Test
    fun phoneAloneHasNoHeadset() {
        // Дано: только встроенные устройства телефона.
        assertNull(AudioRouteSelector.headset(phoneOutputs, phoneInputs))
    }

    /** Часы с профилем громкой связи пропускаются, даже если других гарнитур нет. */
    @Test
    fun watchIsNotHeadset() {
        // Дано: из Bluetooth подключены только часы.
        val outputs = phoneOutputs + FakeAudioEndpoints.watchOutput
        val inputs = phoneInputs + FakeAudioEndpoints.watchInput

        // Тогда: гарнитуры нет, а имя часов распознаётся как исключение, в отличие от имени AirPods.
        assertNull(AudioRouteSelector.headset(outputs, inputs))
        assertTrue(AudioRouteSelector.isIgnoredAccessory(FakeAudioEndpoints.watchOutput.name))
        assertFalse(AudioRouteSelector.isIgnoredAccessory(FakeAudioEndpoints.airPodsOutput.name))
    }

    /** Очки Meta выбираются раньше других Bluetooth-гарнитур, в каком бы порядке их ни отдала система. */
    @Test
    fun glassesArePreferredOverOtherBluetoothHeadsets() {
        // Дано: подключены и AirPods, и очки; AirPods в списках стоят раньше.
        val outputs = phoneOutputs + FakeAudioEndpoints.airPodsOutput + FakeAudioEndpoints.glassesOutput
        val inputs = phoneInputs + FakeAudioEndpoints.airPodsInput + FakeAudioEndpoints.glassesInput

        // Когда: выбирается гарнитура.
        val headset = AudioRouteSelector.headset(outputs, inputs)

        // Тогда: выбраны очки.
        assertEquals(AudioHeadset(FakeAudioEndpoints.glassesOutput, FakeAudioEndpoints.glassesInput), headset)
    }

    /** Bluetooth-гарнитура выбирается раньше проводной. */
    @Test
    fun bluetoothIsPreferredOverWired() {
        // Дано: подключены проводная гарнитура и AirPods; проводная в списках стоит раньше.
        val outputs = phoneOutputs + FakeAudioEndpoints.wiredOutput + FakeAudioEndpoints.airPodsOutput
        val inputs = phoneInputs + FakeAudioEndpoints.wiredInput + FakeAudioEndpoints.airPodsInput

        // Тогда: выбраны AirPods.
        assertEquals(FakeAudioEndpoints.airPods, AudioRouteSelector.headset(outputs, inputs))
    }

    /** Проводная гарнитура без адресов складывается в пару по виду устройства. */
    @Test
    fun wiredHeadsetIsPairedByKind() {
        // Дано: подключена только проводная гарнитура; адресов у её выхода и микрофона нет.
        val outputs = phoneOutputs + FakeAudioEndpoints.wiredOutput
        val inputs = phoneInputs + FakeAudioEndpoints.wiredInput

        // Когда: выбирается гарнитура.
        val headset = AudioRouteSelector.headset(outputs, inputs)

        // Тогда: пара сложилась по виду устройства.
        assertEquals(AudioHeadset(FakeAudioEndpoints.wiredOutput, FakeAudioEndpoints.wiredInput), headset)
    }

    /** Выход без микрофона — музыкальный Bluetooth или наушники без микрофона — не гарнитура. */
    @Test
    fun outputWithoutMicrophoneIsNotHeadset() {
        // Дано: музыкальный выход AirPods без разговорного профиля и наушники без микрофона.
        val outputs = phoneOutputs + FakeAudioEndpoints.airPodsMusic + FakeAudioEndpoints.wiredHeadphones

        // Тогда: гарнитуры нет — слушать владельца нечем.
        assertNull(AudioRouteSelector.headset(outputs, phoneInputs))
    }

    /** Микрофон чужой Bluetooth-гарнитуры в пару к выходу не берётся. */
    @Test
    fun microphoneOfAnotherBluetoothHeadsetIsNotPaired() {
        // Дано: выход AirPods и микрофон очков — адреса у них разные.
        val outputs = phoneOutputs + FakeAudioEndpoints.airPodsOutput
        val inputs = phoneInputs + FakeAudioEndpoints.glassesInput

        // Тогда: пара не складывается.
        assertNull(AudioRouteSelector.headset(outputs, inputs))
    }

    /** Из встроенных микрофонов выбирается нижний, а динамик — громкий, не разговорный. */
    @Test
    fun builtInDevicesAreBottomMicrophoneAndLoudSpeaker() {
        // Дано: у телефона два встроенных микрофона и два динамика.
        assertEquals(FakeAudioEndpoints.bottomMicrophone, AudioRouteSelector.builtInMicrophone(phoneInputs))
        assertEquals(FakeAudioEndpoints.speaker, AudioRouteSelector.builtInSpeaker(phoneOutputs))
    }

    /** Если место микрофона не указано, берётся первый встроенный. */
    @Test
    fun builtInMicrophoneFallsBackToFirst() {
        // Дано: нижнего микрофона в списке нет — только задний и микрофон гарнитуры.
        val inputs = listOf(FakeAudioEndpoints.backMicrophone, FakeAudioEndpoints.airPodsInput)

        // Тогда: выбран задний встроенный, а не микрофон гарнитуры.
        assertEquals(FakeAudioEndpoints.backMicrophone, AudioRouteSelector.builtInMicrophone(inputs))
    }

    /** Очки узнаются по имени без учёта регистра. */
    @Test
    fun glassesAreRecognizedByName() {
        // Имена очков в разном регистре и имя обычных наушников.
        assertTrue(AudioRouteSelector.looksLikeGlasses("RAY-BAN META 01AB"))
        assertTrue(AudioRouteSelector.looksLikeGlasses("Oakley Meta HSTN"))
        assertFalse(AudioRouteSelector.looksLikeGlasses(FakeAudioEndpoints.airPodsOutput.name))
    }
}
