package com.colorisense.app

import android.graphics.PointF
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.BitmapFactory
import com.colorisense.app.core.export.CalibrationArchiveExporter
import com.colorisense.app.data.local.CalibrationSnapshot
import com.colorisense.app.data.local.CalibrationSnapshotStore
import java.util.zip.ZipFile
import android.content.Context
import androidx.core.content.FileProvider
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.colorisense.app.core.export.ExcelExporter
import com.colorisense.app.core.model.*
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ExcelExportRegressionTest {
    @Test fun exportCanBeOpenedOnAndroid() {
        val stats = PixelStatistics(120.0, 2.0, 170.0, 3.0, 190.0, 4.0, 100, 110, 0.0)
        val roi = SwabRoi(1, PointF(20f, 20f), concentration = 2.0)
        val result = RegressionResult(ColorFeature.RAW_R, -2.0, 124.0, 0.99, 1.0, 3.0, listOf(2.0 to 120.0))
        val file = ExcelExporter.exportToExcel(ApplicationProvider.getApplicationContext(), listOf(roi to stats), listOf(result))
        try {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
            context.contentResolver.openInputStream(uri)!!.use { assertTrue(it.read() >= 0) }
            file.inputStream().use { input -> XSSFWorkbook(input).use { book ->
                assertEquals(3, book.numberOfSheets)
                assertEquals(120.0, book.getSheet("Calibration_Data").getRow(1).getCell(4).numericCellValue, 0.001)
                assertEquals(0.99, book.getSheet("Regression_Summary").getRow(1).getCell(4).numericCellValue, 0.001)
            } }
        } finally { file.delete() }
    }
    @Test fun archiveContainsImageSamplesAndRegression() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val bitmap = Bitmap.createBitmap(20,30,Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(80,130,170)) }
        val roi = SwabRoi(1,PointF(10f,15f),concentration=2.0)
        val stats = PixelStatistics(80.0,1.0,130.0,2.0,170.0,3.0,50,60,.1)
        val reg = RegressionResult(ColorFeature.RAW_R,2.0,76.0,.99,1.0,3.0,listOf(2.0 to 80.0))
        val snapshot = CalibrationSnapshot(listOf(roi to stats),listOf(reg),ColorFeature.RAW_R,true)
        val file = CalibrationArchiveExporter.export(context,bitmap,snapshot,"Archive test")
        try { ZipFile(file).use { zip ->
            assertNotNull(zip.getEntry("README.txt"))
            val json = zip.getInputStream(zip.getEntry("analysis.json")).bufferedReader().readText()
            assertEquals(snapshot.regressions,CalibrationSnapshotStore.decode(json).regressions)
            assertEquals(stats,CalibrationSnapshotStore.decode(json).samples.single().second)
            val image = zip.getInputStream(zip.getEntry("original.png")).use { BitmapFactory.decodeStream(it) }
            assertEquals(20,image.width); assertEquals(30,image.height)
            assertEquals(Color.rgb(80,130,170),image.getPixel(10,15))
            val csv = zip.getInputStream(zip.getEntry("samples.csv")).bufferedReader().readText()
            assertTrue(csv.contains("SD_R_pixel")); assertTrue(csv.contains("80.0"))
            assertNotNull(zip.getEntry("regressions.csv"))
        } } finally { file.delete() }
    }

}
