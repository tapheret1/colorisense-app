package com.colorisense.app
import android.graphics.BitmapFactory
import android.graphics.PointF
import androidx.test.platform.app.InstrumentationRegistry
import com.colorisense.app.core.algorithm.ColorimetryEngine
import com.colorisense.app.core.algorithm.RegressionEngine
import com.colorisense.app.core.model.*
import org.json.JSONObject
import org.json.JSONArray
import org.junit.Test
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import java.io.File
class WellPlateComparisonTest {
 @Test fun compareTwoPlates() {
  val inst=InstrumentationRegistry.getInstrumentation()
  assumeTrue(InstrumentationRegistry.getArguments().getString("runWellFixture")=="true")
  for (test in 1..2) {
   val image=inst.context.assets.open("well_test$test.png").use{BitmapFactory.decodeStream(it)}
   val rois=JSONObject(inst.context.assets.open("well_test$test.json").bufferedReader().readText()).getJSONArray("rois")
   val concentrations=if(test==1) listOf(0.0,50.0,100.0,200.0,400.0,600.0,800.0,1000.0,2000.0,5000.0) else listOf(0.0,10.0,20.0,40.0,60.0,80.0,100.0,200.0,500.0,1000.0)
   val samples=(1 until rois.length()).map {i ->
    val r=rois.getJSONObject(i)
    val roi=SwabRoi(i,PointF(r.getDouble("cx").toFloat(),r.getDouble("cy").toFloat()),width=r.getDouble("w").toFloat(),height=r.getDouble("h").toFloat(),shape=RoiShape.ELLIPSE,sampleType=SampleType.MANUAL,concentration=concentrations[i],isBlank=false)
    roi to ColorimetryEngine.extractRoiStatistics(image,roi)
   }
   assertTrue(samples.all{it.second.isUsable})
   val rows=JSONArray()
   for ((r,s) in samples) rows.put(JSONObject().put("concentration",r.concentration).put("R",s.meanR).put("G",s.meanG).put("B",s.meanB).put("pixels",s.validPixelCount))
   val fits=JSONArray()
   for (feature in listOf(ColorFeature.RAW_R,ColorFeature.RAW_G,ColorFeature.RAW_B,ColorFeature.RATIO_RG,ColorFeature.RATIO_RB)) {
    val low=if(test==1)50.0 else if(feature==ColorFeature.RAW_B)20.0 else 80.0
    val high=if(test==1)400.0 else if(feature==ColorFeature.RAW_B)200.0 else 500.0
    val fit=RegressionEngine.computeRegression(samples.filter{it.first.concentration!! in low..high},feature,true)
    assertTrue(fit.isValid)
    fits.put(JSONObject().put("feature",feature.name).put("slope",fit.slope).put("intercept",fit.intercept).put("r2",fit.rSquared))
   }
   File(inst.targetContext.cacheDir,"well_test$test.json").writeText(JSONObject().put("samples",rows).put("fits",fits).toString())
  }
 }
}
