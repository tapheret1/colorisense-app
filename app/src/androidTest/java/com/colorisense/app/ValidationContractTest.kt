package com.colorisense.app
import android.content.Context
import android.graphics.*
import androidx.test.core.app.ApplicationProvider
import com.colorisense.app.core.algorithm.*
import com.colorisense.app.core.diagnostics.*
import com.colorisense.app.core.export.*
import com.colorisense.app.core.model.*
import com.colorisense.app.data.local.*
import org.junit.Assert.*
import org.junit.Test

class ValidationContractTest {
 private fun stats(r:Double)=PixelStatistics(r,1.0,150.0,1.0,180.0,1.0,50,50,0.0)
 private fun base():CalibrationSnapshot {
  val samples=listOf(1.0,5.0,10.0).mapIndexed{i,c->SwabRoi(i,PointF(i*20f+10,20f),width=10f,height=10f,concentration=c) to stats(100+2*c)}
  val blanks=listOf(99.94,100.0,100.06).mapIndexed{i,r->SwabRoi(100+i,PointF(10f,10f),width=10f,height=10f,concentration=0.0,isBlank=true) to stats(r)}
  val all=samples+blanks
  val fit=RegressionEngine.computeRegression(all,ColorFeature.RAW_R,true)
  return CalibrationSnapshot(all,listOf(fit),ColorFeature.RAW_R,true)
 }
 private fun reviewed(base:CalibrationSnapshot=base()):CalibrationSnapshot {
  val key=ValidationReview.fingerprint(base)
  val rows=listOf(2.0,5.0,8.0).flatMap{expected->listOf(-.01,0.0,.01).mapIndexed{i,delta->
   CheckRecord("QC$expected-$i",expected,expected+delta,100+2*(expected+delta),key,"$expected-$i","evidence.png","{}",true,100L)
  }}
  return base.copy(validation=ValidationStudy(ValidationCriteria(5.0,5.0),rows))
 }
 @Test fun unvalidatedModelCannotReturnQuantifiedConcentration() {
  val b=base();assertEquals(5.0,UnknownSampleAnalysis.estimateForCheck(b,stats(110.0)).concentration!!,1e-12)
  assertNull(UnknownSampleAnalysis.predict(b,stats(110.0)).concentration)
 }
 @Test fun exactLimitsAndValidatedCheckDataPermitOnlyEligibleRange() {
  val b=reviewed();assertTrue(ValidationReview.evaluate(b).passed)
  assertEquals(5.0,UnknownSampleAnalysis.predict(b,stats(110.0)).concentration!!,1e-12)
  assertNull(UnknownSampleAnalysis.predict(b,stats(130.0)).concentration)
  assertNull(UnknownSampleAnalysis.predict(b,stats(103.0)).concentration) // 1.5 is inside fit but below independent check span 2..8
  assertNull(UnknownSampleAnalysis.predict(b,stats(119.0)).concentration) // 9.5 is inside fit but outside check span
  val highLoq=base().copy(regressions=base().regressions.map{it.copy(loq=3.0)})
  assertNull(UnknownSampleAnalysis.predict(reviewed(highLoq),stats(104.0)).concentration)
 }
 @Test fun missingLimitsLoqAboveRangeAndInvertedLimitsAreBlocked() {
  for(fit in listOf(base().regressions[0].copy(loq=null),base().regressions[0].copy(loq=20.0),base().regressions[0].copy(lod=2.0,loq=1.0))){
   val b=reviewed(base().copy(regressions=listOf(fit)));assertNotNull(ValidationReview.quantitativeBlock(b));assertNull(UnknownSampleAnalysis.predict(b,stats(110.0)).concentration)
  }
 }
 @Test fun checkPrecisionUsesReplicateConcentrationsNotPixelSd() {
  val b=reviewed();val key=ValidationReview.fingerprint(b)
  val rows=b.validation.checks.mapIndexed{i,r->if(i<3)r.copy(predicted=listOf(1.9,2.0,2.1)[i],response=100+2*listOf(1.9,2.0,2.1)[i],fingerprint=key)else r}
  val study=b.copy(validation=ValidationStudy(ValidationCriteria(10.0,10.0),rows))
  val review=ValidationReview.evaluate(study);assertTrue(review.passed)
  val first=review.levels.first();assertEquals(.1,first.sd!!,1e-12);assertEquals(5.0,first.rsd!!,1e-12);assertEquals(0.0,first.bias,1e-12)
 }
 @Test fun staleUnattestedRepeatedMissingAndFailingChecksCannotPass() {
  val b=reviewed()
  val changes=listOf(
   b.copy(metadata=ExperimentMetadata(operator="Changed")),
   b.copy(validation=b.validation.copy(checks=b.validation.checks.map{it.copy(independent=false)})),
   b.copy(validation=b.validation.copy(checks=b.validation.checks.map{it.copy(evidenceKey="same")})),
   b.copy(validation=b.validation.copy(checks=b.validation.checks.take(2))),
   b.copy(validation=b.validation.copy(checks=b.validation.checks.map{it.copy(predicted=it.predicted+3,response=it.response+6)})),
   b.copy(validation=b.validation.copy(criteria=ValidationCriteria()))
  )
  changes.forEach{assertFalse(ValidationReview.evaluate(it).passed);assertNull(UnknownSampleAnalysis.predict(it,stats(110.0)).concentration)}
 }
 @Test fun independentCheckArchiveContainsEvidenceAndRestoresStudy() {
  val ctx=ApplicationProvider.getApplicationContext<Context>()
  val evidence=Bitmap.createBitmap(80,40,Bitmap.Config.ARGB_8888).apply{eraseColor(Color.rgb(100,150,180))}
  val name=CalibrationSnapshotStore.saveImage(ctx,evidence)
  val b=reviewed();val study=b.copy(validation=b.validation.copy(checks=b.validation.checks.map{it.copy(imageFileName=name)}))
  val zip=CalibrationArchiveExporter.export(ctx,evidence,study,"QC test")
  var imported:CalibrationArchiveImporter.Imported?=null
  try{
   java.util.zip.ZipFile(zip).use{z->assertNotNull(z.getEntry("check_images/$name"));assertNotNull(z.getEntry("independent_checks.csv"));assertNotNull(z.getEntry("validation_review.txt"))}
   val uri=androidx.core.content.FileProvider.getUriForFile(ctx,"${ctx.packageName}.provider",zip)
   imported=CalibrationArchiveImporter.read(ctx,uri)
   assertTrue(ValidationReview.evaluate(imported.snapshot).passed)
   assertEquals(study.validation.criteria,imported.snapshot.validation.criteria)
   assertEquals(study.validation.checks.map{it.evidenceKey},imported.snapshot.validation.checks.map{it.evidenceKey})
   assertTrue(imported.snapshot.validation.checks.all{CalibrationSnapshotStore.imageFile(ctx,it.imageFileName).exists()})
  }finally{zip.delete();CalibrationSnapshotStore.imageFile(ctx,name).delete();imported?.snapshot?.validation?.checks?.map{it.imageFileName}?.distinct()?.forEach{CalibrationSnapshotStore.imageFile(ctx,it).delete()}}
 }
 @Test fun diagnosticFailedCheckCanBeRecordedWithoutReturningQuantification() {
  val b=base();assertNull(UnknownSampleAnalysis.predict(b,stats(130.0)).concentration)
  assertEquals(15.0,UnknownSampleAnalysis.estimateForCheck(b,stats(130.0),allowOutsideForCheck=true).concentration!!,1e-12)
  val r=reviewed();val failed=r.copy(validation=r.validation.copy(checks=r.validation.checks.map{it.copy(predicted=15.0,response=130.0)}))
  assertFalse(ValidationReview.evaluate(failed).passed)
 }
}
