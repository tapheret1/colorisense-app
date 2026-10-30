package com.colorisense.app.core.algorithm

import com.colorisense.app.core.model.PixelStatistics
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow

data class OpticalAbsorbance(
    val absorbanceRed: Double,
    val absorbanceGreen: Double,
    val absorbanceBlue: Double,
    val absorbanceTotal: Double,
    val transmittanceRed: Double,
    val transmittanceGreen: Double,
    val transmittanceBlue: Double
)

data class PolynomialRegressionResult(
    val a: Double,
    val b: Double,
    val c: Double,
    val rSquared: Double,
    val formulaString: String
)

object SpectrophotometerEngine {

    fun computeAbsorbance(
        sampleStats: PixelStatistics,
        blankStats: PixelStatistics
    ): OpticalAbsorbance {
        val aR=sampleStats.getFeatureValue(com.colorisense.app.core.model.ColorFeature.ABS_RED,blankStats)
        val aG=sampleStats.getFeatureValue(com.colorisense.app.core.model.ColorFeature.ABS_GREEN,blankStats)
        fun logRatio(value:Double,reference:Double)=if(sampleStats.isUsable && blankStats.isUsable && value>0 && reference>0) -log10(value/reference) else Double.NaN
        val aB=logRatio(sampleStats.meanB,blankStats.meanB)
        val total=sampleStats.getFeatureValue(com.colorisense.app.core.model.ColorFeature.ABS_TOTAL,blankStats)
        return OpticalAbsorbance(aR,aG,aB,total,10.0.pow(-aR)*100,10.0.pow(-aG)*100,10.0.pow(-aB)*100)
    }

    fun fitPolynomial(points: List<Pair<Double, Double>>): PolynomialRegressionResult {
        fun invalid(message:String)=PolynomialRegressionResult(Double.NaN,Double.NaN,Double.NaN,Double.NaN,message)
        if(points.size<3 || points.map { it.first }.distinct().size<3) return invalid("Cần ít nhất 3 mức nồng độ khác nhau")
        if(points.any { !it.first.isFinite() || !it.second.isFinite() }) return invalid("Dữ liệu không hợp lệ")
        val mean=points.map { it.first }.average()
        val scale=points.maxOf { abs(it.first-mean) }
        if(scale<=0 || !scale.isFinite()) return invalid("Dải nồng độ không hợp lệ")
        return try {
            val matrix=org.apache.commons.math3.linear.Array2DRowRealMatrix(points.map {
                val z=(it.first-mean)/scale; doubleArrayOf(z*z,z,1.0)
            }.toTypedArray(),false)
            val solver=org.apache.commons.math3.linear.QRDecomposition(matrix,1e-12).solver
            if(!solver.isNonSingular) return invalid("Không xác định được hệ số đa thức")
            val fit=solver.solve(org.apache.commons.math3.linear.ArrayRealVector(points.map { it.second }.toDoubleArray(),false))
            val aa=fit.getEntry(0);val bb=fit.getEntry(1);val cc=fit.getEntry(2)
            val a=aa/(scale*scale);val b=bb/scale-2*a*mean;val c=cc-bb*mean/scale+a*mean*mean
            if(listOf(a,b,c).any { !it.isFinite() }) return invalid("Hệ số vượt giới hạn số học")
            val ym=points.map { it.second }.average()
            val total=points.sumOf { (it.second-ym).pow(2) }
            val residual=points.sumOf { val z=(it.first-mean)/scale; (it.second-(aa*z*z+bb*z+cc)).pow(2) }
            val r2=if(total>0) 1-residual/total else Double.NaN
            PolynomialRegressionResult(a,b,c,r2,"y = %.6gx² %+.6gx %+.6g (R² = %.4f)".format(a,b,c,r2).replace("NaN","—"))
        } catch(error:Exception) { invalid("Không xác định được hệ số đa thức") }
    }
}
