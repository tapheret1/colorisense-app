package com.colorisense.app

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PointF
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.test.core.app.ApplicationProvider
import android.content.Context
import java.io.File
import com.colorisense.app.presentation.ui.theme.ColoriSenseTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.activity.ComponentActivity
import android.view.WindowManager
import org.junit.Before
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.colorisense.app.core.algorithm.ColorimetryEngine
import com.colorisense.app.core.model.*
import com.colorisense.app.data.local.dao.CalibrationDao
import com.colorisense.app.data.local.entity.CalibrationEntity
import com.colorisense.app.presentation.home.HomeScreen
import com.colorisense.app.presentation.picker.RoiPickerScreen
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PickerAndSavedCalibrationTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @Before fun keepScreenAwake() {
        compose.activity.runOnUiThread {
            compose.activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }


    @Test fun savedCalibrationOpensItsDetails() {
        val calibration = CalibrationEntity(id=1, title="Thiram test", featureName="RAW_R", slope=2.0,
            intercept=5.0, rSquared=.99, lod=1.0, loq=3.0)
        val dao = object : CalibrationDao {
            override fun getAllCalibrations() = flowOf(listOf(calibration))
            override suspend fun getCalibrationById(id: Long) = calibration
            override suspend fun insertCalibration(calibration: CalibrationEntity) = 1L
            override suspend fun deleteCalibration(calibration: CalibrationEntity) {}
        }
        compose.setContent { ColoriSenseTheme { HomeScreen(dao, {}) } }
        compose.onNodeWithText("Thiram test").performScrollTo().performClick()
        compose.onNodeWithText("R² = %.4f".format(.99)).assertExists()
        compose.onNodeWithText("Đóng").assertIsDisplayed()
        compose.onNodeWithText("Đóng").performClick()
        compose.onNodeWithText("Đóng").assertDoesNotExist()
        val context = ApplicationProvider.getApplicationContext<Context>()
        File(context.cacheDir,"research_home_test.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG,100,it)
        }
    }

    @Test fun manualEllipseSupportsResizeRotationAndConfirmation() {
        val bitmap=Bitmap.createBitmap(300,300,Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(100,160,180)) }
        var result: List<SwabRoi>? = null
        compose.setContent { MaterialTheme { RoiPickerScreen(bitmap) { result=it } } }
        compose.onNodeWithText("Phân tích").assertIsNotEnabled()
        compose.onNodeWithText("AI Tự ôm viền").assertDoesNotExist()
        compose.onNodeWithTag("roi_canvas").performTouchInput { click(center) }
        compose.onNodeWithText("Xác nhận").performClick()
        compose.onNodeWithTag("roi_Ngang").performSemanticsAction(SemanticsActions.SetProgress) { it(90f) }
        compose.onNodeWithTag("roi_Dọc").performSemanticsAction(SemanticsActions.SetProgress) { it(60f) }
        compose.onNodeWithTag("roi_Xoay").performSemanticsAction(SemanticsActions.SetProgress) { it(30f) }
        compose.onNodeWithText("Mở rộng").performClick()
        compose.onNodeWithText("Thu hẹp").performClick()
        val context = ApplicationProvider.getApplicationContext<Context>()
        File(context.cacheDir, "picker_test.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        compose.onNodeWithText("Phân tích").performClick()
        compose.runOnIdle {
            val roi=result!!.single()
            assertEquals(RoiShape.ELLIPSE,roi.shape)
            assertEquals(30f,roi.rotationDegrees,.01f)
            assertEquals(89.1f,roi.width,.1f)
            assertEquals(59.4f,roi.height,.1f)
        }
    }

    @Test fun pickerRestoresGeometryAfterUiRecreation() {
        val restoration=androidx.compose.ui.test.junit4.StateRestorationTester(compose)
        val bitmap=Bitmap.createBitmap(300,300,Bitmap.Config.ARGB_8888)
        var result:List<SwabRoi>?=null
        restoration.setContent { MaterialTheme { RoiPickerScreen(bitmap) { result=it } } }
        compose.onNodeWithTag("roi_canvas").performTouchInput { click(center) }
        compose.onNodeWithText("Xác nhận").performClick()
        compose.onNodeWithTag("roi_Ngang").performSemanticsAction(SemanticsActions.SetProgress) { it(90f) }
        compose.onNodeWithTag("roi_Xoay").performSemanticsAction(SemanticsActions.SetProgress) { it(45f) }
        restoration.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("Phân tích").performClick()
        assertEquals(1,result!!.size);assertEquals(90f,result!!.single().width,.01f)
        assertEquals(45f,result!!.single().rotationDegrees,.01f)
    }

    @Test fun cancellingNewRoiMustNotKeepAnInventedConcentration() {
        val bitmap=Bitmap.createBitmap(300,300,Bitmap.Config.ARGB_8888)
        compose.setContent { MaterialTheme { RoiPickerScreen(bitmap) {} } }
        compose.onNodeWithTag("roi_canvas").performTouchInput { click(center) }
        compose.onNodeWithText("Hủy").performClick()
        compose.onNodeWithText("Phân tích").assertIsNotEnabled()
        compose.onNodeWithText("Chọn vùng màu · 0 vùng").assertExists()
    }

    @Test fun newNonblankRoiRequiresExplicitConcentration() {
        val bitmap=Bitmap.createBitmap(300,300,Bitmap.Config.ARGB_8888)
        compose.setContent { MaterialTheme { RoiPickerScreen(bitmap) {} } }
        compose.onNodeWithTag("roi_canvas").performTouchInput { click(center) }
        compose.onNodeWithText("Xác nhận").performClick()
        compose.onNodeWithTag("roi_canvas").performTouchInput { click(androidx.compose.ui.geometry.Offset(center.x*.3f,center.y)) }
        compose.onNodeWithText("Xác nhận").assertIsNotEnabled()
        compose.onNodeWithText("Hủy").performClick()
        compose.onNodeWithText("Chọn vùng màu · 1 vùng").assertExists()
    }

    @Test fun unknownSamplePickerDoesNotAskForKnownConcentration() {
        val bitmap=Bitmap.createBitmap(300,300,Bitmap.Config.ARGB_8888)
        var result:List<SwabRoi>?=null
        compose.setContent { MaterialTheme { RoiPickerScreen(bitmap,measurementMode=true) {result=it} } }
        compose.onNodeWithTag("roi_canvas").performTouchInput {click(center)}
        compose.onNodeWithText("Xác nhận").assertDoesNotExist()
        compose.onNodeWithText("Nồng độ").assertDoesNotExist()
        compose.onNodeWithText("Phân tích").performClick()
        assertEquals(1,result!!.size);assertFalse(result!!.single().isBlank)
    }

    @Test fun rotationChangesActualSampledPixels() {
        val bitmap=Bitmap.createBitmap(80,80,Bitmap.Config.ARGB_8888)
        for (y in 0 until 80) for (x in 0 until 80) {
            bitmap.setPixel(x,y,Color.rgb(if (kotlin.math.abs(x-40)>8) 200 else 80,120,140))
        }
        val roi=SwabRoi(0,PointF(40f,40f),width=50f,height=16f)
        val horizontal=ColorimetryEngine.extractRoiStatistics(bitmap,roi)
        val vertical=ColorimetryEngine.extractRoiStatistics(bitmap,roi.copy(rotationDegrees=90f))
        assertTrue(horizontal.meanR>vertical.meanR+20)
        assertEquals(80.0,vertical.meanR,.01)
        val clipped=ColorimetryEngine.extractRoiStatistics(bitmap,roi.copy(center=PointF(1f,1f),rotationDegrees=45f))
        assertTrue(clipped.validPixelCount>0)
    }
}

