package com.faceguard

import android.content.Context
import kotlin.math.sqrt

/** Pure helpers for face embeddings. They are L2-normalised, so the dot product is the cosine similarity. */
object Embeddings {
    const val MAX_STORED = 10

    fun l2(v: FloatArray): FloatArray {
        var s = 0f
        for (x in v) s += x * x
        val n = sqrt(s).coerceAtLeast(1e-9f)
        return FloatArray(v.size) { v[it] / n }
    }

    fun dot(a: FloatArray, b: FloatArray): Float {
        var s = 0f
        for (i in a.indices) s += a[i] * b[i]
        return s
    }

    fun best(probe: FloatArray, stored: List<FloatArray>): Float = stored.maxOfOrNull { dot(probe, it) } ?: -1f

    fun encode(list: List<FloatArray>): String = list.joinToString("\n") { it.joinToString(",") }

    fun decode(s: String): List<FloatArray> =
        s.lines().filter { it.isNotBlank() }.map { l -> l.split(',').map { it.toFloat() }.toFloatArray() }
}

/** Registered embeddings in app-private storage. shortcut: plain prefs, not encrypted; add Keystore wrapping before sharing the app. */
object Faces {
    private fun prefs(c: Context) = c.getSharedPreferences("faces", Context.MODE_PRIVATE)

    @Volatile private var cache: List<FloatArray>? = null // parsed once; every check would otherwise re-parse the floats

    fun all(c: Context): List<FloatArray> =
        cache ?: Embeddings.decode(prefs(c).getString("e", "") ?: "").also { cache = it }

    fun add(c: Context, e: FloatArray) {
        val list = (all(c) + e).takeLast(Embeddings.MAX_STORED)
        cache = list
        prefs(c).edit().putString("e", Embeddings.encode(list)).apply()
    }

    fun clear(c: Context) {
        cache = emptyList()
        prefs(c).edit().clear().apply()
    }
}
