package com.colorisense.app.core.export

import com.colorisense.app.core.model.scientificFormat
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import com.colorisense.app.core.model.RegressionResult
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.*

object PdfReportGenerator {

    fun generateReport(
        context: Context,
        experimentName: String,
        regression: RegressionResult,
        metadata: com.colorisense.app.data.local.ExperimentMetadata = com.colorisense.app.data.local.ExperimentMetadata(),
        validationStatus: String = "Independent check review not supplied"
    ): File {
        val document = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create() // Standard A4 (points)
        val page = document.startPage(pageInfo)
        val canvas: Canvas = page.canvas
        canvas.drawColor(Color.WHITE)

        val titlePaint = Paint().apply {
            color = Color.rgb(22, 105, 112)
            textSize = 18f
            isFakeBoldText = true
        }

        val textPaint = Paint().apply {
            color = Color.BLACK
            textSize = 11f
        }

        val boldPaint = Paint().apply {
            color = Color.BLACK
            textSize = 11f
            isFakeBoldText = true
        }

        // Header
        canvas.drawText("ColoriSense - Analytical Test Report", 40f, 50f, titlePaint)
        val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
        canvas.drawText("Exported: $dateStr", 40f, 70f, textPaint)
        val label = android.text.TextUtils.ellipsize(experimentName, android.text.TextPaint(textPaint), 510f, android.text.TextUtils.TruncateAt.END).toString()
        canvas.drawText(label, 40f, 87f, textPaint)

        // Divider
        val linePaint = Paint().apply { color = Color.LTGRAY; strokeWidth = 1.5f }
        canvas.drawLine(40f, 98f, 555f, 98f, linePaint)

        // Section 1: Calibration Model
        var y = 125f
        canvas.drawText("1. CALIBRATION PERFORMANCE SUMMARY", 40f, y, boldPaint)
        y += 25f
        canvas.drawText("Feature Metric Used: ${regression.feature.displayName}", 50f, y, textPaint)
        y += 20f
        canvas.drawText("Fitted Formula: ${regression.formulaString}", 50f, y, textPaint)
        y += 20f
        canvas.drawText("Coefficient of Determination (R²): %.4f".scientificFormat(regression.rSquared), 50f, y, textPaint)
        y += 20f
        canvas.drawText("Estimated detection limit (LOD): %.3f µM".scientificFormat(regression.lod), 50f, y, textPaint)
        y += 20f
        canvas.drawText("Estimated quantification limit (LOQ): %.3f µM".scientificFormat(regression.loq), 50f, y, textPaint)

        y += 20f
        canvas.drawText("OLS fit: n=${regression.points.size}; range=${regression.points.minOfOrNull { it.first } ?: "-"} to ${regression.points.maxOfOrNull { it.first } ?: "-"} µM", 50f, y, textPaint)
        y += 20f
        canvas.drawText("Review diagnostics and residuals in the full ZIP export.", 50f, y, textPaint)
        y += 30f
        canvas.drawText("Image-based RGB analysis; this report is not a UV-Vis measurement.", 40f, y, textPaint)
        y += 18f
        canvas.drawText("LOD/LOQ: source=${regression.sigmaSource}, blank n=${regression.blankCount}, method v${regression.methodVersion}.", 40f, y, textPaint)
        y += 22f
        listOf("Operator: ${metadata.operator}","Analyte: ${metadata.analyte} | Batch: ${metadata.batch}","Conditions: ${metadata.conditions}").forEach { value ->
            canvas.drawText(android.text.TextUtils.ellipsize(value,android.text.TextPaint(textPaint),510f,android.text.TextUtils.TruncateAt.END).toString(),40f,y,textPaint); y+=18f
        }
        y += 12f
        canvas.drawText("Quantification review:",40f,y,boldPaint);y+=18f
        val reviewLines=validationStatus.chunked(82).take(4)
        reviewLines.forEach{canvas.drawText(it,40f,y,textPaint);y+=16f}
        // Section 2: Review block
        y += 60f
        canvas.drawLine(40f, y, 555f, y, linePaint)
        y += 30f
        canvas.drawText("Operator: ______________________    Review status: Not reviewed", 40f, y, textPaint)

        document.finishPage(page)

        val outputFile = File(context.cacheDir, "ColoriSense_Report_${System.currentTimeMillis()}.pdf")
        FileOutputStream(outputFile).use { out ->
            document.writeTo(out)
        }
        document.close()

        return outputFile
    }
}
