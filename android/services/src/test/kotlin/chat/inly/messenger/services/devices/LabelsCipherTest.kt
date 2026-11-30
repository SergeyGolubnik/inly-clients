package chat.inly.messenger.services.devices

import chat.inly.messenger.services.messages.DeviceChannelEvent
import chat.inly.messenger.services.messages.DeviceChannelParser
import chat.inly.messenger.services.messages.LabelsCipher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec
import java.util.Base64

/** Метки телефона десктопу (C-0040): шифр открывается только ключом устройства, кадр разбирается. */
class LabelsCipherTest {
    private fun pair() = KeyPairGenerator.getInstance(
        "EC"
    ).run {
        initialize(ECGenParameterSpec("secp256r1"))
        generateKeyPair()
    }

    @Test
    fun sealedLabelsOpenOnlyWithTheRecipientKey() {
        val desk = pair()
        val spki = Base64.getUrlEncoder().withoutPadding().encodeToString(desk.public.encoded)
        val plain = """{"c1":"Аня","c2":"Мама"}"""
        val box = LabelsCipher.seal(spki, plain)
        assertEquals(plain, LabelsCipher.open(desk.private, box))
        assertNull(LabelsCipher.open(pair().private, box))
        val frame = """{"type":"labels_sync","from_device_id":"x","box":""" +
            """{"epk":"${box.epk}","iv":"${box.iv}","ct":"${box.ct}"}}"""
        assertEquals(DeviceChannelEvent.LabelsSync(box), DeviceChannelParser.parse(frame))
    }

    @Test
    fun accountFramesParse() {
        assertEquals(
            DeviceChannelEvent.DeviceUnlinked("ab"),
            DeviceChannelParser.parse("""{"type":"device_unlinked","device_id":"AB"}""")
        )
        assertEquals(
            DeviceChannelEvent.CallAnsweredElsewhere("c"),
            DeviceChannelParser.parse("""{"type":"call_answered_elsewhere","call_id":"c"}""")
        )
    }
}
