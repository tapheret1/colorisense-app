package com.colorisense.app.core.model

import android.graphics.PointF

enum class SampleType(val displayName: String) {
    SWAB("Tăm bông (Elip)"),
    TEST_TUBE("Ống nghiệm (Chữ nhật)"),
    TEST_STRIP("Que thử (Chữ nhật phẳng)"),
    MANUAL("Tự do")
}

enum class RoiShape {
    ELLIPSE, RECTANGLE, CIRCLE
}

data class SwabRoi(
    val id: Int,
    var center: PointF,
    var width: Float = 55f,
    var height: Float = 65f,
    var shape: RoiShape = RoiShape.ELLIPSE,
    var label: String = "0.0 µM",
    var concentration: Double = 0.0,
    var isBlank: Boolean = false,
    var sampleType: SampleType = SampleType.SWAB,
    var rotationDegrees: Float = 0f
) {
    val radius: Float get() = maxOf(width, height) / 2f
}
