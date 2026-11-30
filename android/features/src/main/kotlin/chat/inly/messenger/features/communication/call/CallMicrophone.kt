/*
 * CallMicrophone.kt
 * Inly Android · Общение · Звонок · Разрешения
 *
 * Что делает: «ворота микрофона» для начала звонка и ответа: если микрофон разрешён — действие идёт сразу, иначе
 * просится разрешение, а потом действие всё равно выполняется.
 * Зачем: движок сам проверяет микрофон и при отказе показывает объяснение с «Открыть настройки»; экран только вовремя
 * спрашивает разрешение (в момент нужды, а не при запуске приложения).
 * Связи: пользуются CallScreen, ChatsScreen, ContactScreen, IncomingLinkScreen; разрешение — `RECORD_AUDIO`.
 */

package chat.inly.messenger.features.communication.call

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.buttons.InlyPrimaryButton
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews

/**
 * Ворота микрофона: вызов `gate { … }` выполняет действие сразу, если микрофон разрешён; иначе спрашивает разрешение и
 * выполняет действие после ответа (отказ обрабатывает движок звонка).
 */
@Composable
public fun rememberMicrophoneGate(): (() -> Unit) -> Unit {
    // Контекст окна.
    val context = LocalContext.current
    // Действие, которое ждёт ответа на запрос разрешения.
    var pending by remember { mutableStateOf<(() -> Unit)?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        pending?.invoke()
        pending = null
    }
    return { action ->
        if (hasMicrophone(context)) {
            action()
        } else {
            pending = action
            launcher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
}

@InlyPreviews
@Composable
private fun MicrophoneGatePreview() {
    InlyPreviewSurface {
        // Ворота микрофона и кнопка, которая ими пользуется.
        val gate = rememberMicrophoneGate()
        InlyPrimaryButton(title = stringResource(R.string.call_incoming_answer), onClick = { gate { } })
    }
}

/** Микрофон уже разрешён. */
private fun hasMicrophone(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
