package app.xo.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

/** 0.5.0 / Windows 0.2.1: QR codes for sharing a config or a sub. */
object Qr {
    /** Longer than this does not scan well from a screen: only copy/share then. */
    const val MAX = 1800

    fun matrix(text: String): BitMatrix? = if (text.isEmpty() || text.length > MAX) null else try {
        QRCodeWriter().encode(
            text, BarcodeFormat.QR_CODE, 0, 0,
            mapOf(EncodeHintType.MARGIN to 0, EncodeHintType.CHARACTER_SET to "UTF-8", EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.L)
        )
    } catch (_: Exception) { null }

    /** 0.6.0: reads a QR code from a picture's pixels (ARGB, row by row): for "import from a QR picture". */
    fun read(pixels: IntArray, w: Int, h: Int): String? {
        val src = com.google.zxing.RGBLuminanceSource(w, h, pixels)
        val hints = mapOf(com.google.zxing.DecodeHintType.TRY_HARDER to true, com.google.zxing.DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE))
        for (bin in listOf(com.google.zxing.common.HybridBinarizer(src), com.google.zxing.common.GlobalHistogramBinarizer(src))) {
            try { return com.google.zxing.MultiFormatReader().decode(com.google.zxing.BinaryBitmap(bin), hints).text } catch (_: Exception) {}
        }
        // a light code on a dark screen
        return try {
            com.google.zxing.MultiFormatReader().decode(com.google.zxing.BinaryBitmap(com.google.zxing.common.HybridBinarizer(src.invert())), hints).text
        } catch (_: Exception) { null }
    }
}

/** Black on white, with a white margin, so any camera reads it in dark mode too. */
@Composable
fun QrImage(text: String, modifier: Modifier = Modifier) {
    val m = remember(text) { Qr.matrix(text) } ?: return
    Canvas(modifier.aspectRatio(1f).clip(RoundedCornerShape(6.dp)).background(Color.White).padding(12.dp)) {
        val n = m.width
        val cell = size.width / n
        for (y in 0 until n) for (x in 0 until n) {
            if (m.get(x, y)) drawRect(Color.Black, Offset(x * cell, y * cell), Size(cell + 0.6f, cell + 0.6f))
        }
    }
}
