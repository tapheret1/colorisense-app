package com.colorisense.app
import android.content.Context
import android.graphics.*
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import com.colorisense.app.presentation.dashboard.CalibrationStudioViewModel
import com.colorisense.app.data.local.*
import com.colorisense.app.data.local.dao.CalibrationDao
import com.colorisense.app.data.local.entity.CalibrationEntity
import com.colorisense.app.core.model.*
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.flowOf
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.*
class SaveConsistencyTest {
 @get:Rule val compose=createAndroidComposeRule<ComponentActivity>()
 @Test fun editingMetadataDuringSaveDoesNotLabelUnsavedContentAsSaved() {
  val release=CompletableDeferred<Unit>();var written:CalibrationEntity?=null
  val ctx=ApplicationProvider.getApplicationContext<Context>()
  val dao=object:CalibrationDao {
   override fun getAllCalibrations()=flowOf(emptyList<CalibrationEntity>())
   override suspend fun getCalibrationById(id:Long):CalibrationEntity?=null
   override suspend fun insertCalibration(calibration:CalibrationEntity):Long{written=calibration;release.await();return 1L}
   override suspend fun deleteCalibration(calibration:CalibrationEntity){}
  }
  val model=CalibrationStudioViewModel(dao)
  val image=Bitmap.createBitmap(60,40,Bitmap.Config.ARGB_8888).apply{eraseColor(Color.rgb(100,150,180))}
  try {
   compose.runOnIdle{model.processImageAndRois(image,listOf(SwabRoi(1,PointF(15f,20f),width=10f,height=10f,concentration=1.0),SwabRoi(2,PointF(40f,20f),width=10f,height=10f,concentration=2.0)))}
   compose.waitUntil(10000){model.uiState.value.roisWithStats.size==2}
   compose.runOnIdle{model.setMetadata(ExperimentMetadata(operator="Original operator"));model.saveCalibrationToDatabase("Saved snapshot",ctx)}
   compose.waitUntil(10000){written!=null}
   compose.runOnIdle{model.setMetadata(model.uiState.value.metadata.copy(operator="Edited operator"));release.complete(Unit)}
   compose.waitUntil(10000){!model.uiState.value.isSaving}
   assertEquals("Original operator",CalibrationSnapshotStore.decode(written!!.snapshotJson!!).metadata.operator)
   assertEquals("Edited operator",model.uiState.value.metadata.operator)
   assertNull("Unsaved edited content falsely labelled saved",model.uiState.value.savedTitle)
  }finally{release.complete(Unit);written?.imageFileName?.let{CalibrationSnapshotStore.imageFile(ctx,it).delete()}}
 }
}
