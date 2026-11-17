package com.colorisense.app.core.algorithm

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PointF
import com.colorisense.app.core.model.RoiShape
import com.colorisense.app.core.model.SampleType
import com.colorisense.app.core.model.SwabRoi
import kotlin.math.max
import kotlin.math.min

data class ImageTransform(
    val scale: Float,
    val offsetX: Float,
    val offsetY: Float,
    val renderedW: Float,
    val renderedH: Float
) {
    fun bmpToScreen(bx: Float, by: Float): PointF =
        PointF(bx * scale + offsetX, by * scale + offsetY)

    fun screenToBmp(sx: Float, sy: Float): PointF =
        PointF((sx - offsetX) / scale, (sy - offsetY) / scale)
}

object HighPrecisionSampleDetector {

    fun computeTransform(bmpW: Int, bmpH: Int, viewW: Float, viewH: Float): ImageTransform {
        val scale = min(viewW / bmpW, viewH / bmpH)
        val rW = bmpW * scale
        val rH = bmpH * scale
        val offX = (viewW - rW) / 2f
        val offY = (viewH - rH) / 2f
        return ImageTransform(scale, offX, offY, rW, rH)
    }

    /**
     * Finds the exact top tip of each cotton bulb by scanning vertical brightness transitions.
     */
    fun detectSwabTips(
        bitmap: Bitmap,
        sampleType: SampleType = SampleType.SWAB,
        transform: ImageTransform,
        targetCount: Int = 7
    ): List<SwabRoi> {
        val bmpW = bitmap.width
        val bmpH = bitmap.height

        // 1. Column Saliency to find 7 X-positions
        val yScanStart = (bmpH * 0.15f).toInt().coerceAtLeast(0)
        val yScanEnd = (bmpH * 0.60f).toInt().coerceAtMost(bmpH - 1)

        val hsv = FloatArray(3)
        val columnScores = DoubleArray(bmpW)

        for (x in 0 until bmpW step 2) {
            var sum = 0.0
            var count = 0
            for (y in yScanStart until yScanEnd step 3) {
                val p = bitmap.getPixel(x, y)
                Color.RGBToHSV(Color.red(p), Color.green(p), Color.blue(p), hsv)
                val s = hsv[1]
                val v = hsv[2]
                if (v > 0.40f) {
                    sum += (s * 2.5 + v)
                    count++
                }
            }
            columnScores[x] = if (count > 0) sum / count else 0.0
            if (x + 1 < bmpW) columnScores[x + 1] = columnScores[x]
        }

        val minPeakDist = bmpW / (targetCount + 3)
        val avgScore = columnScores.average()
        val peaks = mutableListOf<Int>()

        for (x in 4 until bmpW - 4) {
            val isPeak = columnScores[x] > columnScores[x - 1] &&
                         columnScores[x] > columnScores[x + 1] &&
                         columnScores[x] > avgScore * 0.80

            if (isPeak) {
                if (peaks.isEmpty() || (x - peaks.last()) > minPeakDist) {
                    peaks.add(x)
                } else if (columnScores[x] > columnScores[peaks.last()]) {
                    peaks[peaks.size - 1] = x
                }
            }
        }

        val finalBmpXList = if (peaks.size >= 4) {
            peaks.take(targetCount)
        } else {
            val startX = (bmpW * 0.15f).toInt()
            val endX = (bmpW * 0.85f).toInt()
            val step = (endX - startX) / (targetCount - 1)
            (0 until targetCount).map { startX + it * step }
        }

        // 2. For each X column, find exact TOP EDGE of the cotton bulb
        val baseW = (bmpW * 0.045f) * transform.scale
        val baseH = (bmpH * 0.075f) * transform.scale
        val cottonHalfHeightBmp = (bmpH * 0.038f)

        val defaultLabels = listOf("ZIFL/Ag", "0 µM", "1 µM", "2 µM", "3 µM", "4 µM", "5 µM")
        val defaultConcs = listOf(0.0, 0.0, 1.0, 2.0, 3.0, 4.0, 5.0)

        return finalBmpXList.mapIndexed { index, bx ->
            // Scan down from y = 10% to 50% to find the first bright/colored cotton pixel
            var detectedTopY = (bmpH * 0.28f)
            for (y in (bmpH * 0.10f).toInt() until (bmpH * 0.50f).toInt() step 2) {
                val p = bitmap.getPixel(bx.coerceIn(0, bmpW - 1), y)
                Color.RGBToHSV(Color.red(p), Color.green(p), Color.blue(p), hsv)
                if (hsv[2] > 0.45f) { // Cotton bulb threshold
                    detectedTopY = y.toFloat()
                    break
                }
            }

            val tipCenterBmpY = detectedTopY + cottonHalfHeightBmp
            val screenPos = transform.bmpToScreen(bx.toFloat(), tipCenterBmpY)

            SwabRoi(
                id = index,
                center = screenPos,
                width = baseW.coerceIn(28f, 85f),
                height = baseH.coerceIn(45f, 130f),
                shape = if (sampleType == SampleType.TEST_TUBE) RoiShape.RECTANGLE else RoiShape.ELLIPSE,
                label = defaultLabels.getOrElse(index) { " µM" },
                concentration = defaultConcs.getOrElse(index) { index.toDouble() },
                isBlank = (index == 0),
                sampleType = sampleType
            )
        }
    }
}

