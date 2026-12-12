package chat.inly.messenger.calls

import android.Manifest
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import io.livekit.android.ConnectOptions
import io.livekit.android.LiveKit
import io.livekit.android.RoomOptions
import io.livekit.android.e2ee.BaseKeyProvider
import io.livekit.android.e2ee.E2EEOptions
import io.livekit.android.e2ee.E2EEState
import io.livekit.android.events.RoomEvent
import io.livekit.android.events.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import livekit.org.webrtc.PeerConnection
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Спайк C-0071 Ф0 (ADR-078): вход в комнату LiveKit на проде только через TURN, E2EE ключом по участнику.
 * Запуск вручную: аргументы инструментации lk_url, lk_token, turn_urls (через запятую), turn_user, turn_cred, peer.
 * Без аргументов тест пропускается.
 */
@RunWith(AndroidJUnit4::class)
class LiveKitSpikeTest {
    @get:Rule val mic: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.RECORD_AUDIO)

    @Test
    fun relayE2ee() = runBlocking {
        val args = InstrumentationRegistry.getArguments()
        val url = args.getString("lk_url")
        assumeTrue("нет lk_url — спайк пропущен", url != null)
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        // Натив LiveKit грузится при создании комнаты: ключи — только после этого (иначе UnsatisfiedLinkError).
        LiveKit.create(ctx).release()
        val keys = BaseKeyProvider(enableSharedKey = false) // режим ключа уходит в натив только через конструктор
        keys.setKey("spike-key-and-a-0123456789abcdef", "and-a", 0)
        keys.setKey("spike-key-ios-b-0123456789abcdef", "ios-b", 0)
        val room = LiveKit.create(ctx, RoomOptions(e2eeOptions = E2EEOptions(keyProvider = keys)))
        val turn = PeerConnection.IceServer.builder(args.getString("turn_urls")!!.split(","))
            .setUsername(args.getString("turn_user")).setPassword(args.getString("turn_cred")).createIceServer()
        val rtc = PeerConnection.RTCConfiguration(listOf(turn)).apply {
            iceTransportsType = PeerConnection.IceTransportsType.RELAY
        }
        val states = mutableMapOf<String, E2EEState>()
        val job = launch {
            room.events.collect { e ->
                if (e is RoomEvent.TrackE2EEStateEvent) {
                    Log.i("LkSpike", "e2ee ${e.participant.identity?.value} ${e.track.kind} → ${e.state}")
                    states[e.participant.identity?.value ?: "?"] = e.state
                }
                if (e is RoomEvent.ParticipantConnected) Log.i("LkSpike", "joined ${e.participant.identity?.value}")
            }
        }
        room.connect(url!!, args.getString("lk_token")!!, ConnectOptions(iceServers = listOf(turn), rtcConfig = rtc))
        Log.i("LkSpike", "connected as ${room.localParticipant.identity?.value}")
        room.localParticipant.setMicrophoneEnabled(true)
        val peer = args.getString("peer") ?: "ios-b"
        withTimeoutOrNull(150_000) {
            while (!(states["and-a"] == E2EEState.OK && states[peer] == E2EEState.OK)) kotlinx.coroutines.delay(500)
        }
        Log.i("LkSpike", "итог: $states")
        job.cancel()
        room.disconnect()
        assertEquals(E2EEState.OK, states["and-a"])
        assertEquals(E2EEState.OK, states[peer])
    }
}
