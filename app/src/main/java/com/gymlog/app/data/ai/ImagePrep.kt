package com.gymlog.app.data.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.util.Base64
import androidx.core.content.FileProvider
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Photos for the AI, made the way the web page makes them (cloud.js imageBlock). */
object ImagePrep {
    /** The longest side the API recommends; bigger photos only cost time and data. */
    const val MAX_SIDE = 1568
    const val JPEG_QUALITY = 85

    /** [w] × [h] scaled down (never up) so the longer side is at most [maxSide]. */
    fun scaledSize(w: Int, h: Int, maxSide: Int = MAX_SIDE): Pair<Int, Int> {
        val s = min(1.0, maxSide.toDouble() / max(w, h))
        return max(1, (w * s).roundToInt()) to max(1, (h * s).roundToInt())
    }

    /** The photo at [uri], turned the right way up, scaled and as base64 JPEG. Blocking. */
    fun jpegBase64(context: Context, uri: Uri): String {
        val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
            val (w, h) = scaledSize(info.size.width, info.size.height)
            decoder.setTargetSize(w, h)
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
        bitmap.recycle()
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    /** Somewhere for the camera to write a photo (the app's FileProvider); photos older than a day are cleared out. */
    fun newPhotoUri(context: Context): Uri {
        val dir = File(context.cacheDir, "photos").apply { mkdirs() }
        val dayAgo = System.currentTimeMillis() - 86_400_000
        dir.listFiles()?.filter { it.lastModified() < dayAgo }?.forEach { it.delete() }
        val file = File.createTempFile("photo-", ".jpg", dir)
        return FileProvider.getUriForFile(context, context.packageName + ".files", file)
    }
}
