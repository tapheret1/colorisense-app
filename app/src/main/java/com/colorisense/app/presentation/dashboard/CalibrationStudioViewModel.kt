package com.colorisense.app.presentation.dashboard

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import android.content.Context
import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.colorisense.app.core.algorithm.ColorimetryEngine
import com.colorisense.app.core.algorithm.RegressionEngine
import com.colorisense.app.core.export.ExcelExporter
import com.colorisense.app.core.export.CalibrationArchiveExporter
import com.colorisense.app.core.export.PdfReportGenerator
import com.colorisense.app.core.model.*
import com.colorisense.app.data.local.dao.CalibrationDao
import com.colorisense.app.data.local.CalibrationSnapshot
import com.colorisense.app.data.local.CalibrationSnapshotStore
import kotlinx.coroutines.withContext
import com.colorisense.app.data.local.entity.CalibrationEntity
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

data class CalibrationUiState(
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val sourceBitmap: Bitmap? = null,
    val savedTitle: String? = null,
    val errorMessage: String? = null,
    val roisWithStats: List<Pair<SwabRoi, PixelStatistics>> = emptyList(),
    val selectedFeature: ColorFeature = ColorFeature.R_NORM,
    val regressionResult: RegressionResult? = null,
    val allRegressions: List<RegressionResult> = emptyList(),
    val excludeBlankInFit: Boolean = true,
    val metadata: com.colorisense.app.data.local.ExperimentMetadata = com.colorisense.app.data.local.ExperimentMetadata(),
    val validation: com.colorisense.app.data.local.ValidationStudy = com.colorisense.app.data.local.ValidationStudy(),
    val fitMin: Double? = null,
    val fitMax: Double? = null,
    val exportedFile: File? = null
)

@HiltViewModel
class CalibrationStudioViewModel @Inject constructor(
    private val calibrationDao: CalibrationDao
) : ViewModel() {

    var capturedImage: Bitmap? by mutableStateOf(null)

    private val _uiState = MutableStateFlow(CalibrationUiState())
    val uiState: StateFlow<CalibrationUiState> = _uiState.asStateFlow()

    private var saveBusy = false
    private fun snapshotOf(state:CalibrationUiState)=CalibrationSnapshot(state.roisWithStats,state.allRegressions,state.selectedFeature,state.excludeBlankInFit,state.metadata,state.fitMin,state.fitMax,state.validation)

    private var analysisJob: kotlinx.coroutines.Job? = null

    fun processImageAndRois(bitmap: Bitmap, rois: List<SwabRoi>) {
        analysisJob?.cancel()
        val previous = _uiState.value
        _uiState.value = CalibrationUiState(isLoading = true, isSaving=saveBusy, selectedFeature = previous.selectedFeature,
            excludeBlankInFit = previous.excludeBlankInFit)
        analysisJob = viewModelScope.launch {
            try {
                require(rois.isNotEmpty()) { "Chưa chọn vùng mẫu." }
                require(rois.all { it.concentration.isFinite() && it.concentration >= 0 && it.width.isFinite() && it.height.isFinite() && it.width > 0 && it.height > 0 && it.center.x.isFinite() && it.center.y.isFinite() && it.rotationDegrees.isFinite() }) { "Thông số vùng mẫu hoặc nồng độ không hợp lệ." }
                val result = withContext(Dispatchers.Default) {
                    val stats = rois.map { roi -> Pair(roi, ColorimetryEngine.extractRoiStatistics(bitmap, roi)) }
                    val regs = ColorFeature.values().map { RegressionEngine.computeRegression(stats,it,previous.excludeBlankInFit) }
                    stats to regs
                }
                _uiState.value = CalibrationUiState(sourceBitmap = bitmap, isSaving=saveBusy, selectedFeature = previous.selectedFeature,
                    excludeBlankInFit = previous.excludeBlankInFit, roisWithStats = result.first,
                    allRegressions = result.second, regressionResult = result.second.firstOrNull { it.feature == previous.selectedFeature })
            } catch (error: kotlinx.coroutines.CancellationException) { throw error }
            catch (error: Exception) {
                _uiState.value = CalibrationUiState(errorMessage = error.localizedMessage ?: "Không phân tích được ảnh. Hãy kiểm tra vùng mẫu.")
            } catch (error: OutOfMemoryError) {
                _uiState.value = CalibrationUiState(errorMessage = "Không đủ bộ nhớ để phân tích. Hãy giảm kích thước ảnh hoặc vùng mẫu.")
            }
        }
    }

    fun setMetadata(value: com.colorisense.app.data.local.ExperimentMetadata) { _uiState.value = _uiState.value.copy(metadata=value,savedTitle=null) }

    fun setFitRange(low: Double?, high: Double?): Boolean {
        val state=_uiState.value
        if(state.allRegressions.any { it.methodVersion==1 }) return false
        if(low!=null && (!low.isFinite() || low<0) || high!=null && (!high.isFinite() || high<0) || low!=null && high!=null && low>high) return false
        val chosen=state.roisWithStats.filter { (r,_) -> r.isBlank || r.concentration==0.0 || ((low==null || r.concentration>=low) && (high==null || r.concentration<=high)) }
        if(chosen.count { !it.first.isBlank && it.first.concentration>0 }<2) return false
        val regs=ColorFeature.values().map { RegressionEngine.computeRegression(chosen,it,state.excludeBlankInFit) }
        _uiState.value=state.copy(fitMin=low,fitMax=high,allRegressions=regs,regressionResult=regs.firstOrNull{it.feature==state.selectedFeature},savedTitle=null)
        return true
    }

    fun importArchive(context: Context, uri: android.net.Uri, completed: (Boolean)->Unit) {
        analysisJob?.cancel()
        _uiState.value=CalibrationUiState(isLoading=true,isSaving=saveBusy)
        analysisJob=viewModelScope.launch {
            try {
                val imported=withContext(Dispatchers.IO) { com.colorisense.app.core.export.CalibrationArchiveImporter.read(context,uri) }
                val d=imported.snapshot
                _uiState.value=CalibrationUiState(sourceBitmap=imported.image,isSaving=saveBusy,roisWithStats=d.samples,allRegressions=d.regressions,selectedFeature=d.selectedFeature,regressionResult=d.regressions.firstOrNull{it.feature==d.selectedFeature},excludeBlankInFit=d.excludeBlank,metadata=d.metadata,fitMin=d.fitMin,fitMax=d.fitMax,validation=d.validation)
                completed(true)
            } catch(e:kotlinx.coroutines.CancellationException){throw e}
            catch(e:Exception){_uiState.value=CalibrationUiState(errorMessage="Không nhập được ZIP: ${e.localizedMessage}");completed(false)}
            catch(e:OutOfMemoryError){_uiState.value=CalibrationUiState(errorMessage="Ảnh trong ZIP vượt bộ nhớ khả dụng.");completed(false)}
        }
    }

    fun startNewValidationStudy() {val state=_uiState.value;_uiState.value=state.copy(validation=com.colorisense.app.data.local.ValidationStudy(),savedTitle=null)}
    fun setValidationCriteria(bias:Double,rsd:Double):Boolean {
        if(!bias.isFinite() || bias<=0 || !rsd.isFinite() || rsd<=0)return false
        val state=_uiState.value
        if(state.validation.checks.isNotEmpty())return false
        _uiState.value=state.copy(validation=state.validation.copy(criteria=com.colorisense.app.data.local.ValidationCriteria(bias,rsd)),savedTitle=null)
        return true
    }
    fun addIndependentCheck(image:Bitmap,roi:SwabRoi,stats:PixelStatistics,expected:Double,label:String,independent:Boolean,context:Context,completed:(String)->Unit) {
        val state=_uiState.value
        val snapshot=CalibrationSnapshot(state.roisWithStats,state.allRegressions,state.selectedFeature,state.excludeBlankInFit,state.metadata,state.fitMin,state.fitMax,state.validation)
        if(!expected.isFinite() || expected<=0 || label.isBlank() || !independent){completed("Nhập nồng độ dương, mã mẫu và xác nhận mẫu chuẩn bị độc lập.");return}
        if(state.validation.criteria.maxBiasPercent==null || state.validation.criteria.maxRsdPercent==null){completed("Đặt tiêu chí trong tab Kiểm tra độc lập trước khi đo mẫu kiểm tra.");return}
        val fit=state.regressionResult
        if(fit==null || fit.points.isEmpty() || expected !in fit.points.minOf{it.first}..fit.points.maxOf{it.first}){completed("Nồng độ kiểm tra phải nằm trong dải chuẩn.");return}
        val exploratory=com.colorisense.app.core.algorithm.UnknownSampleAnalysis.estimateForCheck(snapshot,stats,allowOutsideForCheck=true)
        val predicted=exploratory.concentration
        if(predicted==null || exploratory.response==null){completed(exploratory.status);return}
        if(state.validation.checks.size>=300){completed("Đã đạt giới hạn 300 phép kiểm tra.");return}
        viewModelScope.launch {
            try{
                val fingerprint=com.colorisense.app.core.diagnostics.ValidationReview.fingerprint(snapshot)
                val saved=withContext(Dispatchers.IO){
                    if(state.sourceBitmap!=null && image.sameAs(state.sourceBitmap) && state.roisWithStats.any{(cal,_) ->
                        val dx=cal.center.x-roi.center.x;val dy=cal.center.y-roi.center.y
                        kotlin.math.sqrt(dx*dx+dy*dy)<(maxOf(cal.width,cal.height)+maxOf(roi.width,roi.height))/2
                    })error("ROI kiểm tra trùng hoặc chồng lên mẫu đã dùng lập đường chuẩn.")
                    val sampleJson=CalibrationSnapshotStore.encode(CalibrationSnapshot(listOf(roi to stats),emptyList(),state.selectedFeature,true))
                    val digest=java.security.MessageDigest.getInstance("SHA-256")
                    val sink=object:java.io.OutputStream(){override fun write(b:Int){digest.update(b.toByte())};override fun write(b:ByteArray,off:Int,len:Int){digest.update(b,off,len)}}
                    check(image.compress(Bitmap.CompressFormat.PNG,100,sink));digest.update("${roi.center.x},${roi.center.y},${roi.width},${roi.height},${roi.rotationDegrees},${roi.shape}".toByteArray(Charsets.UTF_8))
                    val evidenceKey=digest.digest().joinToString(""){"%02x".format(it)}
                    if(state.validation.checks.any{it.evidenceKey==evidenceKey && it.fingerprint==fingerprint})error("Ảnh và ROI này đã được ghi nhận; không tính lại làm mẫu lặp mới.")
                    val file=CalibrationSnapshotStore.saveImage(context.applicationContext,image)
                    com.colorisense.app.data.local.CheckRecord(label.trim(),expected,predicted,exploratory.response,fingerprint,evidenceKey,file,sampleJson,true)
                }
                val current=_uiState.value
                val currentSnapshot=CalibrationSnapshot(current.roisWithStats,current.allRegressions,current.selectedFeature,current.excludeBlankInFit,current.metadata,current.fitMin,current.fitMax,current.validation)
                if(com.colorisense.app.core.diagnostics.ValidationReview.fingerprint(currentSnapshot)!=fingerprint || current.validation.checks.any{it.evidenceKey==saved.evidenceKey && it.fingerprint==fingerprint}){
                    CalibrationSnapshotStore.imageFile(context,saved.imageFileName).delete();completed("Đường chuẩn đã thay đổi hoặc phép đo đã được ghi nhận; hãy đo lại.")
                }else{
                    _uiState.value=current.copy(validation=current.validation.copy(checks=current.validation.checks+saved),savedTitle=null)
                    completed("Đã ghi nhận mẫu kiểm tra. Nhấn Lưu hồ sơ để giữ lâu dài.")
                }
            }catch(e:kotlinx.coroutines.CancellationException){throw e}
            catch(e:Exception){completed("Không ghi nhận được: ${e.localizedMessage}")}
        }
    }

    fun setFeature(feature: ColorFeature) {
        _uiState.value = _uiState.value.copy(
            selectedFeature = feature,
            regressionResult = _uiState.value.allRegressions.firstOrNull { it.feature == feature }
        )
    }

    fun saveCalibrationToDatabase(name: String, context: Context, onSaved: (Boolean) -> Unit = {}) {
        val snapshot = _uiState.value
        if (saveBusy || snapshot.isSaving) { onSaved(false);return }
        if(snapshot.metadata.operator.isBlank()) {
            _uiState.value=snapshot.copy(errorMessage="Nhập tên người đo trước khi lưu hồ sơ.")
            onSaved(false);return
        }
        val reg = snapshot.regressionResult
        val bitmap = snapshot.sourceBitmap
        if (reg == null || bitmap == null || snapshot.roisWithStats.isEmpty() || name.isBlank()) {
            _uiState.value = snapshot.copy(errorMessage = "Chưa có ảnh và dữ liệu để lưu.")
            onSaved(false)
            return
        }
        val appContext = context.applicationContext
        saveBusy=true
        _uiState.value = snapshot.copy(isSaving = true, errorMessage = null)
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val json = CalibrationSnapshotStore.encode(CalibrationSnapshot(snapshot.roisWithStats,
                        snapshot.allRegressions, snapshot.selectedFeature, snapshot.excludeBlankInFit,snapshot.metadata,snapshot.fitMin,snapshot.fitMax,snapshot.validation))
                    val imageName = CalibrationSnapshotStore.saveImage(appContext, bitmap)
                    try {
                        calibrationDao.insertCalibration(CalibrationEntity(
                            title = name.trim(), targetAnalyte = snapshot.metadata.analyte, featureName = reg.feature.name, slope = reg.slope.takeIf { it.isFinite() },
                            intercept = reg.intercept.takeIf { it.isFinite() }, rSquared = reg.rSquared.takeIf { it.isFinite() }, lod = reg.lod, loq = reg.loq,
                            snapshotJson = json, imageFileName = imageName))
                    } catch (error: Exception) {
                        CalibrationSnapshotStore.imageFile(appContext, imageName).delete()
                        throw error
                    }
                }
                val current=_uiState.value
                val unchanged=current.sourceBitmap===bitmap && snapshotOf(current)==snapshotOf(snapshot)
                _uiState.value = current.copy(isSaving = false, savedTitle = if(unchanged)name.trim() else current.savedTitle)
                onSaved(true)
            } catch (error: Exception) {
                _uiState.value = _uiState.value.copy(isSaving = false, errorMessage = error.localizedMessage ?: "Không lưu được dữ liệu.")
                onSaved(false)
            } finally {saveBusy=false}
        }
    }

    fun loadSavedCalibration(id: Long, context: Context) {
        val appContext = context.applicationContext
        analysisJob?.cancel()
        _uiState.value = CalibrationUiState(isLoading = true,isSaving=saveBusy)
        analysisJob = viewModelScope.launch {
            try {
                val restored = withContext(Dispatchers.IO) {
                    val model = calibrationDao.getCalibrationById(id) ?: error("Không tìm thấy bản lưu.")
                    require(model.deletedAt==null){"Hồ sơ đã xóa; hãy khôi phục từ danh sách đã xóa."}
                    val data = CalibrationSnapshotStore.decode(model.snapshotJson ?: error("Bản lưu cũ chỉ có hệ số, chưa có dữ liệu mẫu."))
                    val bitmap = CalibrationSnapshotStore.loadImage(appContext, model.imageFileName ?: error("Bản lưu chưa có ảnh."))
                    CalibrationUiState(sourceBitmap = bitmap, savedTitle = model.title,
                        roisWithStats = data.samples, selectedFeature = data.selectedFeature,
                        regressionResult = data.regressions.firstOrNull { it.feature == data.selectedFeature },
                        allRegressions = data.regressions, excludeBlankInFit = data.excludeBlank,metadata=data.metadata,fitMin=data.fitMin,fitMax=data.fitMax,validation=data.validation)
                }
                _uiState.value = restored.copy(isSaving=saveBusy)
            } catch (error: kotlinx.coroutines.CancellationException) { throw error }
            catch (error: Exception) {
                _uiState.value = CalibrationUiState(errorMessage = error.localizedMessage ?: "Không mở được bản lưu.")
            }
        }
    }

    fun exportExcel(context: Context): File {
        val state=_uiState.value
        val file = ExcelExporter.exportToExcel(
            context = context,
            roisWithStats = state.roisWithStats,
            regressionResults = state.allRegressions,
            metadata = state.metadata, fitMin = state.fitMin, fitMax = state.fitMax, validation = state.validation
        )
        _uiState.value = _uiState.value.copy(exportedFile = file)
        return file
    }

    fun exportArchive(context: Context): File {
        val state = _uiState.value
        return CalibrationArchiveExporter.export(context,
            state.sourceBitmap ?: error("Chưa có ảnh để xuất."),
            CalibrationSnapshot(state.roisWithStats, state.allRegressions, state.selectedFeature, state.excludeBlankInFit,state.metadata,state.fitMin,state.fitMax,state.validation),
            state.savedTitle ?: "Phiên phân tích")
    }

    fun exportPdf(context: Context, title: String): File? {
        val state=_uiState.value
        val reg=state.regressionResult ?: return null
        return PdfReportGenerator.generateReport(context,title,reg,state.metadata,
            com.colorisense.app.core.diagnostics.ValidationReview.quantitativeBlock(snapshotOf(state)) ?: "Meets entered criteria; laboratory review required")
    }
}
