package app.xo.ui

import app.xo.data.tl
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import java.awt.FileDialog
import java.awt.Frame
import java.io.File

/**
 * 0.3.0 (Android 0.6.0): picks a file and hands over its bytes and name
 * ([image]: a picture, else any file). Returns the function that opens the picker.
 */
@Composable
fun rememberPicker(image: Boolean, onPicked: (ByteArray, String) -> Unit): () -> Unit = remember(image) {
    {
        val d = FileDialog(null as Frame?, if (image) tl("تصویر کد QR", "QR code image") else tl("فایل کانفیگ", "Config file"), FileDialog.LOAD)
        if (image) d.setFilenameFilter { _, n -> n.lowercase().let { it.endsWith(".png") || it.endsWith(".jpg") || it.endsWith(".jpeg") || it.endsWith(".bmp") || it.endsWith(".gif") } }
        d.isVisible = true
        val f = d.file?.let { File(d.directory, it) }
        if (f != null) try { onPicked(f.readBytes(), f.name) } catch (_: Exception) {}
    }
}

/** The text of the QR code in a picture, or null. */
fun decodeQrImage(bytes: ByteArray): String? = try {
    val img = javax.imageio.ImageIO.read(bytes.inputStream())
    if (img == null) null else {
        val px = img.getRGB(0, 0, img.width, img.height, null, 0, img.width)
        Qr.read(px, img.width, img.height)
    }
} catch (_: Throwable) { null }
