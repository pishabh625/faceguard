package com.faceguard

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Rect
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import kotlin.math.max
import kotlin.math.min

/** ML Kit finds the faces, MobileFaceNet turns each one into a 192-number embedding. All on-device. */
object FaceEngine {
    private const val SIZE = 112
    private const val EMBEDDING = 192

    private var interp: Interpreter? = null
    private val detector by lazy {
        FaceDetection.getClient(
            FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                .setMinFaceSize(0.15f)
                .build(),
        )
    }

    @Synchronized
    private fun interpreter(c: Context): Interpreter = interp ?: run {
        val fd = c.assets.openFd("models/mobile_face_net.tflite")
        val buf = FileInputStream(fd.fileDescriptor).channel.map(FileChannel.MapMode.READ_ONLY, fd.startOffset, fd.declaredLength)
        Interpreter(buf).also { interp = it }
    }

    /** One embedding per face in the upright bitmap (ARGB_8888). Blocking: call off the main thread. */
    fun embedAll(c: Context, bmp: Bitmap): List<FloatArray> {
        val faces = Tasks.await(detector.process(InputImage.fromBitmap(bmp, 0)))
        return faces.mapNotNull { f -> crop(bmp, f.boundingBox)?.let { embed(c, it) } }
    }

    private fun crop(b: Bitmap, r: Rect): Bitmap? {
        val side = min((max(r.width(), r.height()) * 1.2f).toInt(), min(b.width, b.height))
        if (side < 24) return null
        val left = (r.centerX() - side / 2).coerceIn(0, b.width - side)
        val top = (r.centerY() - side / 2).coerceIn(0, b.height - side)
        return Bitmap.createBitmap(b, left, top, side, side)
    }

    @Synchronized
    private fun embed(c: Context, face: Bitmap): FloatArray {
        val s = Bitmap.createScaledBitmap(face, SIZE, SIZE, true)
        val px = IntArray(SIZE * SIZE)
        s.getPixels(px, 0, SIZE, 0, 0, SIZE, SIZE)
        val buf = ByteBuffer.allocateDirect(4 * SIZE * SIZE * 3).order(ByteOrder.nativeOrder())
        for (p in px) {
            buf.putFloat((((p shr 16) and 0xFF) - 127.5f) / 127.5f)
            buf.putFloat((((p shr 8) and 0xFF) - 127.5f) / 127.5f)
            buf.putFloat(((p and 0xFF) - 127.5f) / 127.5f)
        }
        val out = Array(1) { FloatArray(EMBEDDING) }
        interpreter(c).run(buf, out)
        return Embeddings.l2(out[0])
    }
}
