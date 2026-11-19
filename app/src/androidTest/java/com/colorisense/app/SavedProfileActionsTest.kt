package com.colorisense.app
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.colorisense.app.presentation.home.HomeScreen
import com.colorisense.app.presentation.ui.theme.ColoriSenseTheme
import com.colorisense.app.data.local.dao.CalibrationDao
import com.colorisense.app.data.local.entity.CalibrationEntity
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.*
class SavedProfileActionsTest {
 @get:Rule val compose=createAndroidComposeRule<ComponentActivity>()
 @Test fun operatorShownDeleteRequiresConfirmationUndoAndRestoreKeepData() {
  val original=CalibrationEntity(id=17,title="Profile Alpha",featureName="RAW_R",slope=2.0,intercept=1.0,rSquared=.99,lod=null,loq=null,createdAt=123L,snapshotJson="""{"metadata":{"operator":"Dr Nguyen"}}""",imageFileName="image.png")
  val flow=MutableStateFlow(listOf(original));var opened=0
  val dao=object:CalibrationDao {
   override fun getAllCalibrations()=flow
   override suspend fun getCalibrationById(id:Long)=flow.value.firstOrNull{it.id==id}
   override suspend fun insertCalibration(calibration:CalibrationEntity):Long{flow.value=flow.value.map{if(it.id==calibration.id)calibration else it};return calibration.id}
   override suspend fun deleteCalibration(calibration:CalibrationEntity){fail("Permanent delete must not be used")}
  }
  compose.setContent{ColoriSenseTheme{HomeScreen(dao,{},onOpenCalibration={opened++})}}
  compose.onNodeWithText("Người đo: Dr Nguyen").performScrollTo().assertExists()
  compose.onNodeWithText("Ảnh · Vùng mẫu · Số liệu · Biểu đồ").assertDoesNotExist()
  compose.onNodeWithContentDescription("Xóa hồ sơ Profile Alpha").performClick()
  compose.onNodeWithText("Hủy").performClick();assertEquals(original,flow.value.single())
  compose.onNodeWithContentDescription("Xóa hồ sơ Profile Alpha").performClick()
  compose.onNodeWithText("Xóa",useUnmergedTree=true).performClick()
  compose.waitUntil(5000){flow.value.single().deletedAt!=null};assertEquals(0,opened)
  compose.onNodeWithText("Hoàn tác").performClick()
  compose.waitUntil(5000){flow.value.single().deletedAt==null};assertEquals(original,flow.value.single())
  compose.onNodeWithContentDescription("Xóa hồ sơ Profile Alpha").performScrollTo().performClick()
  compose.onNodeWithText("Xóa",useUnmergedTree=true).performClick()
  compose.waitUntil(5000){flow.value.single().deletedAt!=null}
  compose.onNodeWithText("Hồ sơ đã xóa (1)").performScrollTo().performClick()
  compose.onNodeWithContentDescription("Khôi phục hồ sơ Profile Alpha").performClick()
  compose.waitUntil(5000){flow.value.single().deletedAt==null};assertEquals(original,flow.value.single())
 }
}
