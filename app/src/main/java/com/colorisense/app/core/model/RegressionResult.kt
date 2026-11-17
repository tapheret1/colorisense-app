package com.colorisense.app.core.model

/** Non-finite coefficients exist only for explicitly invalid fits; serialized as null. */
data class RegressionResult(
    val feature: ColorFeature,
    val slope: Double,
    val intercept: Double,
    val rSquared: Double,
    val lod: Double?,
    val loq: Double?,
    val points: List<Pair<Double, Double>>,
    val status: String = "VALID",
    val sigma: Double? = null,
    val sigmaSource: String = "LEGACY",
    val blankCount: Int = 0,
    val methodVersion: Int = 1
) {
    val statusDescription: String get() = when(status) {
        "VALID" -> "Đã lập mô hình OLS"
        "INSUFFICIENT_POINTS" -> "Chưa đủ 2 điểm để lập đường chuẩn"
        "INVALID_SAMPLE_OR_REFERENCE" -> "Vùng mẫu hoặc tín hiệu blank không hợp lệ"
        "NO_CONCENTRATION_VARIATION" -> "Các điểm có cùng nồng độ"
        "INVALID_CONCENTRATION" -> "Nồng độ không hợp lệ"
        else -> "Không xác định được mô hình"
    }
    val isValid: Boolean get() = status == "VALID" && slope.isFinite() && intercept.isFinite()
    fun predict(featureValue: Double): Double? =
        if (isValid && kotlin.math.abs(slope)>1e-12 && featureValue.isFinite())
            ((featureValue-intercept)/slope).takeIf { it.isFinite() } else null
    val formulaString: String get() = if (!isValid) "Không xác định · $statusDescription" else
        "y = %.6gx %s %.6g (R² = %.4f)".scientificFormat(slope,if(intercept>=0) "+" else "−",kotlin.math.abs(intercept),rSquared)
    val limitDescription: String get() = when(sigmaSource) {
        "BLANK_ROI_SD" -> "σ từ $blankCount ROI blank (SD đáp ứng); LOD/LOQ là ước tính, cần xác nhận bằng mẫu độc lập."
        "ZERO_BLANK_VARIANCE" -> "Chưa xác định LOD/LOQ: đáp ứng blank không có biến thiên đo được."
        "INSUFFICIENT_BLANKS" -> "Chưa xác định LOD/LOQ: cần ít nhất 3 ROI blank hợp lệ."
        "LEGACY" -> "Kết quả phương pháp cũ; không tự tính lại. LOD/LOQ cũ chưa được thẩm định."
        else -> "Chưa xác định LOD/LOQ: mô hình hoặc nguồn σ không hợp lệ."
    }
}

fun String.scientificFormat(vararg args: Any?): String = format(*args.map { it ?: Double.NaN }.toTypedArray()).replace("NaN","—").replace("Infinity","—").replace("null","—")
