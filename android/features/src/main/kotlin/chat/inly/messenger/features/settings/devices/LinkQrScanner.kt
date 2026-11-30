/*
 * LinkQrScanner.kt
 * Inly Android · Настройки · Связанные устройства · Сканер QR
 *
 * Что делает: окно камеры для привязки устройства: отдаёт в [onCode] только содержимое QR привязки — текст с префиксом
 * `inly-link:`; чужие коды (приглашения, ссылки) пропускает молча.
 * Зачем: привязка десктопа — единственное, что читает этот сканер, поэтому фильтр живёт рядом с экраном, а камера и
 * разбор кадра — в ките (InlyQrScanner: CameraX + ZXing), иначе в :features появилась бы вторая копия того же кода.
 * Связи: рисует LinkedDevicesScreen; камера и чтение кадра — InlyQrScanner и QrFrameDecoder кита.
 */

package chat.inly.messenger.features.settings.devices

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import chat.inly.messenger.designsystem.components.content.InlyQrScanner
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.services.devices.LINK_QR_PREFIX

/**
 * Окно сканера QR привязки. [onCode] получает текст кода с префиксом `inly-link:`; [enabled] = `false` останавливает
 * камеру (идёт привязка или экран закрывается). Разрешение на камеру запрашивает экран до показа окна.
 */
@Composable
internal fun LinkQrScanner(onCode: (String) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    InlyQrScanner(
        onCode = { text -> if (text.startsWith(LINK_QR_PREFIX)) onCode(text) },
        modifier = modifier,
        enabled = enabled,
    )
}

@InlyPreviews
@Composable
private fun LinkQrScannerPreview() {
    InlyPreviewSurface {
        LinkQrScanner(onCode = {})
    }
}
