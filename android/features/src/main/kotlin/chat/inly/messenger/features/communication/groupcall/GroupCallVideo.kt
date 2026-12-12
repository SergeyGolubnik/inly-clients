/*
 * GroupCallVideo.kt
 * Inly Android · Features · Групповой звонок
 *
 * Что делает: видео одного участника группового звонка (или моё) — рендерер LiveKit на дорожке камеры.
 * Зачем: плитки экрана звонка показывают видео, не зная LiveKit; дорожка снимается при уходе плитки.
 * Связи: GroupCalls.videoTrack / liveRoom (services); экран — GroupCallScreen.
 */

package chat.inly.messenger.features.communication.groupcall

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import chat.inly.messenger.services.groupcall.GroupCalls
import io.livekit.android.renderer.TextureViewRenderer

/**
 * Видео участника [identity] (`null` — моё, зеркально). Камера выключена или не в звонке — ничего не рисует:
 * плитка сама показывает инициалы. [cameraOn] — ключ: камеру включили — дорожка берётся заново.
 */
@Composable
public fun GroupCallVideo(calls: GroupCalls, identity: String?, cameraOn: Boolean, modifier: Modifier = Modifier) {
    val room = calls.liveRoom ?: return
    val track = remember(room, identity, cameraOn) { if (cameraOn) calls.videoTrack(identity) else null } ?: return
    var view by remember { mutableStateOf<TextureViewRenderer?>(null) }
    AndroidView(
        factory = { context ->
            TextureViewRenderer(context).also { renderer ->
                room.initVideoRenderer(renderer)
                renderer.setMirror(identity == null)
                view = renderer
            }
        },
        modifier = modifier,
        onRelease = { it.release() },
    )
    val renderer = view
    DisposableEffect(track, renderer) {
        renderer?.let(track::addRenderer)
        onDispose { renderer?.let(track::removeRenderer) }
    }
}
