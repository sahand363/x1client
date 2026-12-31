package app.xo.ui

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

/**
 * 0.6.0: picks a file and hands over its bytes and name ([image]: a picture,
 * else any file). Returns the function that opens the picker.
 */
@Composable
fun rememberPicker(image: Boolean, onPicked: (ByteArray, String) -> Unit): () -> Unit {
    val ctx = LocalContext.current
    val l = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            // a config file or a screenshot: a few MB at most
            val bytes = ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
            onPicked(bytes, (uri.lastPathSegment ?: "").substringAfterLast('/'))
        } catch (_: Exception) {}
    }
    return { try { l.launch(if (image) arrayOf("image/*") else arrayOf("*/*")) } catch (_: Exception) {} }
}

/** The text of the QR code in a picture, or null. */
fun decodeQrImage(bytes: ByteArray): String? = try {
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
    // big photos are scaled down to about 1500 px: plenty for a QR code, and no out-of-memory
    var s = 1
    while (maxOf(o.outWidth, o.outHeight) / s > 1500) s *= 2
    val b = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = s })
    if (b == null) null else {
        val px = IntArray(b.width * b.height)
        b.getPixels(px, 0, b.width, 0, 0, b.width, b.height)
        Qr.read(px, b.width, b.height)
    }
} catch (_: Throwable) { null }
