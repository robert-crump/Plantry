package com.example.plantry.ui.recipe

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.plantry.data.RecipePhotoRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The size of a recipe's thumbnail in lists. */
val THUMBNAIL_SIZE = 56.dp

/** A recipe's first photo at thumbnail size, or [None] for a recipe without photos. */
sealed interface Thumbnail {
    class Photo(val image: ImageBitmap) : Thumbnail
    data object None : Thumbnail
}

/**
 * Recipes' first photos, cropped square and decoded at thumbnail size, kept in memory so that
 * scrolling back through a long list doesn't read and decode them again. Forgets everything as soon
 * as any photo changes.
 */
class RecipeThumbnails(private val photos: RecipePhotoRepository) {

    val changes = photos.changes

    private val cache = object : LruCache<Long, Thumbnail>(CACHE_BYTES) {
        override fun sizeOf(key: Long, value: Thumbnail) = when (value) {
            is Thumbnail.Photo -> value.image.width * value.image.height * 4
            Thumbnail.None -> 1
        }
    }

    /** The version of the photos [cache] holds. */
    @Volatile private var cachedVersion = -1

    /** The thumbnail if it is at hand, without loading; null when it would have to be loaded. */
    fun cached(recipeId: Long): Thumbnail? = if (cachedVersion == changes.value) cache.get(recipeId) else null

    suspend fun load(recipeId: Long, sizePx: Int): Thumbnail {
        val version = changes.value
        if (version != cachedVersion) {
            cache.evictAll()
            cachedVersion = version
        }
        cache.get(recipeId)?.let { return it }
        val bytes = photos.first(recipeId)
        val thumbnail = bytes
            ?.let { withContext(Dispatchers.Default) { decodeSquare(it, sizePx) } }
            ?.let { Thumbnail.Photo(it.asImageBitmap()) }
            ?: Thumbnail.None
        // A photo changed while this one loaded: it may be the old one, so don't keep it.
        if (changes.value == version) cache.put(recipeId, thumbnail)
        return thumbnail
    }

    private companion object {
        const val CACHE_BYTES = 16 * 1024 * 1024
    }
}

/**
 * The recipe's first photo, cropped square; without one the first letter or digit of [title], bold
 * and green. An empty tile while loading, so a recipe with a photo never shows its letter first.
 */
@Composable
fun RecipeThumbnail(recipeId: Long, title: String, thumbnails: RecipeThumbnails, modifier: Modifier = Modifier) {
    val sizePx = with(LocalDensity.current) { THUMBNAIL_SIZE.roundToPx() }
    val version by thumbnails.changes.collectAsStateWithLifecycle()
    val thumbnail by produceState(thumbnails.cached(recipeId), recipeId, version) {
        value = thumbnails.cached(recipeId) ?: thumbnails.load(recipeId, sizePx)
    }
    Box(
        modifier.size(THUMBNAIL_SIZE).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        Crossfade(thumbnail, animationSpec = tween(FADE_MILLIS), label = "thumbnail") { shown ->
            when (shown) {
                is Thumbnail.Photo -> Image(shown.image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                Thumbnail.None -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        initial(title),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                null -> Box(Modifier.fillMaxSize())
            }
        }
    }
}

/** The first letter or digit of [title], upper-cased, skipping quotes and the like; blank if there is none. */
internal fun initial(title: String): String = title.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString().orEmpty()

private const val FADE_MILLIS = 150

/** [bytes] decoded at the largest power-of-two step down that still covers [sizePx], then centre-cropped and scaled to [sizePx] square. */
private fun decodeSquare(bytes: ByteArray, sizePx: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    var sample = 1
    while (minOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= sizePx) sample *= 2
    val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
    val side = minOf(decoded.width, decoded.height)
    val square = Bitmap.createBitmap(decoded, (decoded.width - side) / 2, (decoded.height - side) / 2, side, side)
    val scaled = if (side > sizePx) Bitmap.createScaledBitmap(square, sizePx, sizePx, true) else square
    if (square !== decoded && square !== scaled) square.recycle()
    if (decoded !== square && decoded !== scaled) decoded.recycle()
    return scaled
}
