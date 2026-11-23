package com.colorisense.app
import android.content.Context
import android.graphics.*
import androidx.test.core.app.ApplicationProvider
import com.colorisense.app.core.algorithm.*
import com.colorisense.app.core.export.*
import com.colorisense.app.core.model.*
import com.colorisense.app.data.local.*
import com.colorisense.app.presentation.dashboard.*
import org.junit.Assert.*
import org.junit.Test
import java.io.*
import java.util.zip.*

class ResearchUpgradeTest {
 private val context=ApplicationProvider.getApplicationContext<Context>()
 private fun stats(r:Double)=PixelStatistics(r,1.0,180.0,1.0,190.0,1.0,50,50,0.0)
 private fun snapshot():CalibrationSnapshot {
  val samples=(1..4).map { SwabRoi(it,PointF(20f,20f),width=15f,height=15f,concentration=it.toDouble()) to stats(100.0+20*it) }
  val reg=RegressionEngine.computeRegression(samples,ColorFeature.RAW_R,true)
  return CalibrationSnapshot(samples,listOf(reg),ColorFeature.RAW_R,true,ExperimentMetadata("Lab operator","Analyte","Lot A","Fixed lighting"),1.0,4.0)
 }
 @Test fun archiveRoundTripPreservesMetadataRangePixelsAndCoefficients() {
  val snap=snapshot();val image=Bitmap.createBitmap(50,60,Bitmap.Config.ARGB_8888).apply{eraseColor(Color.rgb(120,180,190))}
  val zip=CalibrationArchiveExporter.export(context,image,snap,"Round trip")
  try{val restored=zip.inputStream().use{CalibrationArchiveImporter.read(it)}
   assertEquals(snap,restored.snapshot);assertEquals(image.getPixel(10,10),restored.image.getPixel(10,10))
   assertEquals(1.0,restored.snapshot.fitMin!!,0.0)
  }finally{zip.delete()}
 }
 @Test fun missingImageOrUnsupportedSchemaIsRejected() {
  fun zip(json:String):ByteArray {val b=ByteArrayOutputStream();ZipOutputStream(b).use{z->z.putNextEntry(ZipEntry("analysis.json"));z.write(json.toByteArray());z.closeEntry()};return b.toByteArray()}
  try{CalibrationArchiveImporter.read(ByteArrayInputStream(zip(CalibrationSnapshotStore.encode(snapshot()))));fail("Missing image accepted")}catch(e:IllegalArgumentException){}
  try{CalibrationSnapshotStore.decode(CalibrationSnapshotStore.encode(snapshot()).replace("\"version\":4","\"version\":99"));fail("Unknown schema accepted")}catch(e:IllegalArgumentException){}
 }
 @Test fun oldSnapshotsDecodeWithoutInventedMetadataOrRanges() {
  val j=org.json.JSONObject(CalibrationSnapshotStore.encode(snapshot()));j.put("version",2);j.remove("metadata");j.remove("fitMin");j.remove("fitMax")
  val restored=CalibrationSnapshotStore.decode(j.toString());assertEquals(ExperimentMetadata(),restored.metadata);assertNull(restored.fitMin);assertNull(restored.fitMax)
  assertEquals(snapshot().regressions,restored.regressions)
 }
 @Test fun unknownSampleUsesSelectedFitAndBlocksExtrapolationAndLegacy() {
  val snap=snapshot();val result=UnknownSampleAnalysis.estimateForCheck(snap,stats(150.0));assertEquals(2.5,result.concentration!!,1e-10)
  assertNull(UnknownSampleAnalysis.estimateForCheck(snap,stats(230.0)).concentration)
  assertNull(UnknownSampleAnalysis.estimateForCheck(snap.copy(regressions=snap.regressions.map{it.copy(methodVersion=1)}),stats(150.0)).concentration)
  assertNull(UnknownSampleAnalysis.estimateForCheck(snap,stats(150.0).copy(validPixelCount=2)).concentration)
 }
 @Test fun greenBlueFeatureUsesRatioOfMeans() {assertEquals(180.0/190,stats(120.0).getFeatureValue(ColorFeature.RATIO_GB),1e-12)}
 @Test fun sixPanelExportsAllSixFeaturesAndOriginalWellImages() {
  val assets=androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().context.assets
  for(test in 1..2){
   val image=assets.open("well_test$test.png").use{BitmapFactory.decodeStream(it)}
   val rois=org.json.JSONObject(assets.open("well_test$test.json").bufferedReader().readText()).getJSONArray("rois")
   val conc=if(test==1)listOf(0.0,50.0,100.0,200.0,400.0,600.0,800.0,1000.0,2000.0,5000.0) else listOf(0.0,10.0,20.0,40.0,60.0,80.0,100.0,200.0,500.0,1000.0)
   val samples=(0 until rois.length()).map{i->val r=rois.getJSONObject(i);val roi=SwabRoi(i,PointF(r.getDouble("cx").toFloat(),r.getDouble("cy").toFloat()),width=r.getDouble("w").toFloat(),height=r.getDouble("h").toFloat(),concentration=conc[i],isBlank=i==0,shape=RoiShape.ELLIPSE);roi to ColorimetryEngine.extractRoiStatistics(image,roi)}
   val low=if(test==1)50.0 else 80.0;val high=if(test==1)400.0 else 500.0
   val selected=samples.filter{it.first.isBlank || it.first.concentration in low..high}
   val fits=ColorFeature.values().map{RegressionEngine.computeRegression(selected,it,true)}
   val state=CalibrationUiState(sourceBitmap=image,roisWithStats=samples,allRegressions=fits,regressionResult=fits.first{it.feature==ColorFeature.RAW_R},selectedFeature=ColorFeature.RAW_R,fitMin=low,fitMax=high,savedTitle="Well-plate test $test")
   val rendered=SixPanelFigure.render(state);assertEquals(2400,rendered.width);assertEquals(1900,rendered.height)
   File(context.cacheDir,"upgrade14_figure$test.png").outputStream().use{assertTrue(rendered.compress(Bitmap.CompressFormat.PNG,100,it))};rendered.recycle()
  }
 }
}
