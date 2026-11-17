package com.colorisense.app
import android.content.Context
import android.graphics.*
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import androidx.room.Room
import com.colorisense.app.core.model.*
import com.colorisense.app.core.export.SixPanelFigure
import com.colorisense.app.data.local.*
import com.colorisense.app.presentation.dashboard.CalibrationStudioViewModel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import org.junit.Test
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.*
class FullDemoSaveTest {
 @Test fun analyzeSaveAndReopenSyntheticExperiment() {
  val inst=InstrumentationRegistry.getInstrumentation()
  assumeTrue(InstrumentationRegistry.getArguments().getString("runFullDemo")=="true")
  val ctx=ApplicationProvider.getApplicationContext<Context>()
  val expected=InstrumentationRegistry.getArguments().getString("expectedEpochMs")!!.toLong()
  assertTrue("Device wall clock differs from host UTC",kotlin.math.abs(System.currentTimeMillis()-expected)<120000)
  val db=Room.databaseBuilder(ctx,AppDatabase::class.java,"colorisense_db").addMigrations(AppDatabase.MIGRATION_1_2,AppDatabase.MIGRATION_2_3,AppDatabase.MIGRATION_3_4).build()
  val title="Mô phỏng · Kiểm tra lưu đầy đủ · 17-11-2026"
  fun waitUntil(check:()->Boolean){val limit=android.os.SystemClock.elapsedRealtime()+15000;while(!check() && android.os.SystemClock.elapsedRealtime()<limit)Thread.sleep(30);assertTrue("Timed out",check())}
  try {
   assertFalse(runBlocking{db.calibrationDao().getAllCalibrations().first()}.any{it.title==title})
   val image=inst.context.assets.open("full_demo.png").use{BitmapFactory.decodeStream(it)}
   assertEquals(1920,image.width);assertEquals(819,image.height)
   val concentrations=listOf(0.0,0.0,0.0,20.0,40.0,60.0,80.0,100.0,120.0)
   val centres=listOf(150f,352f,556f,756f,958f,1160f,1362f,1564f,1766f)
   val rois=centres.mapIndexed{i,x->SwabRoi(i,PointF(x,414f),width=120f,height=120f,shape=RoiShape.ELLIPSE,sampleType=SampleType.MANUAL,concentration=concentrations[i],isBlank=i<3,label=if(i<3) "Blank B${i+1}" else "${concentrations[i]} µM")}
   val metadata=ExperimentMetadata("Codex · kiểm thử theo yêu cầu", "Màu cyan mô phỏng bằng AI", "DEMO-20261117-VN", "Ảnh AI tạo ngày 17/11/2026, không phải ảnh thí nghiệm thật. Nồng độ gán để thử phần mềm: B1/B2/B3=0; 20,40,60,80,100,120 µM. 3 vùng blank không phải mẫu lặp thực nghiệm. Dải fit 20–100 µM; 120 µM giữ làm điểm ngoài dải. Không dùng R²/LOD/LOQ để kết luận hiệu năng hóa học.")
   val model=CalibrationStudioViewModel(db.calibrationDao())
   inst.runOnMainSync{model.processImageAndRois(image,rois)}
   waitUntil{!model.uiState.value.isLoading && model.uiState.value.roisWithStats.size==9}
   inst.runOnMainSync{model.setFeature(ColorFeature.RAW_R);assertTrue(model.setFitRange(20.0,100.0));model.setMetadata(metadata)}
   val before=model.uiState.value
   assertTrue(before.roisWithStats.all{it.second.isUsable});assertEquals(5,before.regressionResult!!.points.size)
   var saved=false
   inst.runOnMainSync{model.saveCalibrationToDatabase(title,ctx){saved=it}}
   waitUntil{saved && !model.uiState.value.isSaving}
   val record=runBlocking{db.calibrationDao().getAllCalibrations().first().first{it.title==title}}
   assertTrue(kotlin.math.abs(record.createdAt-expected)<120000)
   val restored=CalibrationStudioViewModel(db.calibrationDao())
   inst.runOnMainSync{restored.loadSavedCalibration(record.id,ctx)}
   waitUntil{!restored.uiState.value.isLoading && restored.uiState.value.savedTitle==title}
   val state=restored.uiState.value
   assertEquals(metadata,state.metadata);assertEquals(before.roisWithStats,state.roisWithStats);assertEquals(before.allRegressions,state.allRegressions)
   assertEquals(20.0,state.fitMin!!,0.0);assertEquals(100.0,state.fitMax!!,0.0)
   assertEquals(image.width,state.sourceBitmap!!.width);assertEquals(image.getPixel(756,414),state.sourceBitmap!!.getPixel(756,414))
   restored.exportArchive(ctx).copyTo(File(ctx.cacheDir,"full_demo_saved.zip"),overwrite=true)
   val figure=SixPanelFigure.render(state);File(ctx.cacheDir,"full_demo_figure.png").outputStream().use{figure.compress(Bitmap.CompressFormat.PNG,100,it)};figure.recycle()
   val vn=SimpleDateFormat("dd/MM/yyyy HH:mm:ss",Locale.US).apply{timeZone=TimeZone.getTimeZone("Asia/Ho_Chi_Minh")}
   File(ctx.cacheDir,"full_demo_verification.json").writeText(JSONObject().apply{
    put("title",title);put("id",record.id);put("createdAtEpochMs",record.createdAt);put("timeVietnam",vn.format(Date(record.createdAt)));put("timezone",TimeZone.getDefault().id);put("hostDifferenceMs",record.createdAt-expected);put("samples",state.roisWithStats.size);put("fitPoints",state.regressionResult!!.points.size);put("R_squared",state.regressionResult!!.rSquared);put("reopenedExact",true)
   }.toString(2))
  }finally{db.close()}
 }
}
