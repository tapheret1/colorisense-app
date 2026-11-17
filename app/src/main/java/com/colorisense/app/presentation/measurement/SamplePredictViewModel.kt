package com.colorisense.app.presentation.measurement

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.colorisense.app.core.algorithm.ColorimetryEngine
import com.colorisense.app.core.model.ColorFeature
import com.colorisense.app.core.model.PixelStatistics
import com.colorisense.app.core.model.SwabRoi
import com.colorisense.app.data.local.dao.CalibrationDao
import com.colorisense.app.data.local.entity.CalibrationEntity
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject

data class PredictionUiState(
    val selectedModel: CalibrationEntity? = null,
    val measuredStats: PixelStatistics? = null,
    val predictedConcentration: Double? = null,
    val safetyStatus: SafetyStatus = SafetyStatus.UNKNOWN
)

enum class SafetyStatus {
    UNKNOWN, SAFE, WARNING, DANGER
}

@HiltViewModel
class SamplePredictViewModel @Inject constructor(
    private val calibrationDao: CalibrationDao
) : ViewModel() {

    private val _uiState = MutableStateFlow(PredictionUiState())
    val uiState: StateFlow<PredictionUiState> = _uiState.asStateFlow()

    val savedCalibrations = calibrationDao.getAllCalibrations().map{rows->rows.filter{it.deletedAt==null}}

    fun selectModel(model: CalibrationEntity) {
        _uiState.value = _uiState.value.copy(selectedModel = model)
    }

    fun analyzeSample(bitmap: Bitmap, roi: SwabRoi) {
        viewModelScope.launch {
            val stats = ColorimetryEngine.extractRoiStatistics(bitmap, roi)
            val model = _uiState.value.selectedModel

            var pred: Double? = null
            var status = SafetyStatus.UNKNOWN

            if (model?.snapshotJson != null) {
                val snapshot = runCatching { com.colorisense.app.data.local.CalibrationSnapshotStore.decode(model.snapshotJson) }.getOrNull()
                if(snapshot!=null) pred=com.colorisense.app.core.algorithm.UnknownSampleAnalysis.predict(snapshot,stats).concentration
            }
            // No unsupported food-safety classification; this is an analytical estimate only.
            _uiState.value = _uiState.value.copy(
                measuredStats = stats,
                predictedConcentration = pred,
                safetyStatus = status
            )
        }
    }
}
