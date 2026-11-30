/*
 * CallCamera.kt
 * Inly Android · Общение · Звонок · Разрешения
 *
 * Что делает: «ворота камеры» видеозвонка: если камера разрешена — действие идёт сразу, иначе просится разрешение, а
 * потом выполняется действие (дали) или отказ (не дали — на экране плашка «Открыть настройки»).
 * Зачем: камера спрашивается в момент нужды — когда человек нажал «Видео» или ответил на видеозвонок, а не при запуске
 * приложения (политика Google Play к разрешениям, docs/ios-parity/play-policy.md).
 * Связи: пользуется CallScreen; разрешение — `CAMERA`; аналог микрофона — CallMicrophone.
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
 * Ворота камеры: вызов `gate(onGranted, onDenied)` выполняет [onGranted] сразу, если камера разрешена; иначе
 * спрашивает разрешение и после ответа выполняет [onGranted] или [onDenied].
 */
@Composable
public fun rememberCameraGate(): (onGranted: () -> Unit, onDenied: () -> Unit) -> Unit {
    // Контекст окна.
    val context = LocalContext.current
    // Действия, которые ждут ответа на запрос разрешения.
    var pending by remember { mutableStateOf<Pair<() -> Unit, () -> Unit>?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        pending?.let { (onGranted, onDenied) -> if (granted) onGranted() else onDenied() }
        pending = null
    }
    return { onGranted, onDenied ->
        if (hasCamera(context)) {
            onGranted()
        } else {
            pending = onGranted to onDenied
            launcher.launch(Manifest.permission.CAMERA)
        }
    }
}

/** Камера уже разрешена. */
public fun hasCamera(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

@InlyPreviews
@Composable
private fun CameraGatePreview() {
    InlyPreviewSurface {
        // Ворота камеры и кнопка, которая ими пользуется.
        val gate = rememberCameraGate()
        InlyPrimaryButton(title = stringResource(R.string.call_control_video), onClick = { gate({}, {}) })
    }
}
