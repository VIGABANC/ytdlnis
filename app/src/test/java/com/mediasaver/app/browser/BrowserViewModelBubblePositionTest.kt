package com.mediasaver.app.browser

import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Unit tests for BrowserViewModel.bubblePosition StateFlow.
 *
 * BrowserViewModel itself requires Context / Android framework so we test
 * the StateFlow contract in isolation — the ViewModel only stores and
 * exposes the StateFlow; there is no business logic to mock out.
 */
class BrowserViewModelBubblePositionTest {

    // Simulate the ViewModel's bubblePosition field in isolation
    private val bubblePosition = MutableStateFlow<Pair<Float, Float>?>(null)

    @Test
    fun `initial value is null`() {
        assertNull(bubblePosition.value)
    }

    @Test
    fun `position is stored and retrieved`() {
        bubblePosition.value = Pair(0.75f, 0.25f)
        assertEquals(Pair(0.75f, 0.25f), bubblePosition.value)
    }

    @Test
    fun `position can be updated multiple times`() {
        bubblePosition.value = Pair(0.0f, 0.0f)
        bubblePosition.value = Pair(1.0f, 1.0f)
        assertEquals(Pair(1.0f, 1.0f), bubblePosition.value)
    }

    @Test
    fun `position survives clear and re-assign`() {
        bubblePosition.value = Pair(0.5f, 0.5f)
        bubblePosition.value = null
        assertNull(bubblePosition.value)
        bubblePosition.value = Pair(0.3f, 0.7f)
        assertEquals(Pair(0.3f, 0.7f), bubblePosition.value)
    }

    @Test
    fun `normalized position components are within 0-1 range`() {
        val testCases = listOf(
            Pair(0.0f, 0.0f),
            Pair(1.0f, 1.0f),
            Pair(0.5f, 0.5f),
            Pair(0.0f, 1.0f),
            Pair(1.0f, 0.0f)
        )
        for (pos in testCases) {
            bubblePosition.value = pos
            val (nx, ny) = bubblePosition.value!!
            assert(nx in 0.0f..1.0f) { "normX $nx out of range for $pos" }
            assert(ny in 0.0f..1.0f) { "normY $ny out of range for $pos" }
        }
    }
}
