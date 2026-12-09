package com.faceguard

import android.content.Context

/** All user settings, in app-private storage. */
object Prefs {
    const val DEFAULT_CODE = "1234"
    const val DEFAULT_INTERVAL_MS = 15_000L
    const val DEFAULT_THRESHOLD = 0.6f // lower blocks more often; tune with the Test row in Settings

    /** The dialer needs digits only; 4 to 8 keeps it quick to type and not trivial to guess. */
    fun validCode(v: String) = v.length in 4..8 && v.all { it in '0'..'9' }

    private fun p(c: Context) = c.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun code(c: Context): String = p(c).getString("code", DEFAULT_CODE) ?: DEFAULT_CODE
    fun setCode(c: Context, v: String) = p(c).edit().putString("code", v).apply()

    fun intervalMs(c: Context): Long = p(c).getLong("interval", DEFAULT_INTERVAL_MS)
    fun setIntervalMs(c: Context, v: Long) = p(c).edit().putLong("interval", v).apply()

    fun threshold(c: Context): Float = p(c).getFloat("threshold", DEFAULT_THRESHOLD)
    fun setThreshold(c: Context, v: Float) = p(c).edit().putFloat("threshold", v).apply()

    fun cover(c: Context): Boolean = p(c).getBoolean("cover", false)
    fun setCover(c: Context, v: Boolean) = p(c).edit().putBoolean("cover", v).apply()

    fun hideCalculator(c: Context): Boolean = p(c).getBoolean("hideCalc", true)
    fun setHideCalculator(c: Context, v: Boolean) = p(c).edit().putBoolean("hideCalc", v).apply()

    fun pausedUntil(c: Context): Long = p(c).getLong("pausedUntil", 0L)
    fun setPausedUntil(c: Context, v: Long) = p(c).edit().putLong("pausedUntil", v).apply()
    fun isPaused(c: Context): Boolean = pausedUntil(c) > System.currentTimeMillis()

    /** Ids of app groups switched off. */
    // Cached: guards() runs on every accessibility event. Everything lives in one process, so writes here keep it fresh.
    @Volatile private var disabledCache: Set<String>? = null

    fun disabled(c: Context): Set<String> = disabledCache
        ?: (p(c).getStringSet("disabled", emptySet()) ?: emptySet()).toSet().also { disabledCache = it }
    fun setGuarded(c: Context, id: String, on: Boolean) {
        val s = disabled(c).toMutableSet()
        if (on) s.remove(id) else s.add(id)
        disabledCache = s
        p(c).edit().putStringSet("disabled", s).apply()
    }

    /** Packages the parent added beyond the predefined list. */
    @Volatile private var customCache: Set<String>? = null

    fun custom(c: Context): Set<String> = customCache
        ?: (p(c).getStringSet("custom", emptySet()) ?: emptySet()).toSet().also { customCache = it }

    fun setCustom(c: Context, pkg: String, on: Boolean) {
        val s = if (on) custom(c) + pkg else custom(c) - pkg
        customCache = s
        p(c).edit().putStringSet("custom", s).apply()
    }

    fun guards(c: Context, pkg: String): Boolean {
        if (pkg in custom(c)) return true
        val g = Targets.group(pkg) ?: return false
        return g.id !in disabled(c)
    }
}
