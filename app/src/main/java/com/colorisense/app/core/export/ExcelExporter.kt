package com.colorisense.app.core.export

import android.content.Context
import com.colorisense.app.core.model.ColorFeature
import com.colorisense.app.core.model.PixelStatistics
import com.colorisense.app.core.model.RegressionResult
import com.colorisense.app.core.model.SwabRoi
import org.apache.poi.ss.usermodel.FillPatternType
import org.apache.poi.ss.usermodel.IndexedColors
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import java.io.File
import java.io.FileOutputStream

object ExcelExporter {

    fun exportToExcel(
        context: Context,
        roisWithStats: List<Pair<SwabRoi, PixelStatistics>>,
        regressionResults: List<RegressionResult>,
        metadata: com.colorisense.app.data.local.ExperimentMetadata = com.colorisense.app.data.local.ExperimentMetadata(),
        fitMin: Double? = null, fitMax: Double? = null,
        validation: com.colorisense.app.data.local.ValidationStudy = com.colorisense.app.data.local.ValidationStudy()
    ): File {
        val workbook = XSSFWorkbook()

        // ══════════════════════════════════════════════════════════════
        // SHEET 1: README Guide
        // ══════════════════════════════════════════════════════════════
        val sheetReadme = workbook.createSheet("README_Guide")
        val headerStyle = workbook.createCellStyle().apply {
            fillForegroundColor = IndexedColors.GREY_25_PERCENT.index
            fillPattern = FillPatternType.SOLID_FOREGROUND
        }

        val readmeRows = listOf(
            Pair("OPERATOR", metadata.operator),Pair("ANALYTE", metadata.analyte),Pair("BATCH", metadata.batch),Pair("CONDITIONS", metadata.conditions),
            Pair("FIT_SELECTION", "${fitMin ?: "all"} to ${fitMax ?: "all"} µM; blank policy per saved model"),
            Pair("PROJECT", "ColoriSense: Image-Based RGB Analysis"),
            Pair("UNITS", " concentrations in µM, RGB channel intensity 0–255"),
            Pair("METRIC: R_norm", "R / (R + G + B); undefined for near-zero denominator"),
            Pair("METRIC: R/G", "Ratio of mean Red to mean Green channel"),
            Pair("LOD / LOQ", "Method v2: 3.3/10 * SD of feature responses across at least 3 blank ROIs / abs(slope). Unavailable when evidence insufficient; blank ROIs require an appropriate replicate design. Legacy limits retained and labeled."),
            Pair("SD", "Within-ROI pixel standard deviation, not independent replicate uncertainty"),
            Pair("OPTICS", "RGB transforms are not measured UV-Vis spectra; quadratic previews are not saved OLS models")
        )

        readmeRows.forEachIndexed { i, (k, v) ->
            val row = sheetReadme.createRow(i)
            row.createCell(0).apply { setCellValue(k); cellStyle = headerStyle }
            row.createCell(1).setCellValue(v)
        }
        sheetReadme.setColumnWidth(0, 24 * 256)
        sheetReadme.setColumnWidth(1, 90 * 256)

        // ══════════════════════════════════════════════════════════════
        // SHEET 2: Calibration_Data
        // ══════════════════════════════════════════════════════════════
        val sheetData = workbook.createSheet("Calibration_Data")
        val headers = listOf(
            "Sample ID", "Label", "Concentration (µM)", "Is Blank",
            "Mean R", "SD R", "RSD R (%)",
            "Mean G", "SD G", "RSD G (%)",
            "Mean B", "SD B", "RSD B (%)",
            "Ratio R/G", "Normalized Red (R_norm)", "Valid Pixels",
            "Ratio R/B", "Ratio G/B", "Center x (px)", "Center y (px)", "ROI width (px)", "ROI height (px)",
            "ROI angle (deg)", "ROI shape", "Total Pixels", "Glare fraction", "Sampling status"
        )

        val headerRow = sheetData.createRow(0)
        headers.forEachIndexed { idx, h ->
            headerRow.createCell(idx).apply {
                setCellValue(h)
                cellStyle = headerStyle
            }
        }

        roisWithStats.forEachIndexed { index, (roi, stats) ->
            val row = sheetData.createRow(index + 1)
            row.createCell(0).setCellValue(roi.id.toDouble())
            row.createCell(1).setCellValue(roi.label)
            row.createCell(2).setCellValue(roi.concentration)
            row.createCell(3).setCellValue(if (roi.isBlank) "YES" else "NO")
            row.createCell(4).setMeasurement(stats.meanR)
            row.createCell(5).setMeasurement(stats.stdR)
            row.createCell(6).setMeasurement(stats.rsdR)
            row.createCell(7).setMeasurement(stats.meanG)
            row.createCell(8).setMeasurement(stats.stdG)
            row.createCell(9).setMeasurement(stats.rsdG)
            row.createCell(10).setMeasurement(stats.meanB)
            row.createCell(11).setMeasurement(stats.stdB)
            row.createCell(12).setMeasurement(stats.rsdB)
            row.createCell(13).setMeasurement(stats.ratioRG)
            row.createCell(14).setMeasurement(stats.rNorm)
            row.createCell(15).setCellValue(stats.validPixelCount.toDouble())
            row.createCell(16).setMeasurement(stats.ratioRB)
            row.createCell(17).setMeasurement(stats.ratioGB)
            row.createCell(18).setCellValue(roi.center.x.toDouble())
            row.createCell(19).setCellValue(roi.center.y.toDouble())
            row.createCell(20).setCellValue(roi.width.toDouble())
            row.createCell(21).setCellValue(roi.height.toDouble())
            row.createCell(22).setCellValue(roi.rotationDegrees.toDouble())
            row.createCell(23).setCellValue(roi.shape.name)
            row.createCell(24).setCellValue(stats.totalPixelCount.toDouble())
            row.createCell(25).setMeasurement(stats.glareRatio)
            row.createCell(26).setCellValue(stats.samplingStatus)
        }

        for (i in headers.indices) {
            sheetData.setColumnWidth(i, 23 * 256)
        }

        // ══════════════════════════════════════════════════════════════
        // SHEET 3: Regression_Summary
        // ══════════════════════════════════════════════════════════════
        val sheetReg = workbook.createSheet("Regression_Summary")
        val regHeaders = listOf("Feature Metric", "Formula (Equation)", "Slope (m)", "Intercept (c)", "R² Score", "LOD (µM)", "LOQ (µM)", "Fit status", "Sigma", "Sigma source", "Blank count", "Method version")
        val regHeaderRow = sheetReg.createRow(0)
        regHeaders.forEachIndexed { idx, h ->
            regHeaderRow.createCell(idx).apply {
                setCellValue(h)
                cellStyle = headerStyle
            }
        }

        regressionResults.forEachIndexed { index, reg ->
            val row = sheetReg.createRow(index + 1)
            row.createCell(0).setCellValue(reg.feature.displayName)
            row.createCell(1).setCellValue(reg.formulaString)
            row.createCell(2).setMeasurement(reg.slope)
            row.createCell(3).setMeasurement(reg.intercept)
            row.createCell(4).setMeasurement(reg.rSquared)
            row.createCell(5).setMeasurement(reg.lod)
            row.createCell(6).setMeasurement(reg.loq)
            row.createCell(7).setCellValue(reg.status)
            row.createCell(8).setMeasurement(reg.sigma)
            row.createCell(9).setCellValue(reg.sigmaSource)
            row.createCell(10).setCellValue(reg.blankCount.toDouble())
            row.createCell(11).setCellValue(reg.methodVersion.toDouble())
        }

        for (i in regHeaders.indices) {
            sheetReg.setColumnWidth(i, (if (i < 2) 52 else 22) * 256)
        }

        if(validation.checks.isNotEmpty()) {
            val checks=workbook.createSheet("Independent_Checks")
            val header=checks.createRow(0)
            listOf("Sample","Expected_uM","Predicted_diagnostic_uM","Error_percent","Independent_attested","Fingerprint","Evidence_image","Measured_at_epoch_ms").forEachIndexed{i,name->header.createCell(i).setCellValue(name)}
            validation.checks.forEachIndexed{i,r->val row=checks.createRow(i+1);row.createCell(0).setCellValue(r.label);row.createCell(1).setCellValue(r.expected);row.createCell(2).setMeasurement(r.predicted);row.createCell(3).setMeasurement((r.predicted-r.expected)/r.expected*100);row.createCell(4).setCellValue(r.independent);row.createCell(5).setCellValue(r.fingerprint);row.createCell(6).setCellValue(r.imageFileName);row.createCell(7).setCellValue(r.measuredAt.toString())}
            for(i in 0..7)checks.setColumnWidth(i,30*256)
        }
        val criteriaRow=sheetReadme.createRow(readmeRows.size)
        criteriaRow.createCell(0).setCellValue("CHECK_CRITERIA")
        criteriaRow.createCell(1).setCellValue("Max mean bias=${validation.criteria.maxBiasPercent ?: "unset"}%; max between-check RSD=${validation.criteria.maxRsdPercent ?: "unset"}%. Diagnostic values require laboratory review.")
        // Save File to App Cache Directory
        val outputFile = File(context.cacheDir, "ColoriSense_Calibration_${System.currentTimeMillis()}.xlsx")
        FileOutputStream(outputFile).use { out ->
            workbook.write(out)
        }
        workbook.close()

        return outputFile
    }
}

private fun org.apache.poi.ss.usermodel.Cell.setMeasurement(value: Double?) {
    if (value != null && value.isFinite()) setCellValue(value) else setCellValue("N/A")
}
