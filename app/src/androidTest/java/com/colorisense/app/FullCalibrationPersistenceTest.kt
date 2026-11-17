package com.colorisense.app

import android.content.Context
import android.content.ContextWrapper
import android.database.sqlite.SQLiteDatabase
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PointF
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.colorisense.app.core.model.*
import com.colorisense.app.data.local.AppDatabase
import com.colorisense.app.data.local.CalibrationSnapshotStore
import com.colorisense.app.presentation.dashboard.CalibrationStudioViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class FullCalibrationPersistenceTest {
    private fun waitFor(check: () -> Boolean) {
        val until = System.currentTimeMillis() + 15000
        while (!check() && System.currentTimeMillis() < until) Thread.sleep(30)
        assertTrue("Timed out waiting for persistence operation", check())
    }

    @Test fun fullAnalysisReopensAfterDatabaseAndViewModelRecreation() {
        val base = ApplicationProvider.getApplicationContext<Context>()
        val name = "persistence_test_${UUID.randomUUID()}"
        val dir = File(base.cacheDir, name).apply { mkdirs() }
        val context = object : ContextWrapper(base) {
            override fun getApplicationContext(): Context = this
            override fun getFilesDir(): File = dir
        }
        fun open() = Room.databaseBuilder(base, AppDatabase::class.java, name).addMigrations(AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3,AppDatabase.MIGRATION_3_4).build()
        var db = open()
        var imageName: String? = null
        try {
            val model = CalibrationStudioViewModel(db.calibrationDao())
            val bitmap = Bitmap.createBitmap(80, 60, Bitmap.Config.ARGB_8888)
            for (y in 0 until 60) for (x in 0 until 80) bitmap.setPixel(x,y,Color.rgb(80+x,150,180))
            val rois = listOf(
                SwabRoi(0, PointF(15f, 30f), width=18f, height=25f, concentration=0.0, isBlank=true, label="Blank", rotationDegrees=15f),
                SwabRoi(1, PointF(40f, 30f), width=20f, height=28f, concentration=2.0, label="2 µM", rotationDegrees=30f),
                SwabRoi(2, PointF(65f, 30f), width=19f, height=27f, concentration=4.0, label="4 µM", rotationDegrees=-20f))
            model.processImageAndRois(bitmap, rois)
            waitFor { !model.uiState.value.isLoading && model.uiState.value.roisWithStats.size==3 }
            model.setFeature(ColorFeature.RAW_R)
            model.setMetadata(model.uiState.value.metadata.copy(operator="Test operator"))
            val before = model.uiState.value
            model.saveCalibrationToDatabase("Full saved run", context)
            waitFor { !model.uiState.value.isSaving && model.uiState.value.savedTitle != null }
            val saved = runBlocking { db.calibrationDao().getAllCalibrations().first().single() }
            imageName = saved.imageFileName
            assertNotNull(saved.snapshotJson); assertNotNull(saved.imageFileName)
            assertTrue(CalibrationSnapshotStore.imageFile(context,imageName!!).exists())
            bitmap.eraseColor(Color.BLACK)
            db.close(); db = open()
            val reopened = CalibrationStudioViewModel(db.calibrationDao())
            reopened.loadSavedCalibration(saved.id, context)
            waitFor { !reopened.uiState.value.isLoading }
            val after = reopened.uiState.value
            assertNull(after.errorMessage)
            assertEquals("Full saved run",after.savedTitle)
            assertEquals(Color.rgb(120,150,180), after.sourceBitmap!!.getPixel(40,30))
            assertEquals(before.selectedFeature,after.selectedFeature)
            assertEquals(before.excludeBlankInFit,after.excludeBlankInFit)
            assertEquals(before.allRegressions,after.allRegressions)
            for (i in 0..2) {
                val (roi,stats) = after.roisWithStats[i]
                assertEquals(rois[i].id,roi.id); assertEquals(rois[i].center,roi.center)
                assertEquals(rois[i].width,roi.width); assertEquals(rois[i].height,roi.height)
                assertEquals(rois[i].rotationDegrees,roi.rotationDegrees)
                assertEquals(rois[i].concentration,roi.concentration,0.0)
                assertEquals(before.roisWithStats[i].second,stats)
            }
        } finally {
            db.close(); base.deleteDatabase(name)
            imageName?.let { CalibrationSnapshotStore.imageFile(context,it).delete() }
            File(dir,"calibration_images").delete(); dir.delete()
        }
    }

    @Test fun migrationPreservesOldSavedCalibrations() {
        val context=ApplicationProvider.getApplicationContext<Context>()
        val name="migration_test_${UUID.randomUUID()}"
        val path=context.getDatabasePath(name)
        path.parentFile!!.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(path,null).use { old ->
            old.execSQL("CREATE TABLE calibrations (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, title TEXT NOT NULL, targetAnalyte TEXT NOT NULL, featureName TEXT NOT NULL, slope REAL NOT NULL, intercept REAL NOT NULL, rSquared REAL NOT NULL, lod REAL NOT NULL, loq REAL NOT NULL, createdAt INTEGER NOT NULL)")
            old.execSQL("INSERT INTO calibrations VALUES (73, 'Existing calibration', 'Thiram', 'RAW_R', 2.0, 5.0, 0.99, 1.0, 3.0, 123456)")
            old.version=1
        }
        val db=Room.databaseBuilder(context,AppDatabase::class.java,name).addMigrations(AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3,AppDatabase.MIGRATION_3_4).build()
        try {
            val restored=runBlocking { db.calibrationDao().getCalibrationById(73) }!!
            assertEquals("Existing calibration",restored.title)
            assertEquals(.99,restored.rSquared!!,0.0)
            assertNull(restored.snapshotJson); assertNull(restored.imageFileName)
        } finally { db.close(); context.deleteDatabase(name) }
    }
    @Test fun migrationFromV2PreservesSnapshotAndAllowsNullResults() {
        val context=ApplicationProvider.getApplicationContext<Context>()
        val name="migration_v2_${UUID.randomUUID()}"
        val path=context.getDatabasePath(name);path.parentFile!!.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(path,null).use { old ->
            old.execSQL("CREATE TABLE calibrations (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, title TEXT NOT NULL, targetAnalyte TEXT NOT NULL, featureName TEXT NOT NULL, slope REAL NOT NULL, intercept REAL NOT NULL, rSquared REAL NOT NULL, lod REAL NOT NULL, loq REAL NOT NULL, createdAt INTEGER NOT NULL, snapshotJson TEXT DEFAULT NULL, imageFileName TEXT DEFAULT NULL)")
            old.execSQL("INSERT INTO calibrations VALUES (81,'Old full run','Thiram','RAW_R',2,5,0.99,1,3,123456,'{legacySnapshot}','existing.png')")
            old.version=2
        }
        val db=Room.databaseBuilder(context,AppDatabase::class.java,name).addMigrations(AppDatabase.MIGRATION_2_3,AppDatabase.MIGRATION_3_4).build()
        try { runBlocking {
            val old=db.calibrationDao().getCalibrationById(81)!!
            assertEquals("{legacySnapshot}",old.snapshotJson);assertEquals("existing.png",old.imageFileName)
            assertEquals(1.0,old.lod!!,0.0)
            val id=db.calibrationDao().insertCalibration(old.copy(id=0,title="Undefined",slope=null,intercept=null,rSquared=null,lod=null,loq=null))
            val added=db.calibrationDao().getCalibrationById(id)!!
            assertNull(added.slope);assertNull(added.lod)
        } } finally { db.close();context.deleteDatabase(name) }
    }

    @Test fun migration3To4PreservesRecordsAndSoftDeleteCanRestoreExactly() {
        val ctx=ApplicationProvider.getApplicationContext<Context>()
        val name="migration34_${UUID.randomUUID()}"
        val old=SQLiteDatabase.openOrCreateDatabase(ctx.getDatabasePath(name),null)
        old.execSQL("CREATE TABLE calibrations (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,title TEXT NOT NULL,targetAnalyte TEXT NOT NULL,featureName TEXT NOT NULL,slope REAL,intercept REAL,rSquared REAL,lod REAL,loq REAL,createdAt INTEGER NOT NULL,snapshotJson TEXT DEFAULT NULL,imageFileName TEXT DEFAULT NULL)")
        old.execSQL("INSERT INTO calibrations VALUES(97,'Original','Copper','RAW_R',2,5,.99,NULL,NULL,123456,'{preserved}','original.png')")
        old.version=3;old.close()
        val db=Room.databaseBuilder(ctx,AppDatabase::class.java,name).addMigrations(AppDatabase.MIGRATION_3_4).build()
        try{runBlocking{
            val record=db.calibrationDao().getCalibrationById(97)!!
            assertNull(record.deletedAt);assertEquals("{preserved}",record.snapshotJson)
            db.calibrationDao().insertCalibration(record.copy(deletedAt=999L))
            assertEquals(999L,db.calibrationDao().getCalibrationById(97)!!.deletedAt)
            db.calibrationDao().insertCalibration(record)
            assertEquals(record,db.calibrationDao().getCalibrationById(97))
        }}finally{db.close();ctx.deleteDatabase(name)}
    }
}
