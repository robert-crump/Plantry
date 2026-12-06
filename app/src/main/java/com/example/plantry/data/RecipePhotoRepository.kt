package com.example.plantry.data

import com.example.plantry.data.backup.PhotoStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

/** A stored page as the editor leaves it: the page at [original] of the stored ones, turned clockwise by [quarterTurns] × 90°. */
data class PageEdit(val original: Int, val quarterTurns: Int = 0)

/**
 * The photos of a recipe's cookbook pages, in order, as compressed JPEG bytes. [rotate] turns a
 * page's JPEG clockwise by a number of quarter turns.
 */
class RecipePhotoRepository(
    private val store: PhotoStore,
    private val rotate: (ByteArray, Int) -> ByteArray = ::rotateJpeg,
) {

    /** Bumped on every change, so observers re-read their photos. */
    private val version = MutableStateFlow(0)

    /** Changes whenever any recipe's photos change, so caches of them know to forget. */
    val changes: StateFlow<Int> = version.asStateFlow()

    fun observe(recipeId: Long): Flow<List<ByteArray>> =
        version.map { store.list(recipeId) }.flowOn(Dispatchers.IO)

    suspend fun get(recipeId: Long): List<ByteArray> = withContext(Dispatchers.IO) { store.list(recipeId) }

    /** The first page only, for a preview; null without photos. */
    suspend fun first(recipeId: Long): ByteArray? = withContext(Dispatchers.IO) { store.first(recipeId) }

    /** Appends [bytes] as the last page. */
    suspend fun add(recipeId: Long, bytes: ByteArray) {
        withContext(Dispatchers.IO) { store.add(recipeId, bytes) }
        version.update { it + 1 }
    }

    /**
     * Replaces the pages by [pages], in their order: a page left out is deleted, a turned one encoded
     * again; the others keep their bytes.
     */
    suspend fun rewrite(recipeId: Long, pages: List<PageEdit>) {
        withContext(Dispatchers.IO) {
            val stored = store.list(recipeId)
            store.rewrite(recipeId, pages.mapNotNull { page -> stored.getOrNull(page.original)?.let { turned(it, page.quarterTurns) } })
        }
        version.update { it + 1 }
    }

    /** [bytes] turned clockwise by [quarterTurns] × 90°, as they would be saved. */
    suspend fun turned(bytes: ByteArray, quarterTurns: Int): ByteArray =
        if (quarterTurns.mod(4) == 0) bytes else withContext(Dispatchers.Default) { rotate(bytes, quarterTurns) }

    suspend fun deleteAll(recipeId: Long) {
        withContext(Dispatchers.IO) { store.deleteAll(recipeId) }
        version.update { it + 1 }
    }

    /** For changes made to the store directly, such as a backup import. */
    fun notifyReplaced() = version.update { it + 1 }
}
