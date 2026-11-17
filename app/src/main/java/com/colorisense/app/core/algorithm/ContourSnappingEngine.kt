package com.colorisense.app.core.algorithm

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PointF
import com.colorisense.app.core.model.RoiShape
import com.colorisense.app.core.model.SampleType
import com.colorisense.app.core.model.SwabRoi
import kotlin.math.*

object ContourSnappingEngine {

    /**
     * Advanced Computer Vision Segmentation using 2nd-Order Central Moments
     * (Mathematical equivalent of cv2.fitEllipse / cv2.minAreaRect).
     * Calculates exact centroid, major axis, minor axis, and orientation angle.
     */
    fun snapContourAtPoint(
        bitmap: Bitmap,
        bmpX: Int,
        bmpY: Int,
        sampleType: SampleType,
        roiId: Int,
        scaleX: Float,
        scaleY: Float
    ): SwabRoi {
        val windowW = (bitmap.width * 0.18f).toInt().coerceIn(60, 350)
        val windowH = (bitmap.height * 0.22f).toInt().coerceIn(70, 450)

        val xMin = max(0, bmpX - windowW / 2)
        val xMax = min(bitmap.width - 1, bmpX + windowW / 2)
        val yMin = max(0, bmpY - windowH / 2)
        val yMax = min(bitmap.height - 1, bmpY + windowH / 2)

        // Step 1: Calculate local background mean
        var bgR = 0.0; var bgG = 0.0; var bgB = 0.0
        var cornerCount = 0
        val cornerMargin = 8
        for (y in listOf(yMin, yMax)) {
            for (x in xMin..xMax step cornerMargin) {
                val p = bitmap.getPixel(x, y)
                bgR += Color.red(p); bgG += Color.green(p); bgB += Color.blue(p)
                cornerCount++
            }
        }
        if (cornerCount > 0) { bgR /= cornerCount; bgG /= cornerCount; bgB /= cornerCount }

        // Step 2: Compute Saliency Map & Otsu Threshold
        val saliencyList = mutableListOf<Double>()
        val hsv = FloatArray(3)
        val widthBox = xMax - xMin + 1
        val heightBox = yMax - yMin + 1
        val saliencyGrid = Array(heightBox) { DoubleArray(widthBox) }

        for (y in yMin..yMax) {
            for (x in xMin..xMax) {
                val p = bitmap.getPixel(x, y)
                val r = Color.red(p); val g = Color.green(p); val b = Color.blue(p)
                Color.RGBToHSV(r, g, b, hsv)

                // Contrast against background + Saturation boost
                val colorDiff = sqrt((r - bgR).pow(2) + (g - bgG).pow(2) + (b - bgB).pow(2))
                val satWeight = (hsv[1] * 255.0) * 1.3
                val sVal = colorDiff + satWeight

                saliencyGrid[y - yMin][x - xMin] = sVal
                saliencyList.add(sVal)
            }
        }

        // Automatic Otsu Threshold
        val threshold = calculateOtsuThreshold(saliencyList)

        // Step 3: Compute Image Moments (m00, m10, m01, mu20, mu02, mu11)
        var m00 = 0.0
        var m10 = 0.0
        var m01 = 0.0

        for (y in yMin..yMax) {
            val row = y - yMin
            for (x in xMin..xMax) {
                val col = x - xMin
                if (saliencyGrid[row][col] >= threshold) {
                    m00 += 1.0
                    m10 += x.toDouble()
                    m01 += y.toDouble()
                }
            }
        }

        val cx = if (m00 > 10.0) (m10 / m00) else bmpX.toDouble()
        val cy = if (m00 > 10.0) (m01 / m00) else bmpY.toDouble()

        var mu20 = 0.0
        var mu02 = 0.0
        var mu11 = 0.0

        for (y in yMin..yMax) {
            val row = y - yMin
            for (x in xMin..xMax) {
                val col = x - xMin
                if (saliencyGrid[row][col] >= threshold) {
                    val dx = x - cx
                    val dy = y - cy
                    mu20 += dx * dx
                    mu02 += dy * dy
                    mu11 += dx * dy
                }
            }
        }

        val shape = when (sampleType) {
            SampleType.SWAB -> RoiShape.ELLIPSE
            SampleType.TEST_TUBE -> RoiShape.RECTANGLE
            SampleType.TEST_STRIP -> RoiShape.RECTANGLE
            SampleType.MANUAL -> RoiShape.ELLIPSE
        }

        // Step 4: Eigenvalues of 2nd Moments for Exact Width & Height
        var finalW: Float
        var finalH: Float
        var angleDeg = 0f

        if (m00 > 15.0) {
            val u20 = mu20 / m00
            val u02 = mu02 / m00
            val u11 = mu11 / m00

            val term = sqrt((u20 - u02).pow(2) + 4 * u11.pow(2))
            val majorAxis = 2.0 * sqrt(2.0 * (u20 + u02 + term))
            val minorAxis = 2.0 * sqrt(max(1.0, 2.0 * (u20 + u02 - term)))

            // Assign Width (minor) and Height (major) with scaling
            finalW = (minorAxis.toFloat() * scaleX * 1.15f).coerceIn(30f, 220f)
            finalH = (majorAxis.toFloat() * scaleY * 1.15f).coerceIn(35f, 280f)

            // Orientation angle
            angleDeg = Math.toDegrees(0.5 * atan2(2 * u11, u20 - u02)).toFloat()
        } else {
            finalW = (windowW * 0.5f * scaleX).coerceIn(40f, 150f)
            finalH = (windowH * 0.6f * scaleY).coerceIn(45f, 180f)
        }

        return SwabRoi(
            id = roiId,
            center = PointF((cx * scaleX).toFloat(), (cy * scaleY).toFloat()),
            width = finalW,
            height = finalH,
            shape = shape,
            label = if (roiId == 0) "ZIFL/Ag" else " µM",
            concentration = roiId.toDouble(),
            isBlank = (roiId == 0),
            sampleType = sampleType,
            rotationDegrees = angleDeg
        )
    }

    private fun calculateOtsuThreshold(values: List<Double>): Double {
        if (values.isEmpty()) return 50.0
        val minV = values.minOrNull() ?: 0.0
        val maxV = values.maxOrNull() ?: 255.0
        if (maxV <= minV) return minV

        val numBins = 64
        val hist = IntArray(numBins)
        val binWidth = (maxV - minV) / numBins

        for (v in values) {
            val bin = ((v - minV) / binWidth).toInt().coerceIn(0, numBins - 1)
            hist[bin]++
        }

        val total = values.size
        var sum = 0.0
        for (i in 0 until numBins) sum += i * hist[i]

        var sumB = 0.0
        var wB = 0
        var maxVariance = 0.0
        var bestBin = numBins / 2

        for (t in 0 until numBins) {
            wB += hist[t]
            if (wB == 0) continue
            val wF = total - wB
            if (wF == 0) break

            sumB += t * hist[t]
            val mB = sumB / wB
            val mF = (sum - sumB) / wF

            val betweenVariance = wB.toDouble() * wF.toDouble() * (mB - mF).pow(2)
            if (betweenVariance > maxVariance) {
                maxVariance = betweenVariance
                bestBin = t
            }
        }

        return minV + bestBin * binWidth
    }

    fun detectAndFitAllSamples(
        bitmap: Bitmap,
        sampleType: SampleType = SampleType.SWAB,
        targetCount: Int = 7,
        viewW: Float,
        viewH: Float
    ): List<SwabRoi> {
        val bmpW = bitmap.width
        val bmpH = bitmap.height

        val (yStartFrac, yEndFrac) = when (sampleType) {
            SampleType.SWAB -> Pair(0.18, 0.82)
            SampleType.TEST_TUBE -> Pair(0.12, 0.88)
            SampleType.TEST_STRIP -> Pair(0.20, 0.80)
            SampleType.MANUAL -> Pair(0.18, 0.82)
        }

        val yStart = (bmpH * yStartFrac).toInt().coerceAtLeast(0)
        val yEnd = (bmpH * yEndFrac).toInt().coerceAtMost(bmpH - 1)
        val columnBrightness = DoubleArray(bmpW)

        for (x in 0 until bmpW step 2) {
            var sumLum = 0.0
            var count = 0
            for (y in yStart until yEnd step 4) {
                val pixel = bitmap.getPixel(x, y)
                val lum = 0.299 * Color.red(pixel) + 0.587 * Color.green(pixel) + 0.114 * Color.blue(pixel)
                sumLum += lum
                count++
            }
            columnBrightness[x] = if (count > 0) sumLum / count else 0.0
            if (x + 1 < bmpW) columnBrightness[x + 1] = columnBrightness[x]
        }

        val peaks = mutableListOf<Int>()
        val minDistance = bmpW / (targetCount + 3)
        val avgBrightness = columnBrightness.average()

        for (x in 4 until bmpW - 4) {
            val isPeak = columnBrightness[x] > columnBrightness[x - 1] &&
                         columnBrightness[x] > columnBrightness[x + 1] &&
                         columnBrightness[x] > avgBrightness * 0.82

            if (isPeak) {
                if (peaks.isEmpty() || (x - peaks.last()) > minDistance) {
                    peaks.add(x)
                } else if (columnBrightness[x] > columnBrightness[peaks.last()]) {
                    peaks[peaks.size - 1] = x
                }
            }
        }

        val initialBmpCenters = if (peaks.size >= 2) {
            peaks.take(targetCount)
        } else {
            val step = bmpW / (targetCount + 1)
            (1..targetCount).map { it * step }
        }

        val scaleX = viewW / bmpW
        val scaleY = viewH / bmpH
        val centerY = (bmpH * 0.50f).toInt()

        return initialBmpCenters.mapIndexed { index, bmpCx ->
            snapContourAtPoint(
                bitmap = bitmap,
                bmpX = bmpCx,
                bmpY = centerY,
                sampleType = sampleType,
                roiId = index,
                scaleX = scaleX,
                scaleY = scaleY
            )
        }
    }
}
