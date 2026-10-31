package com.colorisense.app.core.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.PointF
import com.colorisense.app.core.algorithm.ImageTransform
import com.colorisense.app.core.model.RoiShape
import com.colorisense.app.core.model.SampleType
import com.colorisense.app.core.model.SwabRoi
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.framework.image.ByteBufferExtractor
import com.google.mediapipe.framework.image.MPImage
import com.google.mediapipe.tasks.components.containers.NormalizedKeypoint
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.interactivesegmenter.InteractiveSegmenter
import com.google.mediapipe.tasks.vision.interactivesegmenter.InteractiveSegmenter.InteractiveSegmenterOptions
import com.google.mediapipe.tasks.vision.interactivesegmenter.InteractiveSegmenter.RegionOfInterest
import java.nio.FloatBuffer

class MediaPipeSegmenterHelper(private val context: Context) {

    private var segmenter: InteractiveSegmenter? = null

    private val defaultLabels = listOf("ZIFL/Ag", "0 µM", "1 µM", "2 µM", "3 µM", "4 µM", "5 µM")
    private val defaultConcs = listOf(0.0, 0.0, 1.0, 2.0, 3.0, 4.0, 5.0)

    init {
        setupSegmenter()
    }

    private fun setupSegmenter() {
        try {
            val baseOptions = BaseOptions.builder()
                .setModelAssetPath("interactive_segmentation.task")
                .build()

            val options = InteractiveSegmenterOptions.builder()
                .setBaseOptions(baseOptions)
                .setOutputConfidenceMasks(true)
                .build()

            segmenter = InteractiveSegmenter.createFromOptions(context, options)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun segmentObjectAtPoint(
        bitmap: Bitmap,
        normX: Float,
        normY: Float,
        transform: ImageTransform,
        sampleType: SampleType,
        roiId: Int
    ): SwabRoi? {
        val seg = segmenter ?: return null
        return try {
            val mpImage = BitmapImageBuilder(bitmap).build()
            val keypoint = NormalizedKeypoint.create(normX.coerceIn(0f, 1f), normY.coerceIn(0f, 1f))
            val roi = RegionOfInterest.create(keypoint)
            val result = seg.segment(mpImage, roi)

            val optMasks = result.confidenceMasks()
            if (optMasks.isPresent && optMasks.get().isNotEmpty()) {
                val maskImage: MPImage = optMasks.get()[0]
                val byteBuffer = ByteBufferExtractor.extract(maskImage)
                val floatBuffer: FloatBuffer = byteBuffer.asFloatBuffer()

                val maskW: Int = maskImage.width
                val maskH: Int = maskImage.height

                var minX = maskW.toFloat()
                var maxX = 0f
                var minY = maskH.toFloat()
                var maxY = 0f

                var sumX = 0.0
                var sumY = 0.0
                var pixelCount = 0

                val threshold = 0.30f

                for (y in 0 until maskH) {
                    for (x in 0 until maskW) {
                        val confidence = floatBuffer.get(y * maskW + x)
                        if (confidence >= threshold) {
                            val xF = x.toFloat()
                            val yF = y.toFloat()
                            if (xF < minX) minX = xF
                            if (xF > maxX) maxX = xF
                            if (yF < minY) minY = yF
                            if (yF > maxY) maxY = yF

                            sumX += x.toDouble()
                            sumY += y.toDouble()
                            pixelCount++
                        }
                    }
                }

                if (pixelCount > 10) {
                    val bmpScaleX = bitmap.width.toFloat() / maskW.toFloat()
                    val bmpScaleY = bitmap.height.toFloat() / maskH.toFloat()

                    val centroidBmpX = (sumX / pixelCount.toDouble()).toFloat() * bmpScaleX
                    val centroidBmpY = (sumY / pixelCount.toDouble()).toFloat() * bmpScaleY

                    val rawW = (maxX - minX) * bmpScaleX * transform.scale
                    val rawH = (maxY - minY) * bmpScaleY * transform.scale

                    val screenCenter = transform.bmpToScreen(centroidBmpX, centroidBmpY)

                    return SwabRoi(
                        id = roiId,
                        center = screenCenter,
                        width = rawW.coerceIn(24f, 130f),
                        height = rawH.coerceIn(35f, 190f),
                        shape = if (sampleType == SampleType.TEST_TUBE) RoiShape.RECTANGLE else RoiShape.ELLIPSE,
                        label = defaultLabels.getOrElse(roiId) { " µM" },
                        concentration = defaultConcs.getOrElse(roiId) { roiId.toDouble() },
                        isBlank = (roiId == 0),
                        sampleType = sampleType
                    )
                }
            }
            null
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    fun segmentAllSwabsAI(
        bitmap: Bitmap,
        transform: ImageTransform,
        sampleType: SampleType = SampleType.SWAB,
        targetCount: Int = 7
    ): List<SwabRoi> {
        val startNormX = 0.15f
        val endNormX = 0.85f
        val stepX = (endNormX - startNormX) / (targetCount - 1)
        val promptNormY = 0.22f

        val results = mutableListOf<SwabRoi>()
        for (i in 0 until targetCount) {
            val nx = startNormX + i * stepX
            val roi = segmentObjectAtPoint(bitmap, nx, promptNormY, transform, sampleType, i)
            if (roi != null) {
                results.add(roi)
            } else {
                val screenPos = transform.bmpToScreen(bitmap.width * nx, bitmap.height * promptNormY)
                results.add(
                    SwabRoi(
                        id = i,
                        center = screenPos,
                        width = 40f,
                        height = 66f,
                        shape = if (sampleType == SampleType.TEST_TUBE) RoiShape.RECTANGLE else RoiShape.ELLIPSE,
                        label = defaultLabels.getOrElse(i) { " µM" },
                        concentration = defaultConcs.getOrElse(i) { i.toDouble() },
                        isBlank = (i == 0),
                        sampleType = sampleType
                    )
                )
            }
        }
        return results
    }

    fun close() {
        try {
            segmenter?.close()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}
