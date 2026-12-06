package com.example.plantry.data

import com.example.plantry.data.backup.FakePhotoStore
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class RecipePhotoRepositoryTest {

    private val store = FakePhotoStore()

    /** "Turns" a page by appending its quarter turns, and counts the calls. */
    private var rotations = 0
    private val repository = RecipePhotoRepository(store) { bytes, turns ->
        rotations++
        bytes + turns.toByte()
    }

    @Test
    fun rewrite_ordersRemovesAndTurnsThePages_encodingOnlyTheTurnedOnes() = runTest {
        listOf<Byte>(1, 2, 3).forEach { store.add(12, byteArrayOf(it)) }

        repository.rewrite(12, listOf(PageEdit(2, quarterTurns = 3), PageEdit(0)))

        assertEquals(listOf(listOf<Byte>(3, 3), listOf<Byte>(1)), store.list(12).map { it.toList() })
        assertEquals(1, rotations)
    }

    @Test
    fun turned_withoutATurn_keepsTheBytes() = runTest {
        val bytes = byteArrayOf(1)

        assertEquals(bytes, repository.turned(bytes, 4))
        assertEquals(0, rotations)
    }
}
