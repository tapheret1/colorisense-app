package com.colorisense.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PointF
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import com.colorisense.app.core.algorithm.ColorimetryEngine
import com.colorisense.app.core.model.*
import com.colorisense.app.data.local.*
import com.colorisense.app.data.local.dao.CalibrationDao
import com.colorisense.app.data.local.entity.CalibrationEntity
import com.colorisense.app.presentation.dashboard.*
import com.colorisense.app.presentation.home.HomeScreen
import com.colorisense.app.presentation.picker.RoiPickerScreen
import com.colorisense.app.presentation.ui.theme.ColoriSenseTheme
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class ButtonSweepTest {
 @get:Rule val compose=createAndroidComposeRule<ComponentActivity>()
 private val rows=MutableStateFlow(emptyList<CalibrationEntity>())
 private val dao=object:CalibrationDao {
  override fun getAllCalibrations()=rows
  override suspend fun getCalibrationById(id:Long)=rows.value.firstOrNull{it.id==id}
  override suspend fun insertCalibration(calibration:CalibrationEntity):Long {val id=if(calibration.id==0L)1L else calibration.id;rows.value=rows.value.filter{it.id!=id}+calibration.copy(id=id);return id}
  override suspend fun deleteCalibration(calibration:CalibrationEntity){fail("No permanent deletion")}
 }
 private fun ready():CalibrationStudioViewModel {
  val model=CalibrationStudioViewModel(dao)
  val image=Bitmap.createBitmap(240,80,Bitmap.Config.ARGB_8888)
  for(y in 0 until 80)for(x in 0 until 240)image.setPixel(x,y,Color.rgb(80+x/3,140+x/8,170+x/10))
  val rois=(0..4).map{SwabRoi(it,PointF(20f+45*it,40f),width=20f,height=20f,concentration=it.toDouble(),isBlank=it==0)}
  compose.setContent{ColoriSenseTheme{CalibrationStudioScreen(model)}}
  compose.runOnIdle{model.processImageAndRois(image,rois)}
  compose.waitUntil(10000){model.uiState.value.roisWithStats.size==5}
  return model
 }
 @Test fun homeButtonsDispatchAndSearchFilters() {
  var started=0;var imported=0;var opened=0
  rows.value=listOf(CalibrationEntity(id=1,title="Button fixture",featureName="RAW_R",slope=1.0,intercept=0.0,rSquared=.9,lod=null,loq=null,snapshotJson="{}",imageFileName="fixture.png"))
  compose.setContent{ColoriSenseTheme{HomeScreen(dao,{started++},{opened++},{imported++})}}
  compose.onNodeWithText("Bắt đầu phân tích").performClick();assertEquals(1,started)
  compose.onNodeWithText("Nhập hồ sơ từ ZIP").performClick();assertEquals(1,imported)
  compose.onNodeWithText("Tìm theo tên hồ sơ hoặc chỉ số").performScrollTo().performTextInput("absent")
  compose.onNodeWithText("Không tìm thấy hồ sơ phù hợp.").assertExists()
  compose.onNodeWithText("Tìm theo tên hồ sơ hoặc chỉ số").performTextClearance()
  compose.onNodeWithText("Button fixture").performScrollTo().performClick();assertEquals(1,opened)
 }
 @Test fun featureChoicesModesAndEveryTabRespond() {
  val model=ready()
  for(feature in ColorFeature.values()) {
   val current=model.uiState.value.selectedFeature.displayName
   compose.onNodeWithText(current).performScrollTo().performClick()
   compose.onAllNodesWithText(feature.displayName).onLast().performScrollTo().performClick()
   compose.runOnIdle{assertEquals(feature,model.uiState.value.selectedFeature)}
  }
  compose.onNodeWithText("Đa thức bậc 2").performScrollTo().performClick()
  compose.onNodeWithText("Đa thức bậc 2 chỉ dùng xem trước đồ thị. Lưu hồ sơ, xuất báo cáo và tính nồng độ mẫu vẫn dùng đường chuẩn tuyến tính OLS.").assertExists()
  compose.onNodeWithText("Tuyến tính · OLS").performScrollTo().performClick()
  for(tab in listOf("Tín hiệu quy đổi","RGB & màu mẫu","So sánh chỉ số","Số liệu","Ảnh & ROI","Kiểm tra dữ liệu","Thiết lập","Mẫu chưa biết","Kiểm tra độc lập","Đường chuẩn"))compose.onNodeWithText(tab).performScrollTo().performClick()
  compose.onNodeWithContentDescription("Chia sẻ kết quả").performClick()
  compose.onNodeWithText("Excel · Bảng số liệu").assertIsDisplayed()
  compose.onNodeWithText("ZIP · Ảnh & toàn bộ dữ liệu").assertIsDisplayed()
 }
 @Test fun pickerEditCancelDeleteAndRotateButtons() {
  val image=Bitmap.createBitmap(300,300,Bitmap.Config.ARGB_8888).apply{eraseColor(Color.rgb(120,160,180))}
  var result:List<SwabRoi>?=null
  compose.setContent{ColoriSenseTheme{RoiPickerScreen(image){result=it}}}
  compose.onNodeWithTag("roi_canvas").performTouchInput{click(center)}
  compose.onNodeWithText("Xác nhận").performClick()
  compose.onNodeWithText("+5°").performScrollTo().performClick()
  compose.onNodeWithText("−5°").performScrollTo().performClick()
  compose.onNodeWithText("Nồng độ").performClick();compose.onNodeWithText("Hủy").performClick()
  compose.onNodeWithContentDescription("Xóa vùng đang chọn").performClick()
  compose.onNodeWithText("Phân tích").assertIsNotEnabled()
  compose.onNodeWithTag("roi_canvas").performTouchInput{click(center)}
  compose.onNodeWithText("Xác nhận").performClick()
  compose.onNodeWithText("Phân tích").performClick()
  assertEquals(1,result!!.size);assertEquals(0f,result!!.single().rotationDegrees,0f)
 }
 @Test fun validationResetCancelAndConfirmOnlyAffectFixture() {
  val model=ready();val ctx=ApplicationProvider.getApplicationContext<Context>()
  compose.runOnIdle{model.setFeature(ColorFeature.RAW_R);assertTrue(model.setValidationCriteria(5.0,5.0))}
  val image=Bitmap.createBitmap(80,60,Bitmap.Config.ARGB_8888).apply{eraseColor(Color.rgb(120,150,180))}
  val roi=SwabRoi(0,PointF(40f,30f),width=18f,height=18f,isBlank=false)
  val stats=ColorimetryEngine.extractRoiStatistics(image,roi);var done=false
  compose.runOnIdle{model.addIndependentCheck(image,roi,stats,2.0,"Button QC",true,ctx){done=true}}
  compose.waitUntil(10000){done};assertEquals(1,model.uiState.value.validation.checks.size)
  val evidence=model.uiState.value.validation.checks.single().imageFileName
  try {
   compose.onNodeWithText("Kiểm tra độc lập").performScrollTo().performClick()
   compose.onNodeWithText("Lưu tiêu chí kiểm tra").performScrollTo().assertIsNotEnabled()
   compose.onNodeWithText("Bắt đầu đợt kiểm tra mới").performScrollTo().performClick()
   compose.onNodeWithText("Hủy").performClick();assertEquals(1,model.uiState.value.validation.checks.size)
   compose.onNodeWithText("Bắt đầu đợt kiểm tra mới").performScrollTo().performClick()
   compose.onNodeWithText("Đặt lại phiên kiểm tra").performClick()
   compose.runOnIdle{assertTrue(model.uiState.value.validation.checks.isEmpty())}
   compose.onNodeWithText("Lưu tiêu chí kiểm tra").performScrollTo().assertIsEnabled()
  }finally{CalibrationSnapshotStore.imageFile(ctx,evidence).delete()}
 }
}
