package com.colorisense.app.core.algorithm

import android.graphics.Bitmap
import com.colorisense.app.core.model.SampleType
import com.colorisense.app.core.model.SwabRoi

object SwabDetector {

    fun detectSamples(
        bitmap: Bitmap,
        type: SampleType = SampleType.SWAB,
        targetCount: Int = 7,
        viewW: Float = 1080f,
        viewH: Float = 2000f
    ): List<SwabRoi> {
        return ContourSnappingEngine.detectAndFitAllSamples(
            bitmap = bitmap,
            sampleType = type,
            targetCount = targetCount,
            viewW = viewW,
            viewH = viewH
        )
    }

    fun detectSwabs(bitmap: Bitmap, targetCount: Int = 7): List<SwabRoi> =
        detectSamples(bitmap, SampleType.SWAB, targetCount)
}
