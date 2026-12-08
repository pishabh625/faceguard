package com.faceguard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EmbeddingsTest {
    @Test
    fun encodeDecodeRoundTrip() {
        val list = listOf(floatArrayOf(0.5f, -0.25f), floatArrayOf(1f, 0f))
        val back = Embeddings.decode(Embeddings.encode(list))
        assertEquals(2, back.size)
        assertEquals(-0.25f, back[0][1], 0f)
    }

    @Test
    fun decodeEmptyIsEmpty() = assertTrue(Embeddings.decode("").isEmpty())

    @Test
    fun bestPicksClosestAndIsMinusOneWhenNothingStored() {
        val a = Embeddings.l2(floatArrayOf(1f, 0f))
        val b = Embeddings.l2(floatArrayOf(0f, 1f))
        assertEquals(1f, Embeddings.best(a, listOf(b, a)), 1e-6f)
        assertEquals(0f, Embeddings.best(a, listOf(b)), 1e-6f)
        assertEquals(-1f, Embeddings.best(a, emptyList()), 0f)
    }
}
