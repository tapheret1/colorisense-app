package com.colorisense.app.core.model

enum class ColorFeature(val displayName: String, val formula: String) {
    R_NORM("Normalized Red [R/(R+G+B)]", "R / (R + G + B)"),
    RATIO_RG("Color Ratio [R / G]", "R / G"),
    RATIO_RB("Color Ratio [R / B]", "R / B"),
    RAW_R("Raw Red Channel (R)", "Mean R (0-255)"),
    RAW_G("Raw Green Channel (G)", "Mean G (0-255)"),
    RAW_B("Raw Blue Channel (B)", "Mean B (0-255)"),
    RATIO_GB("Color Ratio [G / B]", "G / B"),
    ABS_GREEN("Tín hiệu log G / blank", "-log₁₀(G / G_blank)"),
    ABS_RED("Tín hiệu log R / blank", "-log₁₀(R / R_blank)"),
    ABS_TOTAL("Tín hiệu log RGB / blank", "-log₁₀(Total / Total_blank)")
}