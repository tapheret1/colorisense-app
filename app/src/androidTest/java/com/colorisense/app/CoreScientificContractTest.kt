package com.colorisense.app
import android.graphics.*
import com.colorisense.app.core.algorithm.*
import com.colorisense.app.core.model.*
import org.junit.Assert.*
import org.junit.Test
class CoreScientificContractTest {
    private fun sample(c:Double,r:Double) = SwabRoi(c.toInt(),PointF(20f,20f),concentration=c) to PixelStatistics(r,1.0,120.0,1.0,130.0,1.0,100,100,0.0)
    @Test fun rejectedPixelsAreNeverSilentlyReintroduced() {
        val image=Bitmap.createBitmap(50,50,Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
        val stats=ColorimetryEngine.extractRoiStatistics(image,SwabRoi(0,PointF(25f,25f),width=30f,height=30f))
        assertEquals(0,stats.validPixelCount)
        assertTrue(stats.meanR.isNaN())
    }
    @Test fun singularFitDoesNotMasqueradeAsZero() {
        val fit=RegressionEngine.computeRegression(listOf(sample(1.0,100.0),sample(1.0,120.0)),ColorFeature.RAW_R,true)
        assertTrue(fit.slope.isNaN())
    }
    @Test fun missingNoiseDataDoesNotInventDetectionLimit() {
        val fit=RegressionEngine.computeRegression(listOf(sample(1.0,7.0),sample(2.0,9.0),sample(3.0,11.0)),ColorFeature.RAW_R,true)
        assertNull(fit.lod)
    }
    @Test fun absorbanceWithoutReferenceIsUndefined() {
        assertTrue(sample(1.0,100.0).second.getFeatureValue(ColorFeature.ABS_RED).isNaN())
    }
    @Test fun blankReplicateNoiseUsesFeatureResponseNotPixelSd() {
        val blanks=listOf(8.0,10.0,12.0).mapIndexed { i,r -> sample(0.0,r).let { it.first.copy(id=20+i,isBlank=true) to it.second.copy(stdR=99.0) } }
        val fit=RegressionEngine.computeRegression(blanks+listOf(sample(1.0,7.0),sample(2.0,9.0),sample(3.0,11.0)),ColorFeature.RAW_R,true)
        assertEquals(2.0,fit.slope,1e-12);assertEquals(2.0,fit.sigma!!,1e-12)
        assertEquals(3.3,fit.lod!!,1e-12);assertEquals(10.0,fit.loq!!,1e-12)
        assertEquals("BLANK_ROI_SD",fit.sigmaSource);assertEquals(3,fit.blankCount)
    }
    @Test fun logFeatureAndOpticalTabUseIdenticalBlankReference() {
        val blanks=listOf(sample(0.0,180.0),sample(0.0,220.0))
        val reference=RegressionEngine.blankReference(blanks)!!
        val stats=sample(1.0,100.0).second
        val expected=0.3010299956639812
        assertEquals(expected,stats.getFeatureValue(ColorFeature.ABS_RED,reference),1e-12)
        assertEquals(expected,SpectrophotometerEngine.computeAbsorbance(stats,reference).absorbanceRed,1e-12)
        val fit=RegressionEngine.computeRegression(blanks+listOf(sample(1.0,100.0),sample(2.0,50.0)),ColorFeature.ABS_RED,true)
        assertEquals(expected,fit.points.first().second,1e-12)
        assertNull(fit.lod)
    }
    @Test fun badSampleDoesNotSilentlyEnterFitOrBecomeZero() {
        val invalid=sample(2.0,9.0).let { it.first to it.second.copy(validPixelCount=0,samplingStatus="INSUFFICIENT_PIXELS") }
        val fit=RegressionEngine.computeRegression(listOf(sample(1.0,7.0),invalid,sample(3.0,11.0)),ColorFeature.RAW_R,true)
        assertFalse(fit.isValid);assertEquals("INVALID_SAMPLE_OR_REFERENCE",fit.status)
        assertNull(fit.predict(9.0));assertNull(fit.lod)
    }
    @Test fun constantResponseAndZeroBlankVarianceDoNotReportZeroLimits() {
        val data=listOf(sample(1.0,7.0),sample(2.0,7.0),sample(3.0,7.0))
        val fit=RegressionEngine.computeRegression(data,ColorFeature.RAW_R,true)
        assertTrue(fit.isValid);assertTrue(fit.rSquared.isNaN());assertNull(fit.predict(7.0));assertNull(fit.lod)
        val blanks=List(3) { sample(0.0,10.0) }
        val line=RegressionEngine.computeRegression(blanks+listOf(sample(1.0,7.0),sample(2.0,9.0)),ColorFeature.RAW_R,true)
        assertEquals("ZERO_BLANK_VARIANCE",line.sigmaSource);assertNull(line.lod)
        assertTrue(sample(1.0,100.0).second.copy(meanG=0.0).ratioRG.isNaN())
    }
    @Test fun nullMeasurementsRoundTripAndLegacyRemainsLabeled() {
        val stats=sample(1.0,100.0).second.copy(meanR=Double.NaN,stdR=Double.NaN,validPixelCount=0,samplingStatus="INSUFFICIENT_PIXELS")
        val samples=listOf(sample(1.0,100.0).first to stats)
        val fit=RegressionEngine.computeRegression(samples,ColorFeature.RAW_R,true)
        val snap=com.colorisense.app.data.local.CalibrationSnapshot(samples,listOf(fit),ColorFeature.RAW_R,true)
        val json=com.colorisense.app.data.local.CalibrationSnapshotStore.encode(snap)
        assertFalse(json.contains("NaN"))
        val restored=com.colorisense.app.data.local.CalibrationSnapshotStore.decode(json)
        assertTrue(restored.samples.single().second.meanR.isNaN());assertNull(restored.regressions.single().lod)
        assertEquals(2,restored.regressions.single().methodVersion)
        val valid=RegressionEngine.computeRegression(listOf(sample(1.0,7.0),sample(2.0,9.0)),ColorFeature.RAW_R,true)
        val legacy=org.json.JSONObject(com.colorisense.app.data.local.CalibrationSnapshotStore.encode(snap.copy(samples=listOf(sample(1.0,7.0)),regressions=listOf(valid))))
        legacy.put("version",1)
        val reg=legacy.getJSONArray("regressions").getJSONObject(0)
        listOf("status","sigma","sigmaSource","blankCount","methodVersion").forEach { reg.remove(it) }
        reg.put("lod",1.234)
        legacy.getJSONArray("samples").getJSONObject(0).remove("samplingStatus")
        val old=com.colorisense.app.data.local.CalibrationSnapshotStore.decode(legacy.toString())
        assertEquals(1,old.regressions.single().methodVersion);assertEquals("LEGACY",old.regressions.single().sigmaSource)
        assertEquals(1.234,old.regressions.single().lod!!,0.0)
    }
    @Test fun quadraticFitUsesScaledStableSolveAndRejectsDuplicateLevels() {
        val pts=listOf(0.0,50.0,100.0,200.0,400.0,1000.0,5000.0).map { it to (.0002*it*it-0.3*it+12.0) }
        val poly=SpectrophotometerEngine.fitPolynomial(pts)
        assertEquals(.0002,poly.a,1e-12);assertEquals(-.3,poly.b,1e-10);assertEquals(12.0,poly.c,1e-7)
        assertTrue(SpectrophotometerEngine.fitPolynomial(listOf(1.0 to 2.0,1.0 to 3.0,2.0 to 4.0)).a.isNaN())
    }
    @Test fun unavailableFormattingNeverTruncatesNullIntoMisleadingText() {
        assertEquals("—", "%.2f".scientificFormat(null))
        assertEquals("—", "%.4f".scientificFormat(Double.NaN))
    }

    @Test fun normalizedFeatureSigmaUsesNormalizedBlankResponses() {
        val blankMeans=listOf(8.0,10.0,12.0)
        val blanks=blankMeans.map { sample(0.0,it) }
        val reg=RegressionEngine.computeRegression(blanks+listOf(sample(1.0,20.0),sample(2.0,30.0)),ColorFeature.R_NORM,true)
        val values=blankMeans.map { it/(it+120.0+130.0) }
        val mean=values.average()
        val expected=kotlin.math.sqrt(values.sumOf { (it-mean)*(it-mean) }/2.0)
        assertEquals(expected,reg.sigma!!,1e-12)
        assertEquals(3.3*expected/kotlin.math.abs(reg.slope),reg.lod!!,1e-12)
    }
    @Test fun invalidMeasurementsExportAsMissingWithStatus() {
        val context=androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val image=Bitmap.createBitmap(50,50,Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
        val roi=SwabRoi(0,PointF(25f,25f),width=30f,height=30f,concentration=1.0)
        val stats=ColorimetryEngine.extractRoiStatistics(image,roi)
        val samples=listOf(roi to stats)
        val reg=RegressionEngine.computeRegression(samples,ColorFeature.RAW_R,true)
        val excel=com.colorisense.app.core.export.ExcelExporter.exportToExcel(context,samples,listOf(reg))
        try { excel.inputStream().use { input -> org.apache.poi.xssf.usermodel.XSSFWorkbook(input).use { wb ->
            assertEquals("N/A",wb.getSheet("Calibration_Data").getRow(1).getCell(4).stringCellValue)
            assertEquals("N/A",wb.getSheet("Regression_Summary").getRow(1).getCell(5).stringCellValue)
            assertEquals("INSUFFICIENT_POINTS",wb.getSheet("Regression_Summary").getRow(1).getCell(7).stringCellValue)
        } } } finally { excel.delete() }
        val archive=com.colorisense.app.core.export.CalibrationArchiveExporter.export(context,image,
            com.colorisense.app.data.local.CalibrationSnapshot(samples,listOf(reg),ColorFeature.RAW_R,true),"Invalid")
        try { java.util.zip.ZipFile(archive).use { zip ->
            val csv=zip.getInputStream(zip.getEntry("samples.csv")).bufferedReader().readText()
            assertFalse(csv.contains("NaN"));assertTrue(csv.contains("INSUFFICIENT_PIXELS"))
            val json=org.json.JSONObject(zip.getInputStream(zip.getEntry("analysis.json")).bufferedReader().readText())
            assertTrue(json.getJSONArray("regressions").getJSONObject(0).isNull("lod"))
        } } finally { archive.delete() }
    }

}
