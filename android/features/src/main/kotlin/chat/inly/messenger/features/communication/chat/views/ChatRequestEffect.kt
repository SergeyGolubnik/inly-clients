/*
 * ChatRequestEffect.kt
 * Inly Android · Features · Общение · Чат · Вид
 *
 * Что делает: выполняет просьбы ViewModel к системе: выбор фото и видео (Photo Picker, без разрешений на всё
 * хранилище), снимок камеры в файл через FileProvider, выбор документа, разрешение на микрофон, разрешения на камеру
 * и микрофон разом для кружка (C-0054), настройки приложения, буфер обмена, открытие документа другим приложением.
 * Зачем: окна системы открывает только экран; ViewModel об Android не знает и ждёт итог в ChatRequestResults.
 * Связи: ChatRequest, ChatRequestResults; манифест — FileProvider `${applicationId}.fileprovider`
 * (res/xml/file_paths.xml).
 */

package chat.inly.messenger.features.communication.chat.views

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.features.communication.chat.model.ChatRequest
import java.io.File

/** Выполняет просьбу [request] (одну за раз); итог уходит в [results]. */
@Composable
@Suppress("CyclomaticComplexMethod") // по ветке на каждую просьбу экрана
internal fun ChatRequestEffect(request: ChatRequest?, results: ChatRequestResults) {
    // Контекст приложения для файлов, буфера и настроек.
    val context = LocalContext.current
    // Снимок камеры пишется в этот файл; адрес выдаёт FileProvider.
    val captureUri = remember { cameraUri(context) }
    val media = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { results.onMedia(it.toString(), context.contentResolver.getType(it)?.startsWith("video/") == true) }
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        if (saved) results.onMedia(captureUri.toString(), false)
    }
    // Видео камеры пишется в свой файл; снимать видео или фото, решает последняя просьба.
    val videoUri = remember { cameraUri(context, "capture.mp4") }
    val videoCamera = rememberLauncherForActivityResult(ActivityResultContracts.CaptureVideo()) { saved ->
        if (saved) results.onMedia(videoUri.toString(), true)
    }
    var capturesVideo by remember { mutableStateOf(false) }
    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        when {
            !granted -> results.onCameraDenied()
            capturesVideo -> videoCamera.launch(videoUri)
            else -> camera.launch(captureUri)
        }
    }
    val document = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { results.onDocument(it.toString()) }
    }
    val microphone = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        results.onMicrophone(granted)
    }
    // Камера и микрофон разом: кружок без обоих не запишется (C-0054).
    val videoNotePermissions =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
            results.onVideoNotePermission(granted.values.all { it })
        }
    LaunchedEffect(request) {
        when (request) {
            null -> return@LaunchedEffect
            ChatRequest.PickMedia -> media.launch(PickVisualMediaRequest(PickVisualMedia.ImageAndVideo))
            ChatRequest.TakePhoto, ChatRequest.TakeVideo -> {
                capturesVideo = request == ChatRequest.TakeVideo
                cameraPermission.launch(Manifest.permission.CAMERA)
            }
            ChatRequest.PickDocument -> document.launch(arrayOf("*/*"))
            ChatRequest.RecordPermission -> microphone.launch(Manifest.permission.RECORD_AUDIO)
            ChatRequest.VideoNotePermission -> videoNotePermissions.launch(
                arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO),
            )
            else -> runSystemRequest(context, request, results)
        }
        results.onHandled()
    }
}

/** Просьбы без системного окна: настройки, буфер обмена, «Поделиться», открытие документа. */
private fun runSystemRequest(context: Context, request: ChatRequest, results: ChatRequestResults) {
    when (request) {
        ChatRequest.OpenSettings -> openAppSettings(context)
        is ChatRequest.CopyText -> copyText(context, request.text)
        is ChatRequest.ShareText -> shareText(context, request.text)
        is ChatRequest.OpenFile -> openFile(context, results.fileOf(request.file), request.mime)
        else -> Unit
    }
}

/** Адрес файла [name] камеры в кэше (снимок или видео): старый файл затирается новым. */
private fun cameraUri(context: Context, name: String = "capture.jpg"): Uri {
    // Папка и файл съёмки.
    val directory = File(context.cacheDir, "camera").apply { mkdirs() }
    return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", File(directory, name))
}

/** Открывает настройки приложения: там выдаются запрещённые разрешения. */
internal fun openAppSettings(context: Context) {
    context.startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
}

/** Кладёт [text] в буфер обмена. */
private fun copyText(context: Context, text: String) {
    context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("", text))
}

/** Системное окно «Поделиться» с текстом [text]. */
private fun shareText(context: Context, text: String) {
    context.startActivity(
        Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
}

/** Открывает [file] типа [mime] приложением системы; нет файла или приложения — ничего. */
private fun openFile(context: Context, file: File?, mime: String) {
    if (file == null || !file.exists()) return
    // Временный адрес файла с правом чтения.
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    try {
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, mime)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    } catch (error: ActivityNotFoundException) {
        AppLog.note("чат: нет приложения для документа (${error.javaClass.simpleName})")
    }
}

@InlyPreviews
@Composable
private fun ChatRequestEffectPreview() {
    InlyPreviewSurface {
        ChatRequestEffect(request = null, results = ChatRequestResults())
    }
}
