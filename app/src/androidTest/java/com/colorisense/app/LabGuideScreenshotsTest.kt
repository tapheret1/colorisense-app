package com.colorisense.app
import android.content.Context
import android.graphics.*
import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.colorisense.app.presentation.home.HomeScreen
import com.colorisense.app.presentation.dashboard.*
import com.colorisense.app.presentation.picker.RoiPickerScreen
import com.colorisense.app.presentation.ui.theme.ColoriSenseTheme
import com.colorisense.app.data.local.*
import com.colorisense.app.data.local.dao.CalibrationDao
import com.colorisense.app.data.local.entity.CalibrationEntity
import com.colorisense.app.core.model.*
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.Test
import org.junit.Assume.assumeTrue
import java.io.File
class LabGuideScreenshotsTest {
 @get:Rule val compose=createAndroidComposeRule<ComponentActivity>()
 @Test fun captureCurrentGuideScreensWithoutUserData() {
  assumeTrue(InstrumentationRegistry.getArguments().getString("captureGuide")=="true")
  val ctx=ApplicationProvider.getApplicationContext<Context>();val assets=InstrumentationRegistry.getInstrumentation().context.assets
  val image=assets.open("well_test1.png").use{BitmapFactory.decodeStream(it)}
  val flow=MutableStateFlow(emptyList<CalibrationEntity>())
  val dao=object:CalibrationDao {
   override fun getAllCalibrations()=flow
   override suspend fun getCalibrationById(id:Long)=flow.value.firstOrNull{it.id==id}
   override suspend fun insertCalibration(calibration:CalibrationEntity)=1L
   override suspend fun deleteCalibration(calibration:CalibrationEntity){}
  }
  val model=CalibrationStudioViewModel(dao);val screen=mutableStateOf("home")
  compose.setContent{ColoriSenseTheme{
   when(screen.value){"home"->HomeScreen(dao,{});"picker"->RoiPickerScreen(image){};else->CalibrationStudioScreen(model)}
  }}
  val c=listOf(0.0,50.0,100.0,200.0,400.0,600.0,800.0,1000.0,2000.0,5000.0)
  val raw=org.json.JSONObject(assets.open("well_test1.json").bufferedReader().use{it.readText()}).getJSONArray("rois")
  val rois=(0 until raw.length()).map{i->val r=raw.getJSONObject(i);SwabRoi(i,PointF(r.getDouble("cx").toFloat(),r.getDouble("cy").toFloat()),width=36f,height=36f,concentration=c[i],isBlank=i==0,shape=RoiShape.ELLIPSE,label=if(i==0)"Blank" else "${c[i]} µM")}
  compose.runOnIdle{model.processImageAndRois(image,rois)}
  compose.waitUntil(10000){model.uiState.value.roisWithStats.size==10}
  compose.runOnIdle{model.setFeature(ColorFeature.RAW_R);model.setFitRange(50.0,400.0);model.setMetadata(ExperimentMetadata("Phạm Tiến Phát","","Test 1",""))
   val st=model.uiState.value;val json=CalibrationSnapshotStore.encode(CalibrationSnapshot(st.roisWithStats,st.allRegressions,st.selectedFeature,true,st.metadata,st.fitMin,st.fitMax))
   flow.value=listOf(CalibrationEntity(id=999,title="Test 1",targetAnalyte="",featureName="RAW_R",slope=st.regressionResult!!.slope,intercept=st.regressionResult!!.intercept,rSquared=st.regressionResult!!.rSquared,lod=null,loq=null,snapshotJson=json,imageFileName="demo.png"))
  }
  fun capture(name:String){compose.waitForIdle();File(ctx.cacheDir,"guide_$name.png").outputStream().use{(if(name=="save")compose.onNode(isDialog()) else compose.onRoot()).captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG,100,it)}}
  capture("home")
  compose.runOnIdle{screen.value="picker"}
  compose.onNodeWithTag("roi_canvas").performTouchInput{click(androidx.compose.ui.geometry.Offset((center.x*2)*323f/1700f,center.y+(352f-235f)*(center.x*2)/1700f))}
  compose.onNodeWithText("Xác nhận").performClick();capture("picker")
  compose.runOnIdle{screen.value="results"}
  compose.onNodeWithText("Thiết lập").performScrollTo().performClick()
  compose.onNodeWithText("Áp dụng dải hồi quy").performScrollTo();capture("range")
  compose.onNodeWithText("Đường chuẩn").performScrollTo().performClick()
  capture("chart")
  compose.onNodeWithText("Kiểm tra độc lập").performScrollTo().performClick();capture("qc")
  compose.onNodeWithText("Mẫu chưa biết").performScrollTo().performClick();capture("unknown")
  compose.onNodeWithContentDescription("Lưu thí nghiệm").performClick()
  compose.onNodeWithText("Tên thí nghiệm").performTextInput("Test 1");capture("save")
 }
}
