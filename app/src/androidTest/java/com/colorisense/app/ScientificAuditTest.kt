package com.colorisense.app
import android.graphics.*
import com.colorisense.app.core.algorithm.*
import com.colorisense.app.core.diagnostics.*
import com.colorisense.app.core.model.*
import com.colorisense.app.data.local.*
import org.junit.Assert.*
import org.junit.Test
class ScientificAuditTest {
 private fun stats(r:Double)=PixelStatistics(r,1.0,150.0,1.0,180.0,1.0,50,50,0.0)
 private fun reviewed(fitTransform:(RegressionResult)->RegressionResult={it}):CalibrationSnapshot {
  val samples=listOf(1.0,5.0,10.0).mapIndexed{i,c->SwabRoi(i,PointF(i*20f+10,20f),width=10f,height=10f,concentration=c) to stats(100+2*c)}
  val blanks=listOf(99.94,100.0,100.06).mapIndexed{i,r->SwabRoi(100+i,PointF(10f,10f),width=10f,height=10f,concentration=0.0,isBlank=true) to stats(r)}
  val all=samples+blanks
  val fit=fitTransform(RegressionEngine.computeRegression(all,ColorFeature.RAW_R,true))
  val base=CalibrationSnapshot(all,listOf(fit),ColorFeature.RAW_R,true)
  val fingerprint=ValidationReview.fingerprint(base)
  val checks=listOf(2.0,5.0,8.0).flatMap{e->(1..3).map{i->CheckRecord("$e-$i",e,e,fit.slope*e+fit.intercept,fingerprint,"$e-$i","e.png","{}",true)}}
  return base.copy(validation=ValidationStudy(ValidationCriteria(5.0,5.0),checks))
 }
 @Test fun outsideOrNonfiniteRoiCannotBecomeValidEdgeMeasurement() {
  val b=Bitmap.createBitmap(40,30,Bitmap.Config.ARGB_8888).apply{eraseColor(Color.rgb(100,150,180))}
  for(roi in listOf(SwabRoi(0,PointF(-30f,15f),width=10f,height=10f),SwabRoi(0,PointF(Float.NaN,15f)),SwabRoi(0,PointF(15f,15f),width=-10f))){
   val s=ColorimetryEngine.extractRoiStatistics(b,roi);assertFalse("Invalid ROI became usable",s.isUsable);assertEquals(0,s.validPixelCount)
  }
 }
 @Test fun impossibleStatisticsAndUnknownStatusAreNotUsable() {
  val s=stats(100.0)
  listOf(s.copy(stdR=-1.0),s.copy(meanR=-1.0),s.copy(meanR=256.0),s.copy(validPixelCount=100,totalPixelCount=50),s.copy(glareRatio=1.5),s.copy(samplingStatus="CORRUPTED")).forEach{assertFalse("Impossible statistics accepted: $it",it.isUsable)}
  assertTrue(s.isUsable)
 }
 @Test fun qcPredictionsMustMatchRecordedResponseAndSelectedFit() {
  val b=reviewed();assertTrue(ValidationReview.evaluate(b).passed)
  val changed=b.copy(validation=b.validation.copy(checks=b.validation.checks.map{it.copy(response=it.response+1.0)}))
  assertFalse("Inconsistent QC accepted",ValidationReview.evaluate(changed).passed)
  assertNull(UnknownSampleAnalysis.predict(changed,stats(110.0)).concentration)
 }
 @Test fun numericalLimitsNeedMatchingSigmaAndBlankProvenance() {
  assertNull(ValidationReview.quantitativeBlock(reviewed()))
  for(b in listOf(reviewed{it.copy(loq=.4)},reviewed{it.copy(sigma=null)},reviewed{it.copy(blankCount=0)},reviewed{it.copy(sigmaSource="LEGACY")})){
   assertNotNull("Untraceable or inconsistent limits accepted",ValidationReview.quantitativeBlock(b))
  }
 }
 @Test fun storedFitMustMatchOriginalCalibrationResponses() {
  val b=reviewed()
  val changed=b.copy(samples=b.samples.map{(r,s)->r to if(r.concentration>0)s.copy(meanR=s.meanR+5) else s})
  val key=ValidationReview.fingerprint(changed)
  val withCurrentChecks=changed.copy(validation=changed.validation.copy(checks=changed.validation.checks.map{it.copy(fingerprint=key)}))
  assertNotNull("Stored fit inconsistent with original samples accepted",ValidationReview.quantitativeBlock(withCurrentChecks))
 }
}
