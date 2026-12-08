package com.faceguard

import android.accessibilityservice.AccessibilityService
import android.app.ActivityManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Toast

/**
 * Watches which app is in front. A guarded app opening, a Shorts/Reels page appearing, or the check
 * interval passing inside one triggers a face check; if the registered child is seen the phone goes
 * Home and the app's background process is stopped. Which apps, how often and how strict are Settings.
 */
class GuardService : AccessibilityService() {
    private val h = Handler(Looper.getMainLooper())
    private var checking = false
    private var ticking = false
    private var lastPkg: String? = null
    private var lastCheck = 0L
    private var clean = 0 // consecutive periodic checks that found no match
    private var keyboards = emptySet<String>()

    override fun onServiceConnected() {
        keyboards = (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).enabledInputMethodList.map { it.packageName }.toSet()
    }

    override fun onAccessibilityEvent(e: AccessibilityEvent) {
        val pkg = e.packageName?.toString() ?: return
        if (pkg == packageName) return
        if (Prefs.isPaused(this)) { lastPkg = null; return } // after the pause, the next app opening is checked
        val target = Prefs.guards(this, pkg)
        if (e.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            if (!target) {
                // keyboards and the notification shade open over an app without leaving it
                if (pkg !in Targets.SYSTEM && pkg !in keyboards) lastPkg = pkg
                return
            }
            if (pkg != lastPkg) {
                lastPkg = pkg
                clean = 0
                check(cover = Prefs.cover(this))
                startTick()
            }
        } else if (target && !checking && SystemClock.uptimeMillis() - lastCheck > Targets.SHORT_GAP_MS && onShortForm(pkg)) {
            check(cover = false)
        }
    }

    override fun onInterrupt() {}

    private val tick = object : Runnable {
        override fun run() {
            // After a few clean checks the child is evidently not here: check half as often until the app is re-opened.
            val every = Prefs.intervalMs(this@GuardService) * (if (clean >= CLEAN_BACKOFF) 2 else 1)
            if (checking) { h.postDelayed(this, every); return }
            val pkg = rootInActiveWindow?.packageName?.toString()
            if (pkg != null && Prefs.guards(this@GuardService, pkg) && !Prefs.isPaused(this@GuardService)) {
                check(cover = false)
                h.postDelayed(this, every)
            } else {
                ticking = false
                clean = 0
                lastPkg = null // coming back (or the screen waking up) counts as a new launch
            }
        }
    }

    private fun startTick() {
        if (ticking) return
        ticking = true
        h.postDelayed(tick, Prefs.intervalMs(this))
    }

    private fun check(cover: Boolean) {
        if (checking || Faces.all(this).isEmpty()) return
        checking = true
        val watchdog = Runnable { checking = false }
        h.postDelayed(watchdog, 8_000)
        Check.start(this, cover) { _, match ->
            h.removeCallbacks(watchdog)
            checking = false
            lastCheck = SystemClock.uptimeMillis()
            if (match) { clean = 0; block() } else clean++
        }
    }

    private fun block() {
        val pkg = lastPkg
        performGlobalAction(GLOBAL_ACTION_HOME)
        Toast.makeText(this, R.string.blocked, Toast.LENGTH_LONG).show()
        if (pkg != null) {
            h.postDelayed({ (getSystemService(ACTIVITY_SERVICE) as ActivityManager).killBackgroundProcesses(pkg) }, 800)
        }
        lastPkg = null
    }

    private companion object { const val CLEAN_BACKOFF = 4 }

    private fun onShortForm(pkg: String): Boolean {
        val markers = Targets.SHORT_FORM[pkg] ?: return false
        val queue = ArrayDeque<AccessibilityNodeInfo>().apply { add(rootInActiveWindow ?: return false) }
        var seen = 0
        while (queue.isNotEmpty() && seen++ < 300) {
            val node = queue.removeFirst()
            val id = node.viewIdResourceName
            if (id != null && markers.any { id.contains(it) }) return true
            for (i in 0 until node.childCount) node.getChild(i)?.let(queue::add)
        }
        return false
    }
}
