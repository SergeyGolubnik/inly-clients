/*
 * InlyQrCode.kt
 * Inly Android · Кит «Sova» · Компоненты · Содержимое
 *
 * Что делает: рисует QR-код текста на белой подложке с тихой зоной: тёмные модули на белом в любой теме.
 * Зачем: «Мой QR» показывает ссылку приглашения `https://inly.chat/c/<код>`; камеры читают только тёмное на светлом,
 * поэтому подложка не зависит от темы приложения (как `InlyQRCode` на iOS). Кодирует ZXing (чистая Java, без Google
 * Play services).
 * Связи: используют экран приглашения; кодирование — com.google.zxing:core.
 */

package chat.inly.messenger.designsystem.components.content

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.tokens.InlyRadius
import chat.inly.messenger.designsystem.tokens.InlySize
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

/**
 * QR-код [text]. [contentDescription] — подпись для TalkBack («QR-код вашего приглашения»), уже локализована.
 * Пустой или слишком длинный текст рисуется пустой подложкой.
 */
@Composable
public fun InlyQrCode(text: String, contentDescription: String, modifier: Modifier = Modifier) {
    // Матрица модулей: считается один раз на текст; сбой кодирования — пустая подложка.
    val matrix = remember(text) { encode(text) }
    Canvas(
        modifier = modifier
            .semantics { this.contentDescription = contentDescription }
            .background(Color.White, InlyRadius.cardShape)
            .padding(InlySize.qrQuietZone)
            .size(InlySize.qrCode),
    ) {
        // Матрица кода; без неё рисовать нечего.
        val grid = matrix ?: return@Canvas
        // Сторона одного модуля в пикселях.
        val cell = size.width / grid.width
        for (y in 0 until grid.height) {
            for (x in 0 until grid.width) {
                if (grid[x, y]) {
                    drawRect(Color.Black, Offset(x * cell, y * cell), Size(cell, cell))
                }
            }
        }
    }
}

/** Матрица QR с уровнем коррекции M и без собственной рамки; `null` — не закодировалось. */
private fun encode(text: String): BitMatrix? {
    if (text.isEmpty()) return null
    // Параметры: коррекция M хватает для короткой ссылки; рамку рисует подложка.
    val hints = mapOf(
        EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
        EncodeHintType.MARGIN to 0,
        EncodeHintType.CHARACTER_SET to "UTF-8",
    )
    return try {
        QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, hints)
    } catch (_: com.google.zxing.WriterException) {
        null
    }
}

@InlyPreviews
@Composable
private fun InlyQrCodePreview() {
    InlyPreviewSurface {
        InlyQrCode(
            text = "https://inly.chat/c/7K2M9QXA",
            contentDescription = stringResource(R.string.invite_myQR_label),
        )
    }
}
