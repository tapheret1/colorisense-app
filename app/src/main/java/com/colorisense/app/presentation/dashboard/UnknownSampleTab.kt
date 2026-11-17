package com.colorisense.app.presentation.dashboard
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.colorisense.app.core.algorithm.*
import com.colorisense.app.core.model.*
import com.colorisense.app.data.local.*
import com.colorisense.app.presentation.camera.ResearchImageLoader
import com.colorisense.app.presentation.picker.RoiPickerScreen
import kotlinx.coroutines.*
import org.json.JSONObject
import java.util.zip.ZipOutputStream
import java.util.zip.ZipEntry

@Composable
internal fun UnknownSampleTab(state:CalibrationUiState,model:CalibrationStudioViewModel) {
    val context=LocalContext.current;val scope=rememberCoroutineScope()
    var image by remember{mutableStateOf<Bitmap?>(null)}
    var selecting by remember{mutableStateOf(false)};var busy by remember{mutableStateOf(false)}
    var result by remember(state.regressionResult,state.metadata,state.validation){mutableStateOf<UnknownSampleAnalysis.Result?>(null)}
    var stats by remember{mutableStateOf<PixelStatistics?>(null)};var roi by remember{mutableStateOf<SwabRoi?>(null)}
    var expectedText by remember{mutableStateOf("")}
    var checkLabel by remember{mutableStateOf("")}
    var independent by remember{mutableStateOf(false)}
    var measuredAt by remember{mutableStateOf(0L)}
    var message by remember{mutableStateOf("")}
    val snapshot=CalibrationSnapshot(state.roisWithStats,state.allRegressions,state.selectedFeature,state.excludeBlankInFit,state.metadata,state.fitMin,state.fitMax,state.validation)
    val current by rememberUpdatedState(snapshot)
    val gallery=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()){uri->
        if(uri!=null)scope.launch(Dispatchers.Main.immediate){busy=true;result=null
            try{image=withContext(Dispatchers.IO){ResearchImageLoader.load(context,uri)};selecting=true}
            catch(e:Exception){message="Không mở được ảnh: ${e.localizedMessage}"}
            catch(e:OutOfMemoryError){message="Ảnh vượt bộ nhớ khả dụng"}finally{busy=false}
        }
    }
    val export=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")){uri->
        val r=result;val b=image;val sample=roi;val measured=stats;val calibration=current
        if(uri!=null && r!=null && b!=null && sample!=null && measured!=null)scope.launch(Dispatchers.Main.immediate){busy=true
            try{withContext(Dispatchers.IO){
                ZipOutputStream(requireNotNull(context.contentResolver.openOutputStream(uri))).use{zip->
                    zip.putNextEntry(ZipEntry("sample.png"));check(b.compress(Bitmap.CompressFormat.PNG,100,zip));zip.closeEntry()
                    fun text(name:String,s:String){zip.putNextEntry(ZipEntry(name));zip.write(s.toByteArray(Charsets.UTF_8));zip.closeEntry()}
                    text("calibration.json",CalibrationSnapshotStore.encode(calibration))
                    calibration.validation.checks.map{it.imageFileName}.distinct().forEach{name->
                        val evidence=CalibrationSnapshotStore.imageFile(context,name);require(evidence.exists()){"Thiếu ảnh kiểm tra độc lập"}
                        zip.putNextEntry(ZipEntry("check_images/$name"));evidence.inputStream().use{it.copyTo(zip)};zip.closeEntry()
                    }
                    text("validation_review.txt",com.colorisense.app.core.diagnostics.ValidationReview.evaluate(calibration).reasons.joinToString("\n"))
                    text("measurement.json",JSONObject().apply{
                        put("version",1);put("measuredAtEpochMs",measuredAt);put("exportedAtEpochMs",System.currentTimeMillis());put("feature",calibration.selectedFeature.name);put("unit","µM")
                        put("estimatedConcentration",r.concentration ?: JSONObject.NULL);put("response",r.response ?: JSONObject.NULL);put("status",r.status)
                        put("cx",sample.center.x.toDouble());put("cy",sample.center.y.toDouble());put("width",sample.width.toDouble());put("height",sample.height.toDouble());put("angle",sample.rotationDegrees.toDouble())
                        put("R",measured.meanR.takeIf{it.isFinite()} ?: JSONObject.NULL);put("G",measured.meanG.takeIf{it.isFinite()} ?: JSONObject.NULL);put("B",measured.meanB.takeIf{it.isFinite()} ?: JSONObject.NULL);put("validPixels",measured.validPixelCount);put("totalPixels",measured.totalPixelCount);put("SD_R_pixel",measured.stdR.takeIf{it.isFinite()} ?: JSONObject.NULL);put("SD_G_pixel",measured.stdG.takeIf{it.isFinite()} ?: JSONObject.NULL);put("SD_B_pixel",measured.stdB.takeIf{it.isFinite()} ?: JSONObject.NULL);put("samplingStatus",measured.samplingStatus);put("methodVersion",2);put("shape",sample.shape.name)
                    }.toString(2))
                    text("README.txt","Unknown-sample estimate, not a validated concentration or safety classification. Calibration references and image included. This measurement ZIP is not a calibration import ZIP.")
                }
            };message="Đã lưu ảnh mẫu, kết quả và đường chuẩn vào ZIP"}catch(e:Exception){message="Không xuất được: ${e.localizedMessage}"}finally{busy=false}
        }
    }
    if(selecting && image!=null) {
        Column(Modifier.fillMaxSize()){
            TextButton(onClick={selecting=false}){Text("Hủy chọn vùng mẫu")}
            Box(Modifier.weight(1f)){RoiPickerScreen(image!!,measurementMode=true){regions->
                val selected=regions.singleOrNull()
                if(selected!=null){selecting=false;busy=true;scope.launch(Dispatchers.Main.immediate){try{
                    val measured=withContext(Dispatchers.Default){ColorimetryEngine.extractRoiStatistics(image!!,selected)}
                    measuredAt=System.currentTimeMillis();roi=selected;stats=measured;result=if(current.validation.checks.any{!CalibrationSnapshotStore.imageFile(context,it.imageFileName).isFile})
                        UnknownSampleAnalysis.Result(null,null,"Thiếu ảnh bằng chứng kiểm tra độc lập; chưa báo cáo định lượng")
                    else UnknownSampleAnalysis.predict(current,measured)
                }finally{busy=false}}}
            }}
        }
    } else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
        Text("Đo mẫu chưa biết",style=MaterialTheme.typography.titleLarge)
        Text("Dùng đường chuẩn và chỉ số đang mở: ${state.selectedFeature.displayName}")
        Text("Chụp mẫu trong cùng điều kiện với chuẩn. Chỉ dùng khi đường chuẩn phù hợp; app không đánh giá an toàn thực phẩm. Tín hiệu log dùng mẫu trắng của đường chuẩn đang mở.")
        Button(shape=androidx.compose.foundation.shape.RoundedCornerShape(12.dp),enabled=!busy,onClick={gallery.launch("image/*")}){Text("Chọn ảnh mẫu chưa biết")}
        result?.let{r->
            Text(r.concentration?.let{"%.4g µM".format(it)} ?: "Không xác định",style=MaterialTheme.typography.headlineMedium)
            Text(r.status)
            HorizontalDivider()
            Text("Ghi nhận mẫu kiểm tra độc lập",style=MaterialTheme.typography.titleMedium)
            Text("Chỉ nhập nồng độ đã biết của mẫu chuẩn bị riêng; mẫu kiểm tra không được đưa vào hồi quy. Ước tính dùng trong bảng kiểm tra là số chẩn đoán, không phải kết quả định lượng đã duyệt.")
            OutlinedTextField(checkLabel,{checkLabel=it},label={Text("Mã mẫu kiểm tra")},modifier=Modifier.fillMaxWidth())
            OutlinedTextField(expectedText,{expectedText=it},label={Text("Nồng độ biết trước (µM)")},modifier=Modifier.fillMaxWidth())
            Row{Checkbox(independent,{independent=it});Text("Tôi xác nhận mẫu được chuẩn bị độc lập với mẫu lập đường chuẩn")}
            OutlinedButton(shape=androidx.compose.foundation.shape.RoundedCornerShape(12.dp),enabled=!busy && independent,onClick={
                val expected=expectedText.replace(',','.').toDoubleOrNull()
                if(expected==null || image==null || roi==null || stats==null)message="Kiểm tra ảnh, ROI và nồng độ."
                else {busy=true;model.addIndependentCheck(image!!,roi!!,stats!!,expected,checkLabel,independent,context){message=it;busy=false}}
            }){Text("Thêm vào bảng kiểm tra")}
            OutlinedButton(shape=androidx.compose.foundation.shape.RoundedCornerShape(12.dp),enabled=!busy,onClick={export.launch("ColoriSense_Measurement_${System.currentTimeMillis()}.zip")}){Text("Lưu phép đo (ZIP)")}
        }
        if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
        if(message.isNotBlank())Text(message)
    }
}
