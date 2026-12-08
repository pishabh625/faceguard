package com.faceguard

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import android.os.Bundle
import android.view.Gravity
import android.widget.TextView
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
    private var done = false

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        onBackPressedDispatcher.addCallback(this) { } // a quick Back press must not skip the check
        if (intent.getBooleanExtra("cover", false)) {
            setContentView(
                TextView(this).apply {
                    setText(R.string.checking)
                    setTextColor(Color.WHITE)
                    gravity = Gravity.CENTER
                    setBackgroundColor(Color.BLACK)
                },
            )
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
            val rot = p.imageInfo.rotationDegrees
            val raw = p.toBitmap()
            val bmp: Bitmap = if (rot == 0) raw else
                Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, Matrix().apply { postRotate(rot.toFloat()) }, true)
            // Every face in view counts: an adult next to the child must not hide the child.
            for (e in FaceEngine.embedAll(this, bmp)) best = max(best, Embeddings.best(e, stored))
            if (best >= threshold) runOnUiThread { end(true) }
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
    }
}
