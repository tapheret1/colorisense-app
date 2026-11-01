package com.colorisense.app.data.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.PointF
import com.colorisense.app.core.model.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class CalibrationSnapshot(
    val samples: List<Pair<SwabRoi, PixelStatistics>>,
    val regressions: List<RegressionResult>,
    val selectedFeature: ColorFeature,
    val excludeBlank: Boolean,
    val metadata: ExperimentMetadata = ExperimentMetadata(),
    val fitMin: Double? = null,
    val fitMax: Double? = null,
    val validation: ValidationStudy = ValidationStudy()
)

object CalibrationSnapshotStore {
    fun encode(snapshot: CalibrationSnapshot): String {
        val samples = JSONArray()
        snapshot.samples.forEach { (roi, stats) ->
            samples.put(JSONObject().apply {
                put("id", roi.id); put("cx", roi.center.x.toDouble()); put("cy", roi.center.y.toDouble())
                put("width", roi.width.toDouble()); put("height", roi.height.toDouble())
                put("rotation", roi.rotationDegrees.toDouble()); put("shape", roi.shape.name)
                put("sampleType", roi.sampleType.name); put("label", roi.label)
                put("concentration", roi.concentration); put("blank", roi.isBlank)
                put("meanR", stats.meanR.takeIf { it.isFinite() } ?: JSONObject.NULL); put("meanG", stats.meanG.takeIf { it.isFinite() } ?: JSONObject.NULL); put("meanB", stats.meanB.takeIf { it.isFinite() } ?: JSONObject.NULL)
                put("stdR", stats.stdR.takeIf { it.isFinite() } ?: JSONObject.NULL); put("stdG", stats.stdG.takeIf { it.isFinite() } ?: JSONObject.NULL); put("stdB", stats.stdB.takeIf { it.isFinite() } ?: JSONObject.NULL)
                put("validPixels", stats.validPixelCount); put("totalPixels", stats.totalPixelCount)
                put("glareRatio", stats.glareRatio); put("samplingStatus",stats.samplingStatus)
            })
        }
        val regressions = JSONArray()
        snapshot.regressions.forEach { reg ->
            val points = JSONArray()
            reg.points.forEach { (x,y) -> points.put(JSONArray().put(x).put(y)) }
            regressions.put(JSONObject().apply {
                put("feature", reg.feature.name); put("slope", reg.slope.takeIf { it.isFinite() } ?: JSONObject.NULL); put("intercept", reg.intercept.takeIf { it.isFinite() } ?: JSONObject.NULL)
                put("rSquared", reg.rSquared.takeIf { it.isFinite() } ?: JSONObject.NULL); put("lod", reg.lod ?: JSONObject.NULL); put("loq", reg.loq ?: JSONObject.NULL); put("points", points)
                put("status",reg.status); put("sigma",reg.sigma ?: JSONObject.NULL); put("sigmaSource",reg.sigmaSource)
                put("blankCount",reg.blankCount); put("methodVersion",reg.methodVersion)
            })
        }
        return JSONObject().apply {
            put("version", 4);
            put("validation",JSONObject().apply {
                put("maxBiasPercent",snapshot.validation.criteria.maxBiasPercent ?: JSONObject.NULL);put("maxRsdPercent",snapshot.validation.criteria.maxRsdPercent ?: JSONObject.NULL)
                put("checks",JSONArray().apply{snapshot.validation.checks.forEach{r->put(JSONObject().apply{
                    put("label",r.label);put("expected",r.expected);put("predicted",r.predicted);put("response",r.response);put("fingerprint",r.fingerprint);put("evidenceKey",r.evidenceKey);put("imageFileName",r.imageFileName);put("measurementJson",r.measurementJson);put("independent",r.independent);put("measuredAt",r.measuredAt)
                })}})
            }); put("metadata", JSONObject().apply {
                put("operator",snapshot.metadata.operator);put("analyte",snapshot.metadata.analyte);put("batch",snapshot.metadata.batch);put("conditions",snapshot.metadata.conditions)
            }); put("fitMin",snapshot.fitMin ?: JSONObject.NULL);put("fitMax",snapshot.fitMax ?: JSONObject.NULL); put("selectedFeature", snapshot.selectedFeature.name)
            put("excludeBlank", snapshot.excludeBlank); put("samples", samples); put("regressions", regressions)
        }.toString()
    }

    fun decode(json: String): CalibrationSnapshot {
        val root = JSONObject(json)
        require(root.getInt("version") in 1..4) { "Phiên bản dữ liệu chưa được hỗ trợ." }
        val data = root.getJSONArray("samples")
        val samples = (0 until data.length()).map { i ->
            val p = data.getJSONObject(i)
            val roi = SwabRoi(p.getInt("id"), PointF(p.getDouble("cx").toFloat(), p.getDouble("cy").toFloat()),
                width = p.getDouble("width").toFloat(), height = p.getDouble("height").toFloat(),
                rotationDegrees = p.getDouble("rotation").toFloat(), shape = RoiShape.valueOf(p.getString("shape")),
                sampleType = SampleType.valueOf(p.getString("sampleType")), label = p.getString("label"),
                concentration = p.getDouble("concentration"), isBlank = p.getBoolean("blank"))
            val stats = PixelStatistics(p.optDouble("meanR",Double.NaN), p.optDouble("stdR",Double.NaN), p.optDouble("meanG",Double.NaN),
                p.optDouble("stdG",Double.NaN), p.optDouble("meanB",Double.NaN), p.optDouble("stdB",Double.NaN),
                p.getInt("validPixels"), p.getInt("totalPixels"), p.getDouble("glareRatio"),p.optString("samplingStatus","LEGACY_UNVERIFIED"))
            roi to stats
        }
        val regs = root.getJSONArray("regressions")
        val regressions = (0 until regs.length()).map { i ->
            val p = regs.getJSONObject(i)
            val points = p.getJSONArray("points")
            RegressionResult(ColorFeature.valueOf(p.getString("feature")), p.optDouble("slope",Double.NaN),
                p.optDouble("intercept",Double.NaN), p.optDouble("rSquared",Double.NaN), p.optDouble("lod",Double.NaN).takeIf { it.isFinite() }, p.optDouble("loq",Double.NaN).takeIf { it.isFinite() },
                (0 until points.length()).map { j -> points.getJSONArray(j).let { it.getDouble(0) to it.getDouble(1) } },
                p.optString("status","VALID"),p.optDouble("sigma",Double.NaN).takeIf { it.isFinite() },
                p.optString("sigmaSource","LEGACY"),p.optInt("blankCount",0),p.optInt("methodVersion",1))
        }
        return CalibrationSnapshot(samples, regressions, ColorFeature.valueOf(root.getString("selectedFeature")), root.getBoolean("excludeBlank"),
            root.optJSONObject("metadata")?.let { ExperimentMetadata(it.optString("operator"),it.optString("analyte"),it.optString("batch"),it.optString("conditions")) } ?: ExperimentMetadata(),
            root.optDouble("fitMin",Double.NaN).takeIf { it.isFinite() },root.optDouble("fitMax",Double.NaN).takeIf { it.isFinite() },
            root.optJSONObject("validation")?.let{v->val rows=v.optJSONArray("checks") ?: JSONArray()
                require(rows.length()<=300){"Quá nhiều phép kiểm tra"}
                ValidationStudy(ValidationCriteria(v.optDouble("maxBiasPercent",Double.NaN).takeIf{it.isFinite()},v.optDouble("maxRsdPercent",Double.NaN).takeIf{it.isFinite()}),
                    (0 until rows.length()).map{n->val r=rows.getJSONObject(n);CheckRecord(r.getString("label"),r.getDouble("expected"),r.getDouble("predicted"),r.getDouble("response"),r.getString("fingerprint"),r.getString("evidenceKey"),r.getString("imageFileName"),r.getString("measurementJson"),r.getBoolean("independent"),r.getLong("measuredAt"))})
            } ?: ValidationStudy())
    }

    fun saveImage(context: Context, bitmap: Bitmap): String {
        val dir = File(context.filesDir, "calibration_images").apply { mkdirs() }
        val file = File(dir, "${UUID.randomUUID()}.png")
        try {
            file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) { "Không lưu được ảnh." } }
        } catch (error: Exception) { file.delete(); throw error }
        return file.name
    }

    fun imageFile(context: Context, name: String): File {
        require(name == File(name).name) { "Tên ảnh không hợp lệ." }
        return File(File(context.filesDir, "calibration_images"), name)
    }

    fun loadImage(context: Context, name: String): Bitmap =
        BitmapFactory.decodeFile(imageFile(context, name).absolutePath) ?: error("Không đọc được ảnh đã lưu.")
}
