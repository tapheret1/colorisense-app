package com.colorisense.app.core.algorithm

import android.graphics.Bitmap
import android.graphics.Color
import com.colorisense.app.core.model.PixelStatistics
import com.colorisense.app.core.model.RoiShape
import com.colorisense.app.core.model.SwabRoi
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.ceil
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

object ColorimetryEngine {

    private const val INNER_EROSION_FRACTION = 0.85f // 15% safety boundary erosion

    /**
     * Extracts colorimetric statistics from a bitmap given an ROI in true bitmap pixel coordinates.
     */
    fun extractRoiStatistics(
        bitmap: Bitmap,
        roi: SwabRoi
    ): PixelStatistics {
        val bmpW = bitmap.width
        val bmpH = bitmap.height

        if(!roi.center.x.isFinite() || !roi.center.y.isFinite() || !roi.width.isFinite() || !roi.height.isFinite() ||
            !roi.rotationDegrees.isFinite() || roi.width<=0 || roi.height<=0 || roi.center.x<0 || roi.center.y<0 ||
            roi.center.x>=bmpW || roi.center.y>=bmpH) {
            return PixelStatistics(Double.NaN,Double.NaN,Double.NaN,Double.NaN,Double.NaN,Double.NaN,0,0,0.0,"INVALID_ROI")
        }
        val bmpCx = roi.center.x.toInt()
        val bmpCy = roi.center.y.toInt()

        val bmpHalfW = (roi.width / 2f).coerceAtLeast(2f)
        val bmpHalfH = (roi.height / 2f).coerceAtLeast(2f)

        val angle = Math.toRadians(roi.rotationDegrees.toDouble())
        val c = cos(angle).toFloat()
        val s = sin(angle).toFloat()
        val extentX = ceil((abs(c) * bmpHalfW + abs(s) * bmpHalfH).toDouble()).toInt()
        val extentY = ceil((abs(s) * bmpHalfW + abs(c) * bmpHalfH).toDouble()).toInt()
        val xMin = max(0, bmpCx - extentX)
        val xMax = min(bmpW - 1, bmpCx + extentX)
        val yMin = max(0, bmpCy - extentY)
        val yMax = min(bmpH - 1, bmpCy + extentY)

        val erodedHalfW = bmpHalfW * INNER_EROSION_FRACTION
        val erodedHalfH = bmpHalfH * INNER_EROSION_FRACTION

        val validR = mutableListOf<Int>()
        val validG = mutableListOf<Int>()
        val validB = mutableListOf<Int>()

        var totalShapePixels = 0
        var glareCount = 0

        val hsvBuffer = FloatArray(3)

        for (y in yMin..yMax) {
            for (x in xMin..xMax) {
                val dx = c * (x - bmpCx) + s * (y - bmpCy)
                val dy = -s * (x - bmpCx) + c * (y - bmpCy)

                val isInside = when (roi.shape) {
                    RoiShape.ELLIPSE, RoiShape.CIRCLE -> {
                        val normDist = (dx / erodedHalfW).pow(2) + (dy / erodedHalfH).pow(2)
                        normDist <= 1.0f
                    }
                    RoiShape.RECTANGLE -> {
                        abs(dx) <= erodedHalfW && abs(dy) <= erodedHalfH
                    }
                }

                if (isInside) {
                    totalShapePixels++
                    val pixel = bitmap.getPixel(x, y)
                    val red = Color.red(pixel)
                    val green = Color.green(pixel)
                    val blue = Color.blue(pixel)

                    Color.RGBToHSV(red, green, blue, hsvBuffer)
                    val s = (hsvBuffer[1] * 255).toInt()
                    val v = (hsvBuffer[2] * 255).toInt()

                    val isGlare = (v > 245 && s < 12)
                    val isShadow = (v < 15)

                    if (isGlare) glareCount++

                    if (!isGlare && !isShadow) {
                        validR.add(red)
                        validG.add(green)
                        validB.add(blue)
                    }
                }
            }
        }

        val mR = if (validR.size >= 8) validR.average() else Double.NaN
        val mG = if (validG.size >= 8) validG.average() else Double.NaN
        val mB = if (validB.size >= 8) validB.average() else Double.NaN

        val sdR = calculateStandardDeviation(validR, mR)
        val sdG = calculateStandardDeviation(validG, mG)
        val sdB = calculateStandardDeviation(validB, mB)

        val glareRatio = if (totalShapePixels > 0) glareCount.toDouble() / totalShapePixels else 0.0

        return PixelStatistics(
            meanR = mR, stdR = sdR,
            meanG = mG, stdG = sdG,
            meanB = mB, stdB = sdB,
            validPixelCount = validR.size,
            totalPixelCount = totalShapePixels,
            glareRatio = glareRatio,
            samplingStatus = if (validR.size >= 8) "VALID" else "INSUFFICIENT_PIXELS"
        )
    }

    private fun calculateStandardDeviation(values: List<Int>, mean: Double): Double {
        if (values.size < 8 || !mean.isFinite()) return Double.NaN
        val sumSquares = values.fold(0.0) { acc, v -> acc + (v - mean).pow(2) }
        return sqrt(sumSquares / (values.size - 1))
    }
}
