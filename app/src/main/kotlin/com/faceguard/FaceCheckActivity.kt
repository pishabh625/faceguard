package com.faceguard

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.lifecycle.ProcessCameraProvider
import java.util.concurrent.Executors
import kotlin.math.max

/** Starts a check and hands the result back to the caller (main thread). */
object Check {
    @Volatile var onDone: ((score: Float, match: Boolean) -> Unit)? = null

    fun start(c: Context, cover: Boolean, done: (Float, Boolean) -> Unit) {
        onDone = done
        c.startActivity(
            Intent(c, FaceCheckActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
                .putExtra("cover", cover),
        )
    }
}

/**
 * A foreground activity is the one reliable way to use the camera while another app is on screen
 * (Android 11+ blocks background camera access). It is a black "Checking…" cover when an app has just
 * opened, and see-through for the periodic re-checks. It closes itself within [TIMEOUT_MS].
 */
class FaceCheckActivity : ComponentActivity() {
    private val exec = Executors.newSingleThreadExecutor()
    private var stored = emptyList<FloatArray>()
    private var threshold = Prefs.DEFAULT_THRESHOLD
    @Volatile private var best = -1f
    private var lastFrame = 0L
    private var faceFrames = 0
    private var done = false

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        onBackPressedDispatcher.addCallback(this) { } // a quick Back press must not skip the check
        if (intent.getBooleanExtra("cover", false)) {
            // Blank on purpose: any text or icon would give the app away.
            setContentView(View(this).apply { setBackgroundColor(Color.BLACK) })
        } else {
            // Seamless: nothing drawn, and touches and focus stay with the app underneath.
            window.addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)
        }
        stored = Faces.all(this)
        threshold = Prefs.threshold(this)
        if (stored.isEmpty() || checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            end(false)
            return
        }
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            try {
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                    .build()
                analysis.setAnalyzer(exec, ::analyze)
                future.get().bindToLifecycle(this, CameraSelector.DEFAULT_FRONT_CAMERA, analysis)
            } catch (e: Exception) {
                end(false)
            }
        }, mainExecutor)
        window.decorView.postDelayed({ end(best >= threshold) }, TIMEOUT_MS)
    }

    private fun analyze(p: ImageProxy) {
        try {
            // ~4 fps is plenty for a 2.5 s check; the camera keeps streaming but skipped frames cost almost nothing.
            val now = SystemClock.uptimeMillis()
            if (now - lastFrame < FRAME_GAP_MS) return
            lastFrame = now
            val rot = p.imageInfo.rotationDegrees
            val raw = p.toBitmap()
            val bmp: Bitmap = if (rot == 0) raw else
                Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, Matrix().apply { postRotate(rot.toFloat()) }, true)
            // Every face in view counts: an adult next to the child must not hide the child.
            val faces = FaceEngine.embedAll(this, bmp)
            for (e in faces) best = max(best, Embeddings.best(e, stored))
            if (faces.isNotEmpty()) faceFrames++
            if (best >= threshold) runOnUiThread { end(true) }
            // Faces seen clearly and none close to the child: stop early rather than burn the camera until the timeout.
            else if (faceFrames >= CLEAR_FRAMES && best < threshold - CLEAR_MARGIN) runOnUiThread { end(false) }
        } catch (_: Exception) {
            // a bad frame is skipped; the timeout still ends the check
        } finally {
            p.close()
        }
    }

    private fun end(match: Boolean) {
        if (done) return
        done = true
        Check.onDone?.invoke(best, match)
        Check.onDone = null
        finish()
    }

    override fun onDestroy() {
        super.onDestroy()
        exec.shutdown()
        end(false) // destroyed early (e.g. by the system): never leave the caller waiting
    }

    private companion object {
        const val TIMEOUT_MS = 2500L
        const val FRAME_GAP_MS = 250L
        const val CLEAR_FRAMES = 3
        const val CLEAR_MARGIN = 0.15f
    }
}
