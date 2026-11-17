package com.colorisense.app.core.algorithm

import com.colorisense.app.core.model.*
import kotlin.math.*

object RegressionEngine {
    fun blankReference(samples: List<Pair<SwabRoi,PixelStatistics>>): PixelStatistics? {
        val blanks=samples.filter { (r,s) -> (r.isBlank || r.concentration==0.0) && s.isUsable }.map { it.second }
        if(blanks.isEmpty()) return null
        return PixelStatistics(blanks.map { it.meanR }.average(),0.0,blanks.map { it.meanG }.average(),0.0,
            blanks.map { it.meanB }.average(),0.0,blanks.sumOf { it.validPixelCount },blanks.sumOf { it.totalPixelCount },0.0)
    }
    fun computeRegression(roisWithStats: List<Pair<SwabRoi,PixelStatistics>>, feature:ColorFeature, excludeBlank:Boolean=false):RegressionResult {
        val selected=roisWithStats.filter { (r,_) -> !excludeBlank || (!r.isBlank && r.concentration>0.0) }
        val reference=blankReference(roisWithStats)
        val pairs=selected.map { (r,s) -> r.concentration to s.getFeatureValue(feature,reference) }
        fun invalid(reason:String)=RegressionResult(feature,Double.NaN,Double.NaN,Double.NaN,null,null,
            pairs.filter { it.first.isFinite() && it.second.isFinite() },reason,sigmaSource="UNAVAILABLE",methodVersion=2)
        if(roisWithStats.any { !it.first.concentration.isFinite() || it.first.concentration<0 }) return invalid("INVALID_CONCENTRATION")
        if(selected.size<2) return invalid("INSUFFICIENT_POINTS")
        if(pairs.any { !it.first.isFinite() || it.first<0 || !it.second.isFinite() }) return invalid("INVALID_SAMPLE_OR_REFERENCE")
        val xm=pairs.map { it.first }.average(); val ym=pairs.map { it.second }.average()
        val xx=pairs.sumOf { (it.first-xm).pow(2) };val yy=pairs.sumOf { (it.second-ym).pow(2) }
        val xy=pairs.sumOf { (it.first-xm)*(it.second-ym) }
        if(xx<=0 || !xx.isFinite()) return invalid("NO_CONCENTRATION_VARIATION")
        val slope=xy/xx;val intercept=ym-slope*xm
        if(!slope.isFinite() || !intercept.isFinite()) return invalid("NONFINITE_FIT")
        // Constant response is a valid horizontal OLS fit, but R² and inverse prediction are undefined.
        val r2=if(yy>0) (1-pairs.sumOf { (it.second-(slope*it.first+intercept)).pow(2) }/yy) else Double.NaN
        val blanks=roisWithStats.filter { (r,s) -> (r.isBlank || r.concentration==0.0) && s.isUsable }
            .map { it.second.getFeatureValue(feature,reference) }.filter { it.isFinite() }
        val sigma=if(blanks.size>=3 && blanks.all { it.isFinite() }) {
            val mean=blanks.average();sqrt(blanks.sumOf { (it-mean).pow(2) }/(blanks.size-1))
        } else null
        val source=when {
            sigma==null -> "INSUFFICIENT_BLANKS"
            !sigma.isFinite() -> "UNAVAILABLE"
            sigma<=0 -> "ZERO_BLANK_VARIANCE"
            abs(slope)<=1e-12 -> "UNAVAILABLE"
            else -> "BLANK_ROI_SD"
        }
        val lod=if(source=="BLANK_ROI_SD") (3.3*sigma!!/abs(slope)).takeIf { it.isFinite() } else null
        val loq=if(source=="BLANK_ROI_SD") (10*sigma!!/abs(slope)).takeIf { it.isFinite() } else null
        return RegressionResult(feature,slope,intercept,r2,lod,loq,pairs,"VALID",sigma?.takeIf { it.isFinite() },source,blanks.size,2)
    }
}
