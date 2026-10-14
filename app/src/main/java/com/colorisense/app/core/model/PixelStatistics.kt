package com.colorisense.app.core.model

import kotlin.math.log10

data class PixelStatistics(
    val meanR: Double,
    val stdR: Double,
    val meanG: Double,
    val stdG: Double,
    val meanB: Double,
    val stdB: Double,
    val validPixelCount: Int,
    val totalPixelCount: Int,
    val glareRatio: Double,
    val samplingStatus: String = "VALID"
) {
    val isUsable: Boolean get() = samplingStatus in setOf("VALID","LEGACY_UNVERIFIED") && validPixelCount >= 8 &&
        listOf(meanR,meanG,meanB).all { it.isFinite() && it in 0.0..255.0 } &&
        listOf(stdR,stdG,stdB).all { it.isFinite() && it>=0 } &&
        glareRatio.isFinite() && glareRatio in 0.0..1.0 && totalPixelCount>=0 &&
        (samplingStatus=="LEGACY_UNVERIFIED" || validPixelCount<=totalPixelCount)
    private fun ratio(a:Double,b:Double) = when {
        samplingStatus == "LEGACY_UNVERIFIED" -> a/(b+1e-6)
        isUsable && b > 1e-6 -> a/b
        else -> Double.NaN
    }
    val ratioRG: Double get() = ratio(meanR,meanG)
    val ratioRB: Double get() = ratio(meanR,meanB)
    val ratioGB: Double get() = ratio(meanG,meanB)
    val rNorm: Double get() = ratio(meanR,meanR+meanG+meanB)
    fun getFeatureValue(feature: ColorFeature, blank: PixelStatistics? = null): Double {
        if (!isUsable) return Double.NaN
        fun absorbance(value:Double,reference:Double?):Double =
            if (blank?.isUsable == true && value > 0 && reference != null && reference > 0)
                (-log10(value/reference)).let { if(it==0.0) 0.0 else it } else Double.NaN
        return when(feature) {
            ColorFeature.RAW_R -> meanR
            ColorFeature.RAW_G -> meanG
            ColorFeature.RAW_B -> meanB
            ColorFeature.RATIO_RG -> ratioRG
            ColorFeature.RATIO_RB -> ratioRB
            ColorFeature.RATIO_GB -> ratioGB
            ColorFeature.R_NORM -> rNorm
            ColorFeature.ABS_RED -> absorbance(meanR,blank?.meanR)
            ColorFeature.ABS_GREEN -> absorbance(meanG,blank?.meanG)
            ColorFeature.ABS_TOTAL -> absorbance(meanR+meanG+meanB,blank?.let { it.meanR+it.meanG+it.meanB })
        }
    }

    val rsdR: Double get() = if (isUsable && meanR > 0) (stdR / meanR) * 100.0 else Double.NaN
    val rsdG: Double get() = if (isUsable && meanG > 0) (stdG / meanG) * 100.0 else Double.NaN
    val rsdB: Double get() = if (isUsable && meanB > 0) (stdB / meanB) * 100.0 else Double.NaN
}