package com.gymlog.app.ui.library

import android.content.Context
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.gymlog.app.data.exerciseTerm
import com.gymlog.app.data.library.ExerciseLibrary
import com.gymlog.app.data.library.LibraryEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** The illustrations are rendered on near-black; a matching backdrop hides letterboxing. */
val LibraryImageBackdrop = Color(0xFF0C0C0D)

private const val FRAME_HOLD_MS = 1250L
private const val FRAME_FADE_MS = 350

// Decoded frames, keyed by path plus size. Full frames are ~640×500, thumbnails a quarter of that.
private val bitmapCache = object : LruCache<String, ImageBitmap>(32 * 1024 * 1024) {
    override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
}

private fun decode(context: Context, path: String, thumbnail: Boolean): ImageBitmap? {
    val options = BitmapFactory.Options().apply { inSampleSize = if (thumbnail) 2 else 1 }
    return runCatching {
        context.assets.open("${ExerciseLibrary.ASSET_DIR}/$path").use {
            BitmapFactory.decodeStream(it, null, options)
        }
    }.getOrNull()?.asImageBitmap()
}

@Composable
private fun rememberLibraryBitmap(path: String, thumbnail: Boolean): ImageBitmap? {
    val context = LocalContext.current
    val key = if (thumbnail) "$path#thumb" else path
    val bitmap by produceState(bitmapCache.get(key), key) {
        if (value == null) {
            value = withContext(Dispatchers.IO) { decode(context, path, thumbnail) }
                ?.also { bitmapCache.put(key, it) }
        }
    }
    return bitmap
}

/** First frame of [entry], small, for lists. */
@Composable
fun LibraryThumbnail(entry: LibraryEntry, modifier: Modifier = Modifier) {
    val bitmap = rememberLibraryBitmap(entry.images.first(), thumbnail = true)
    Box(modifier.background(LibraryImageBackdrop)) {
        if (bitmap != null) {
            Image(bitmap, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
        }
    }
}

/** All frames of [entry], crossfading in a loop so the still images read as the movement. */
@Composable
fun LibraryFrames(entry: LibraryEntry, modifier: Modifier = Modifier) {
    // Load every frame up front so the first crossfade doesn't fade into an empty box.
    val frames = entry.images.map { rememberLibraryBitmap(it, thumbnail = false) }
    var current by remember(entry.id) { mutableIntStateOf(0) }
    if (frames.size > 1) {
        LaunchedEffect(entry.id) {
            while (true) {
                delay(FRAME_HOLD_MS)
                current = (current + 1) % frames.size
            }
        }
    }
    Box(modifier.background(LibraryImageBackdrop)) {
        Crossfade(targetState = current, animationSpec = tween(FRAME_FADE_MS), label = "frames") { index ->
            val bitmap = frames.getOrNull(index)
            if (bitmap != null) {
                Image(
                    bitmap,
                    contentDescription = exerciseTerm(entry.name),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        if (frames.size > 1) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.align(Alignment.BottomStart).padding(12.dp)
            ) {
                frames.indices.forEach { i ->
                    Box(
                        Modifier
                            .size(7.dp)
                            .background(
                                if (i == current) Color.White else Color.White.copy(alpha = 0.3f),
                                CircleShape
                            )
                    )
                }
            }
        }
    }
}
