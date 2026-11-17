package com.colorisense.app.core.export

import android.content.Context
import android.graphics.Bitmap
import com.colorisense.app.data.local.CalibrationSnapshot
import com.colorisense.app.data.local.CalibrationSnapshotStore
import org.json.JSONObject
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object CalibrationArchiveExporter {
    fun export(context: Context, image: Bitmap, snapshot: CalibrationSnapshot, title: String): File {
        val file = File(context.cacheDir, "ColoriSense_Full_${System.currentTimeMillis()}.zip")
        fun csv(values: List<Any?>): String = values.joinToString(",") {
            "\"" + (if(it == null || it is Double && !it.isFinite()) "" else it.toString()).replace("\"", "\"\"") + "\""
        }
        try {
            ZipOutputStream(file.outputStream()).use { zip ->
                fun text(name: String, value: String) {
                    zip.putNextEntry(ZipEntry(name)); zip.write(value.toByteArray(Charsets.UTF_8)); zip.closeEntry()
                }
                zip.putNextEntry(ZipEntry("original.png"))
                check(image.compress(Bitmap.CompressFormat.PNG, 100, zip)) { "Không xuất được ảnh gốc." }
                zip.closeEntry()
                val json = JSONObject(CalibrationSnapshotStore.encode(snapshot)).apply {
                    put("appVersion",context.packageManager.getPackageInfo(context.packageName,0).versionName)
                    put("model","OLS"); put("roiInnerScale",0.85)
                    put("title",title); put("exportedAtEpochMs",System.currentTimeMillis())
                    put("imageWidth",image.width); put("imageHeight",image.height)
                    put("concentrationUnit","µM"); put("channelScale","0-255")
                }
                text("analysis.json",json.toString(2))
                snapshot.validation.checks.map{it.imageFileName}.distinct().forEach{name->
                    val evidence=CalibrationSnapshotStore.imageFile(context,name)
                    require(evidence.exists()){ "Thiếu ảnh kiểm tra $name" }
                    zip.putNextEntry(ZipEntry("check_images/$name"));evidence.inputStream().use{it.copyTo(zip)};zip.closeEntry()
                }
                val validation=com.colorisense.app.core.diagnostics.ValidationReview.evaluate(snapshot)
                text("independent_checks.csv","\uFEFF"+ (listOf(csv(listOf("Sample","Expected_uM","Predicted_diagnostic_uM","Error_percent","Independent_attested","Calibration_fingerprint","Image_file","Measured_at_epoch_ms")))+snapshot.validation.checks.map{r->csv(listOf(r.label,r.expected,r.predicted,(r.predicted-r.expected)/r.expected*100,r.independent,r.fingerprint,r.imageFileName,r.measuredAt))}).joinToString("\r\n"))
                text("validation_review.txt", "Criteria apply only to supplied check data; not certification.\n"+validation.reasons.joinToString("\n")+"\nQuantification: "+(com.colorisense.app.core.diagnostics.ValidationReview.quantitativeBlock(snapshot) ?: "Eligible within range and above LOQ; laboratory review required."))
                val selected = snapshot.regressions.firstOrNull { it.feature == snapshot.selectedFeature }
                val quality = com.colorisense.app.core.diagnostics.ResearchQuality.review(snapshot.samples,selected,image.width,image.height,snapshot.excludeBlank)
                text("quality_review.txt", (listOf("Diagnostic notes, not validation or certification.") + quality).joinToString("\n"))
                val residuals = mutableListOf(csv(listOf("Feature","Concentration_uM","Observed","Predicted","Residual")))
                snapshot.regressions.forEach { reg -> (if(reg.isValid) reg.points else emptyList()).forEach { (x,y) ->
                    residuals.add(csv(listOf(reg.feature.name,x,y,reg.slope*x+reg.intercept,y-(reg.slope*x+reg.intercept))))
                } }
                text("residuals.csv", "\uFEFF" + residuals.joinToString("\r\n"))
                val data = mutableListOf(csv(listOf("Sample","Label","Concentration_uM","Blank","Center_x_px","Center_y_px","Width_px","Height_px","Angle_deg","Shape","Mean_R","SD_R_pixel","Mean_G","SD_G_pixel","Mean_B","SD_B_pixel","R_norm","R_G","R_B","G_B","Valid_pixels","Total_pixels","Glare_fraction","Sampling_status")))
                snapshot.samples.forEach { (r,s) -> data.add(csv(listOf(r.id,r.label,r.concentration,r.isBlank,r.center.x,r.center.y,r.width,r.height,r.rotationDegrees,r.shape.name,s.meanR,s.stdR,s.meanG,s.stdG,s.meanB,s.stdB,s.rNorm,s.ratioRG,s.ratioRB,s.ratioGB,s.validPixelCount,s.totalPixelCount,s.glareRatio,s.samplingStatus))) }
                text("samples.csv", "\uFEFF" + data.joinToString("\r\n"))
                val fits = mutableListOf(csv(listOf("Feature","Slope","Intercept","R_squared","LOD_estimate_uM","LOQ_estimate_uM","N","Concentrations_in_fit_uM","Fit_status","Sigma","Sigma_source","Blank_count","Method_version")))
                snapshot.regressions.forEach { r -> fits.add(csv(listOf(r.feature.name,r.slope,r.intercept,r.rSquared,r.lod,r.loq,r.points.size,r.points.joinToString(";") { it.first.toString() },r.status,r.sigma,r.sigmaSource,r.blankCount,r.methodVersion))) }
                text("regressions.csv", "\uFEFF" + fits.joinToString("\r\n"))
                text("README.txt", """ColoriSense — Full analysis archive
Title: $title
original.png: original analyzed image, lossless PNG.
analysis.json: ROI geometry, concentrations, pixel statistics, all fitted models and fit policy.
samples.csv: per-ROI RGB means, within-ROI pixel SD, features and geometry in image pixels.
regressions.csv: fitted model coefficients and exact concentrations included in each fit.

Sampling: inner ROI dimensions = 85% of selected ellipse/rectangle; angle follows the ROI.
Pixel rejection: HSV (0–255 scale) V>245 and S<12 for glare, V<15 for shadows.
Method v2: fewer than 8 pixels -> invalid sample; no unfiltered fallback. Legacy snapshots retain old sampling/fit results.
RGB SD describes pixels within one ROI; it is not independent experimental replicate uncertainty.
Method v2 LOD/LOQ: SD of feature responses across >=3 valid blank ROIs; unavailable for insufficient data/zero variance. Blank ROIs must represent an appropriate replicate design; independent validation required.
Transformed RGB signals are not measured UV–Vis spectra.
Selected feature: ${snapshot.selectedFeature.name}; exclude blank in OLS: ${snapshot.excludeBlank}.
Saved/exported models are OLS; any quadratic preview is not the saved model.
""")
            }
            return file
        } catch (error: Exception) { file.delete(); throw error }
    }
}
