package com.example.paperleaf.pdf

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import kotlin.math.hypot
import kotlin.math.roundToInt

enum class ScanFilterMode(val label: String) {
    ORIGINAL("Original"),
    ENHANCED("Enhanced"),
    BLACK_AND_WHITE("B&W Document")
}

/**
 * Normalized 4-corner quad in `[0f..1f]` bitmap coordinates:
 * top-left, top-right, bottom-right, bottom-left.
 */
data class PerspectiveQuad(
    val tlX: Float = 0.06f,
    val tlY: Float = 0.06f,
    val trX: Float = 0.94f,
    val trY: Float = 0.06f,
    val brX: Float = 0.94f,
    val brY: Float = 0.94f,
    val blX: Float = 0.06f,
    val blY: Float = 0.94f
)

/**
 * Offline perspective warp (`Matrix.setPolyToPoly`) and document enhancement processor
 * for the Paperleaf CameraX Document Scanner.
 */
object DocumentScanProcessor {

    fun warpAndFilter(
        source: Bitmap,
        quad: PerspectiveQuad = PerspectiveQuad(),
        filterMode: ScanFilterMode = ScanFilterMode.ENHANCED
    ): Bitmap {
        val w = source.width.toFloat().coerceAtLeast(1f)
        val h = source.height.toFloat().coerceAtLeast(1f)

        val sx0 = quad.tlX.coerceIn(0f, 1f) * w
        val sy0 = quad.tlY.coerceIn(0f, 1f) * h
        val sx1 = quad.trX.coerceIn(0f, 1f) * w
        val sy1 = quad.trY.coerceIn(0f, 1f) * h
        val sx2 = quad.brX.coerceIn(0f, 1f) * w
        val sy2 = quad.brY.coerceIn(0f, 1f) * h
        val sx3 = quad.blX.coerceIn(0f, 1f) * w
        val sy3 = quad.blY.coerceIn(0f, 1f) * h

        val topWidth = hypot((sx1 - sx0).toDouble(), (sy1 - sy0).toDouble())
        val bottomWidth = hypot((sx2 - sx3).toDouble(), (sy2 - sy3).toDouble())
        val leftHeight = hypot((sx3 - sx0).toDouble(), (sy3 - sy0).toDouble())
        val rightHeight = hypot((sx2 - sx1).toDouble(), (sy2 - sy1).toDouble())

        val dstW = maxOf(topWidth, bottomWidth).roundToInt().coerceIn(320, 1800)
        val dstH = maxOf(leftHeight, rightHeight).roundToInt().coerceIn(320, 2400)

        val srcPoints = floatArrayOf(sx0, sy0, sx1, sy1, sx2, sy2, sx3, sy3)
        val dstPoints = floatArrayOf(
            0f, 0f,
            dstW.toFloat(), 0f,
            dstW.toFloat(), dstH.toFloat(),
            0f, dstH.toFloat()
        )

        val matrix = Matrix()
        matrix.setPolyToPoly(srcPoints, 0, dstPoints, 0, 4)

        val output = Bitmap.createBitmap(dstW, dstH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        when (filterMode) {
            ScanFilterMode.ORIGINAL -> Unit
            ScanFilterMode.ENHANCED -> {
                val cm = ColorMatrix(
                    floatArrayOf(
                        1.25f, 0f, 0f, 0f, -18f,
                        0f, 1.25f, 0f, 0f, -18f,
                        0f, 0f, 1.25f, 0f, -18f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                paint.colorFilter = ColorMatrixColorFilter(cm)
            }
            ScanFilterMode.BLACK_AND_WHITE -> {
                val gray = ColorMatrix().apply { setSaturation(0f) }
                val contrast = ColorMatrix(
                    floatArrayOf(
                        2.1f, 0f, 0f, 0f, -110f,
                        0f, 2.1f, 0f, 0f, -110f,
                        0f, 0f, 2.1f, 0f, -110f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                gray.postConcat(contrast)
                paint.colorFilter = ColorMatrixColorFilter(gray)
            }
        }

        canvas.drawBitmap(source, matrix, paint)
        return output
    }
}
