package com.colorisense.app

import android.content.Context
import android.graphics.*
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.exifinterface.media.ExifInterface
import androidx.test.core.app.ApplicationProvider
import com.colorisense.app.presentation.camera.ResearchImageLoader
import com.colorisense.app.core.algorithm.*
import com.colorisense.app.core.model.*
import com.colorisense.app.core.diagnostics.ResearchQuality
import com.colorisense.app.core.export.*
import com.colorisense.app.data.local.*
import org.junit.Assert.*
import org.junit.Test
import java.io.*
import java.util.zip.ZipFile

class ResearchWorkflowTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private fun sample(x:Double,y:Double) = SwabRoi(x.toInt(),PointF(50f,50f),width=20f,height=20f,concentration=x) to PixelStatistics(y,1.0,120.0,1.0,130.0,1.0,100,100,0.0)
    @Test fun allEightExifOrientationsPreserveResolutionAndCornerPixels() {
        val file=File.createTempFile("orientation", ".jpg", context.cacheDir)
        val bitmap=Bitmap.createBitmap(80,40,Bitmap.Config.ARGB_8888)
        val colors=intArrayOf(Color.RED,Color.GREEN,Color.BLUE,Color.YELLOW)
        for(y in 0 until 40) for(x in 0 until 80) bitmap.setPixel(x,y,colors[(if(y>=20)2 else 0)+(if(x>=40)1 else 0)])
        // Expected source corner at displayed top-left for EXIF 1..8.
        val expected=intArrayOf(0,1,3,2,0,2,3,1)
        try {
            for(o in 1..8) {
                file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG,100,it) }
                ExifInterface(file).apply { setAttribute(ExifInterface.TAG_ORIENTATION,o.toString());saveAttributes() }
                val decoded=ResearchImageLoader.decode { file.inputStream() }
                assertEquals(if(o>=5)40 else 80,decoded.width)
                assertEquals(if(o>=5)80 else 40,decoded.height)
                val pixel=decoded.getPixel(5,5); val target=colors[expected[o-1]]
                assertTrue("Orientation $o red",kotlin.math.abs(Color.red(pixel)-Color.red(target))<8)
                assertTrue("Orientation $o green",kotlin.math.abs(Color.green(pixel)-Color.green(target))<8)
                assertTrue("Orientation $o blue",kotlin.math.abs(Color.blue(pixel)-Color.blue(target))<8)
            }
        } finally { file.delete() }
    }
    @Test fun pngPixelsAreUnchangedAndCorruptImageIsRejected() {
        val bitmap=Bitmap.createBitmap(20,30,Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(93,147,189)) }
        val out=ByteArrayOutputStream(); bitmap.compress(Bitmap.CompressFormat.PNG,100,out)
        val decoded=ResearchImageLoader.decode { ByteArrayInputStream(out.toByteArray()) }
        assertEquals(20,decoded.width); assertEquals(bitmap.getPixel(3,3),decoded.getPixel(3,3))
        try { ResearchImageLoader.decode { ByteArrayInputStream(byteArrayOf(1,2,3)) }; fail("Corrupt image accepted") } catch(expected:Exception) { }
    }
    @Test fun coreOlsMatchesIndependentKnownLineAndBlankPolicy() {
        val samples=listOf(sample(1.0,7.0),sample(2.0,9.0),sample(3.0,11.0),sample(0.0,100.0).let { it.first.copy(isBlank=true) to it.second })
        val reg=RegressionEngine.computeRegression(samples,ColorFeature.RAW_R,true)
        assertEquals(2.0,reg.slope,1e-12);assertEquals(5.0,reg.intercept,1e-12);assertEquals(1.0,reg.rSquared,1e-12)
        assertEquals(3,reg.points.size);assertEquals(0.0,ResearchQuality.rmse(reg)!!,1e-12)
        assertNull(reg.lod);assertNull(reg.loq) // One blank is not a replicate noise estimate.
        assertNotEquals(reg.slope,RegressionEngine.computeRegression(samples,ColorFeature.RAW_R,false).slope,1e-6)
    }
    @Test fun diagnosticFlagsDistinguishInsufficientLevelsAndFallback() {
        val sample=sample(1.0,100.0)
        val data=listOf(sample.first.copy(center=PointF(1f,1f)) to sample.second.copy(validPixelCount=150,totalPixelCount=100,glareRatio=.3))
        val reg=RegressionEngine.computeRegression(data,ColorFeature.RAW_R,true)
        val notes=ResearchQuality.review(data,reg,100,100,true).joinToString("\n")
        assertTrue(notes.contains("2 mức"));assertTrue(notes.contains("Không có mẫu trắng"))
        assertTrue(notes.contains("vượt mép"));assertTrue(notes.contains("vùng gốc"));assertTrue(notes.contains("Không lập được đường chuẩn"))
    }
    @Test fun fullExportIncludesResidualsAndDiagnostics() {
        val samples=listOf(sample(1.0,7.0),sample(2.0,9.0),sample(3.0,11.0))
        val reg=RegressionEngine.computeRegression(samples,ColorFeature.RAW_R,true)
        val image=Bitmap.createBitmap(100,100,Bitmap.Config.ARGB_8888)
        val file=CalibrationArchiveExporter.export(context,image,CalibrationSnapshot(samples,listOf(reg),ColorFeature.RAW_R,true),"Research")
        try { ZipFile(file).use { zip ->
            val csv=zip.getInputStream(zip.getEntry("residuals.csv")).bufferedReader().readText()
            assertTrue(csv.contains("Residual"));assertTrue(csv.contains("RAW_R"));assertEquals(4,csv.lines().size)
            assertTrue(zip.getInputStream(zip.getEntry("analysis.json")).bufferedReader().readText().contains("appVersion"))
            assertTrue(zip.getInputStream(zip.getEntry("quality_review.txt")).bufferedReader().readText().contains("Không có mẫu trắng"))
        } } finally { file.delete() }
    }
    @Test fun pdfCanBeRenderedOnAndroid() {
        val reg=RegressionEngine.computeRegression(listOf(sample(1.0,7.0),sample(2.0,9.0),sample(3.0,11.0)),ColorFeature.RAW_R,true)
        val file=PdfReportGenerator.generateReport(context,"Research test",reg)
        try { PdfRenderer(ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_READ_ONLY)).use { renderer ->
            assertEquals(1,renderer.pageCount)
            renderer.openPage(0).use { page ->
                val image=Bitmap.createBitmap(page.width,page.height,Bitmap.Config.ARGB_8888)
                page.render(image,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                File(context.cacheDir,"research_pdf_test.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG,100,it) }
            }
        } } finally { file.delete() }
    }
}
