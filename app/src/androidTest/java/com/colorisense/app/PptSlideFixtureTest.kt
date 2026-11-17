package com.colorisense.app

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.PointF
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import androidx.room.Room
import com.colorisense.app.core.algorithm.*
import com.colorisense.app.core.model.*
import com.colorisense.app.core.export.CalibrationArchiveExporter
import com.colorisense.app.data.local.*
import com.colorisense.app.data.local.entity.CalibrationEntity
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.junit.Test
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import java.io.File

/** Explicit, opt-in real-image experiment. Never writes to user DB in a normal test run. */
class PptSlideFixtureTest {
    @Test fun analyzeSlide5WithDocumentedConcentrations() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("runPptFixture")=="true")
        val context=ApplicationProvider.getApplicationContext<Context>()
        val assets=InstrumentationRegistry.getInstrumentation().context.assets
        val image=assets.open("ppt_slide5.png").use { BitmapFactory.decodeStream(it) }
        val entries=JSONArray(assets.open("ppt_slide5_rois.json").bufferedReader().readText())
        val samples=(0 until entries.length()).map { index ->
            val p=entries.getJSONObject(index);val c=p.getDouble("concentration")
            val roi=SwabRoi(index,PointF(p.getDouble("cx").toFloat(),p.getDouble("cy").toFloat()),
                width=p.getDouble("w").toFloat(),height=p.getDouble("h").toFloat(),rotationDegrees=0f,
                shape=RoiShape.ELLIPSE,sampleType=SampleType.MANUAL,concentration=c,isBlank=c==0.0,
                label=if(c==0.0) "Blank" else "$c µM")
            roi to ColorimetryEngine.extractRoiStatistics(image,roi)
        }
        assertEquals(11,samples.size);assertTrue(samples.all { it.second.isUsable })
        val fits=ColorFeature.values().map { RegressionEngine.computeRegression(samples,it,true) }
        assertTrue(fits.all { it.isValid && it.points.size==10 })
        assertTrue(fits.all { it.lod==null && it.blankCount==1 })
        val snapshot=CalibrationSnapshot(samples,fits,ColorFeature.RAW_R,true)
        val json=CalibrationSnapshotStore.encode(snapshot)
        File(context.cacheDir,"ppt_slide5_analysis.json").writeText(json)
        val archive=CalibrationArchiveExporter.export(context,image,snapshot,"PPT slide 5 · toàn dải")
        archive.copyTo(File(context.cacheDir,"ppt_slide5_test.zip"),overwrite=true);archive.delete()
        val db=Room.databaseBuilder(context,AppDatabase::class.java,"colorisense_db")
            .addMigrations(AppDatabase.MIGRATION_1_2,AppDatabase.MIGRATION_2_3,AppDatabase.MIGRATION_3_4).build()
        try { runBlocking {
            val title="PPT Slide 5 · 3.125–500 µM"
            if(db.calibrationDao().getAllCalibrations().first().none { it.title==title }) {
                val imageName=CalibrationSnapshotStore.saveImage(context,image)
                val reg=fits.first { it.feature==ColorFeature.RAW_R }
                try { db.calibrationDao().insertCalibration(CalibrationEntity(title=title,featureName=reg.feature.name,
                    slope=reg.slope,intercept=reg.intercept,rSquared=reg.rSquared,lod=reg.lod,loq=reg.loq,
                    snapshotJson=json,imageFileName=imageName)) }
                catch(e:Exception) { CalibrationSnapshotStore.imageFile(context,imageName).delete();throw e }
            }
        } } finally { db.close() }
    }
}
