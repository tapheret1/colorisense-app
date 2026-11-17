package com.colorisense.app

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PointF
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import com.colorisense.app.presentation.home.HomeScreen
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.*
import androidx.compose.ui.test.*
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.test.core.app.ApplicationProvider
import android.content.Context
import java.io.File
import com.colorisense.app.presentation.ui.theme.ColoriSenseTheme
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.activity.ComponentActivity
import android.view.WindowManager
import org.junit.Before
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.colorisense.app.core.model.SwabRoi
import com.colorisense.app.data.local.dao.CalibrationDao
import com.colorisense.app.data.local.entity.CalibrationEntity
import com.colorisense.app.presentation.dashboard.CalibrationStudioScreen
import com.colorisense.app.presentation.dashboard.CalibrationStudioViewModel
import kotlinx.coroutines.flow.flowOf
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CalibrationScreenRegressionTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @Before fun keepScreenAwake() {
        compose.activity.runOnUiThread {
            compose.activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }


    @Test fun researchRangeMetadataPersistAndRestoreWithoutChangingSamples() {
        val records=mutableListOf<CalibrationEntity>()
        val dao=object:CalibrationDao {
            override fun getAllCalibrations()=flowOf(records.toList())
            override suspend fun getCalibrationById(id:Long)=records.firstOrNull()
            override suspend fun insertCalibration(calibration:CalibrationEntity):Long {records.add(calibration);return 1L}
            override suspend fun deleteCalibration(calibration:CalibrationEntity){}
        }
        val model=CalibrationStudioViewModel(dao)
        compose.setContent { ColoriSenseTheme { CalibrationStudioScreen(model) } }
        val bitmap=Bitmap.createBitmap(240,60,Bitmap.Config.ARGB_8888)
        for(y in 0 until 60)for(x in 0 until 240)bitmap.setPixel(x,y,Color.rgb(80+x/3,150,180))
        val rois=(0..4).map{SwabRoi(it,PointF(20f+it*45,30f),width=18f,height=18f,concentration=it.toDouble(),isBlank=it==0)}
        compose.runOnIdle{model.processImageAndRois(bitmap,rois)}
        compose.waitUntil(10000){!model.uiState.value.isLoading && model.uiState.value.roisWithStats.size==5}
        val original=model.uiState.value.roisWithStats
        compose.runOnIdle{
            assertTrue(model.setFitRange(1.0,3.0));assertFalse(model.setFitRange(3.0,1.0))
            assertEquals(3,model.uiState.value.regressionResult!!.points.size)
            model.setMetadata(com.colorisense.app.data.local.ExperimentMetadata("Lecturer","Copper","L01","Daylight"))
        }
        compose.onNodeWithText("Thiết lập").performScrollTo().performClick()
        compose.onNodeWithText("Thông tin thí nghiệm").assertExists()
        compose.onNodeWithText("Mẫu chưa biết").performScrollTo().performClick()
        compose.onNodeWithText("Đo mẫu chưa biết").assertExists()
        val ctx=ApplicationProvider.getApplicationContext<Context>()
        compose.runOnIdle{model.saveCalibrationToDatabase("Research upgrade",ctx)}
        compose.waitUntil(10000){records.isNotEmpty() && !model.uiState.value.isSaving}
        assertEquals("Copper",records.single().targetAnalyte)
        compose.runOnIdle{model.loadSavedCalibration(1,ctx)}
        compose.waitUntil(10000){!model.uiState.value.isLoading}
        assertEquals(1.0,model.uiState.value.fitMin!!,0.0)
        assertEquals(original,model.uiState.value.roisWithStats)
        assertEquals("Lecturer",model.uiState.value.metadata.operator)
        val archive=model.exportArchive(ctx)
        val uri=androidx.core.content.FileProvider.getUriForFile(ctx,"${ctx.packageName}.provider",archive)
        compose.runOnIdle{model.importArchive(ctx,uri){}}
        compose.waitUntil(10000){!model.uiState.value.isLoading}
        assertEquals(1,records.size)
        assertEquals(original,model.uiState.value.roisWithStats)
        assertEquals("Lecturer",model.uiState.value.metadata.operator)
        assertEquals(1.0,model.uiState.value.fitMin!!,0.0)
        archive.delete()
        val previous=records.single()
        val restored=com.colorisense.app.data.local.CalibrationSnapshotStore.decode(previous.snapshotJson!!)
        records[0]=previous.copy(snapshotJson=com.colorisense.app.data.local.CalibrationSnapshotStore.encode(restored.copy(regressions=restored.regressions.filter{it.feature!=com.colorisense.app.core.model.ColorFeature.RATIO_GB}.map{it.copy(methodVersion=1)})))
        compose.runOnIdle{model.loadSavedCalibration(1,ctx)}
        compose.waitUntil(10000){!model.uiState.value.isLoading}
        compose.runOnIdle{
            model.setFeature(com.colorisense.app.core.model.ColorFeature.RATIO_GB)
            assertFalse(model.setFitRange(1.0,3.0))
        }
        compose.onNodeWithText("Thiết lập").performScrollTo().performClick()
        File(ctx.cacheDir,"upgrade14_setup.png").outputStream().use {compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG,100,it)}

        com.colorisense.app.data.local.CalibrationSnapshotStore.imageFile(ctx,records.single().imageFileName!!).delete()
    }

    @Test fun independentChecksPersistWithEvidenceAndLockedCriteria() {
        val rows=mutableListOf<CalibrationEntity>()
        val dao=object:CalibrationDao {
            override fun getAllCalibrations()=flowOf(rows.toList())
            override suspend fun getCalibrationById(id:Long)=rows.firstOrNull()
            override suspend fun insertCalibration(calibration:CalibrationEntity):Long{rows.add(calibration);return 1L}
            override suspend fun deleteCalibration(calibration:CalibrationEntity){}
        }
        val ctx=ApplicationProvider.getApplicationContext<Context>()
        val model=CalibrationStudioViewModel(dao)
        compose.setContent{ColoriSenseTheme{CalibrationStudioScreen(model)}}
        val image=Bitmap.createBitmap(240,60,Bitmap.Config.ARGB_8888)
        for(y in 0 until 60)for(x in 0 until 240)image.setPixel(x,y,Color.rgb(80+x/3,150,180))
        val rois=(0..4).map{SwabRoi(it,PointF(20f+it*45,30f),width=18f,height=18f,concentration=it.toDouble(),isBlank=it==0)}
        compose.runOnIdle{model.processImageAndRois(image,rois)}
        compose.waitUntil(10000){model.uiState.value.roisWithStats.size==5}
        compose.runOnIdle{model.setMetadata(model.uiState.value.metadata.copy(operator="Test operator"));model.setFeature(com.colorisense.app.core.model.ColorFeature.RAW_R);assertTrue(model.setValidationCriteria(5.0,5.0))}
        val checkImage=Bitmap.createBitmap(80,60,Bitmap.Config.ARGB_8888).apply{eraseColor(Color.rgb(120,150,180))}
        val roi=SwabRoi(0,PointF(40f,30f),width=18f,height=18f,isBlank=false)
        val stats=com.colorisense.app.core.algorithm.ColorimetryEngine.extractRoiStatistics(checkImage,roi)
        var feedback:String?=null
        compose.runOnIdle{model.addIndependentCheck(checkImage,roi,stats,2.0,"QC-A",true,ctx){feedback=it}}
        compose.waitUntil(10000){feedback!=null}
        assertEquals(1,model.uiState.value.validation.checks.size)
        val evidenceName=model.uiState.value.validation.checks.single().imageFileName
        assertTrue(com.colorisense.app.data.local.CalibrationSnapshotStore.imageFile(ctx,evidenceName).exists())
        compose.runOnIdle{assertFalse(model.setValidationCriteria(10.0,10.0));feedback=null;model.addIndependentCheck(checkImage,roi,stats,2.0,"Renamed",true,ctx){feedback=it}}
        compose.waitUntil(10000){feedback!=null};assertEquals(1,model.uiState.value.validation.checks.size)
        compose.onNodeWithText("Kiểm tra độc lập").performScrollTo().performClick()
        compose.onNodeWithText("Kiểm tra bằng mẫu độc lập").assertExists()
        File(ctx.cacheDir,"validation_review_ui.png").outputStream().use{compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG,100,it)}
        compose.runOnIdle{model.saveCalibrationToDatabase("Independent checks fixture",ctx)}
        compose.waitUntil(10000){rows.isNotEmpty() && !model.uiState.value.isSaving}
        compose.runOnIdle{model.loadSavedCalibration(1,ctx)}
        compose.waitUntil(10000){!model.uiState.value.isLoading}
        assertEquals(1,model.uiState.value.validation.checks.size)
        assertEquals(evidenceName,model.uiState.value.validation.checks.single().imageFileName)
        com.colorisense.app.data.local.CalibrationSnapshotStore.imageFile(ctx,evidenceName).delete()
        com.colorisense.app.data.local.CalibrationSnapshotStore.imageFile(ctx,rows.single().imageFileName!!).delete()
    }

    @Test fun invalidAnalysisAndMissingRecordShowRecoverableError() {
        val dao = object : CalibrationDao {
            override fun getAllCalibrations() = flowOf(emptyList<CalibrationEntity>())
            override suspend fun getCalibrationById(id: Long): CalibrationEntity? = null
            override suspend fun insertCalibration(calibration: CalibrationEntity) = 1L
            override suspend fun deleteCalibration(calibration: CalibrationEntity) {}
        }
        val model=CalibrationStudioViewModel(dao)
        compose.setContent { ColoriSenseTheme { CalibrationStudioScreen(model) } }
        val bitmap=Bitmap.createBitmap(30,30,Bitmap.Config.ARGB_8888)
        compose.runOnIdle { model.processImageAndRois(bitmap,listOf(SwabRoi(0,PointF(15f,15f),concentration=Double.NaN))) }
        compose.waitUntil(5000) { model.uiState.value.errorMessage != null }
        compose.onNodeWithText("Thông số vùng mẫu hoặc nồng độ không hợp lệ.").assertIsDisplayed()
        assertTrue(model.uiState.value.roisWithStats.isEmpty())
        compose.runOnIdle { model.loadSavedCalibration(-1,ApplicationProvider.getApplicationContext<Context>()) }
        compose.waitUntil(5000) { model.uiState.value.errorMessage == "Không tìm thấy bản lưu." }
        compose.onNodeWithText("Không tìm thấy bản lưu.").assertIsDisplayed()
    }

    @Test fun rejectedImageCanBeReviewedAndSavedWithoutFakeNumbers() {
        var saved:CalibrationEntity?=null
        val dao=object:CalibrationDao {
            override fun getAllCalibrations()=flowOf(emptyList<CalibrationEntity>())
            override suspend fun getCalibrationById(id:Long)=saved
            override suspend fun insertCalibration(calibration:CalibrationEntity):Long { saved=calibration;return 1L }
            override suspend fun deleteCalibration(calibration:CalibrationEntity) {}
        }
        val model=CalibrationStudioViewModel(dao)
        compose.setContent { ColoriSenseTheme { CalibrationStudioScreen(model) } }
        val image=Bitmap.createBitmap(80,60,Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
        compose.runOnIdle { model.processImageAndRois(image,listOf(SwabRoi(0,PointF(20f,30f),concentration=1.0),SwabRoi(1,PointF(60f,30f),concentration=2.0))) }
        compose.waitUntil(10000) { !model.uiState.value.isLoading && model.uiState.value.roisWithStats.size==2 }
        for(tab in listOf("RGB & màu mẫu","Tín hiệu quy đổi","So sánh chỉ số","Số liệu","Ảnh & ROI","Kiểm tra dữ liệu")) {
            compose.onNodeWithText(tab).performScrollTo().performClick();compose.waitForIdle()
        }
        val context=ApplicationProvider.getApplicationContext<Context>()
        compose.runOnIdle { model.setMetadata(model.uiState.value.metadata.copy(operator="Test operator"));model.saveCalibrationToDatabase("Invalid data retained",context) }
        compose.waitUntil(10000) { saved!=null && !model.uiState.value.isSaving }
        assertNull(saved!!.slope);assertNull(saved!!.lod)
        assertFalse(saved!!.snapshotJson!!.contains("NaN"))
        com.colorisense.app.data.local.CalibrationSnapshotStore.imageFile(context,saved!!.imageFileName!!).delete()
    }

    @Test fun emptyScreenThenAnalysisDisplaysResultsWithoutCrashing() {
        val dao = object : CalibrationDao {
            override fun getAllCalibrations() = flowOf(emptyList<CalibrationEntity>())
            override suspend fun getCalibrationById(id: Long): CalibrationEntity? = null
            override suspend fun insertCalibration(calibration: CalibrationEntity) = 1L
            override suspend fun deleteCalibration(calibration: CalibrationEntity) {}
        }
        val model = CalibrationStudioViewModel(dao)
        compose.setContent { ColoriSenseTheme { CalibrationStudioScreen(model) } }
        compose.onNodeWithText("Chưa có dữ liệu mẫu").assertIsDisplayed()
        val bitmap = Bitmap.createBitmap(100, 60, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(120, 170, 190))
        }
        val rois = listOf(
            SwabRoi(0, PointF(20f, 30f), concentration = 1.0),
            SwabRoi(1, PointF(70f, 30f), concentration = 2.0)
        )
        compose.runOnIdle { model.processImageAndRois(bitmap, rois) }
        compose.waitUntil(10000) { !model.uiState.value.isLoading && model.uiState.value.roisWithStats.size == 2 }
        compose.onNodeWithText("Đường chuẩn").assertIsDisplayed()
        val context = ApplicationProvider.getApplicationContext<Context>()
        File(context.cacheDir,"research_results_test.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG,100,it)
        }
        for (tab in listOf("Tín hiệu quy đổi", "RGB & màu mẫu", "So sánh chỉ số", "Kiểm tra dữ liệu")) {
            compose.onNodeWithText(tab).performScrollTo().performClick()
            compose.waitForIdle()
        }
        compose.onNodeWithText("Kiểm tra trước khi báo cáo").assertIsDisplayed()
        File(context.cacheDir,"research_quality_test.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG,100,it)
        }
        compose.onNodeWithText("Ảnh & ROI").performScrollTo().performClick()
        compose.onNodeWithText("Ảnh gốc & vùng đo màu").assertIsDisplayed()
        compose.onNodeWithText("Số liệu").performScrollTo().performClick()
        compose.onNodeWithText("Số liệu từng vùng mẫu").assertExists()
    }
    @Test fun saveButtonThenHomeReopensFullAnalysis() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val records = MutableStateFlow(emptyList<CalibrationEntity>())
        val dao = object : CalibrationDao {
            override fun getAllCalibrations() = records
            override suspend fun getCalibrationById(id: Long) = records.value.firstOrNull { it.id == id }
            override suspend fun insertCalibration(calibration: CalibrationEntity): Long {
                records.value = listOf(calibration.copy(id=1)); return 1L
            }
            override suspend fun deleteCalibration(calibration: CalibrationEntity) {}
        }
        val model = mutableStateOf(CalibrationStudioViewModel(dao))
        val home = mutableStateOf(false)
        compose.setContent { ColoriSenseTheme {
            if (home.value) HomeScreen(dao, {}, onOpenCalibration = { id ->
                model.value = CalibrationStudioViewModel(dao)
                model.value.loadSavedCalibration(id, context)
                home.value = false
            }) else CalibrationStudioScreen(model.value, onNavigateToHome = { home.value = true })
        } }
        val bitmap=Bitmap.createBitmap(100,60,Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(100,150,190)) }
        compose.runOnIdle { model.value.processImageAndRois(bitmap,listOf(
            SwabRoi(0,PointF(20f,30f),concentration=1.0),SwabRoi(1,PointF(70f,30f),concentration=2.0))) }
        compose.waitUntil(10000) { model.value.uiState.value.roisWithStats.size==2 }
        compose.onNodeWithContentDescription("Lưu thí nghiệm").performClick()
        compose.onNodeWithText("Tên thí nghiệm").performTextInput("Full UI run")
        compose.onNodeWithText("Lưu").assertIsNotEnabled()
        compose.onNodeWithText("Người đo (bắt buộc)").performTextInput("UI test operator")
        compose.onNodeWithText("Lưu",useUnmergedTree=true).performClick()
        compose.waitUntil(10000) { records.value.isNotEmpty() && !model.value.uiState.value.isSaving }
        val record=records.value.single()
        assertNotNull(record.snapshotJson); assertNotNull(record.imageFileName)
        compose.onNodeWithContentDescription("Về trang chủ").performClick()
        compose.onNodeWithText("Full UI run").performScrollTo().performClick()
        compose.waitUntil(10000) { model.value.uiState.value.sourceBitmap != null && !model.value.uiState.value.isLoading }
        assertEquals(2,model.value.uiState.value.roisWithStats.size)
        compose.onNodeWithText("Ảnh & ROI").performScrollTo().performClick()
        compose.onNodeWithText("Ảnh gốc & vùng đo màu").assertIsDisplayed()
        File(context.filesDir,"calibration_images/${record.imageFileName}").delete()
    }

}
