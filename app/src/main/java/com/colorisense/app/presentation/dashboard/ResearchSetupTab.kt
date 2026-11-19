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
import com.colorisense.app.core.export.SixPanelFigure
import kotlinx.coroutines.*

@Composable
internal fun ResearchSetupTab(state: CalibrationUiState, model: CalibrationStudioViewModel) {
    val context=LocalContext.current;val scope=rememberCoroutineScope()
    var low by remember(state.fitMin){mutableStateOf(state.fitMin?.toString() ?: "")}
    var high by remember(state.fitMax){mutableStateOf(state.fitMax?.toString() ?: "")}
    var message by remember{mutableStateOf("")};var busy by remember{mutableStateOf(false)}
    val latest by rememberUpdatedState(state)
    val download=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")){uri->
        if(uri!=null)scope.launch(Dispatchers.Main.immediate){
            busy=true
            try{
                val snapshot=latest
                withContext(Dispatchers.IO){val b=SixPanelFigure.render(snapshot);try{requireNotNull(context.contentResolver.openOutputStream(uri)).use{check(b.compress(Bitmap.CompressFormat.PNG,100,it))}}finally{b.recycle()}}
                message="Đã lưu figure sáu ô"
            }catch(e:Exception){message="Không lưu được figure: ${e.localizedMessage}"}finally{busy=false}
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
        Text("Thông tin thí nghiệm",style=MaterialTheme.typography.titleLarge)
        OutlinedTextField(state.metadata.operator,{model.setMetadata(state.metadata.copy(operator=it))},label={Text("Người đo")},modifier=Modifier.fillMaxWidth())
        OutlinedTextField(state.metadata.analyte,{model.setMetadata(state.metadata.copy(analyte=it))},label={Text("Chất phân tích")},modifier=Modifier.fillMaxWidth())
        OutlinedTextField(state.metadata.batch,{model.setMetadata(state.metadata.copy(batch=it))},label={Text("Mã lô / thí nghiệm")},modifier=Modifier.fillMaxWidth())
        OutlinedTextField(state.metadata.conditions,{model.setMetadata(state.metadata.copy(conditions=it))},label={Text("Điều kiện chụp, thời gian phản ứng, ghi chú")},modifier=Modifier.fillMaxWidth())
        Text("Đơn vị nồng độ: µM. Quy đổi về µM trước khi nhập; thông tin và dải fit được lưu trong hồ sơ và ZIP.")
        HorizontalDivider()
        Text("Dải hồi quy chung cho các chỉ số",style=MaterialTheme.typography.titleMedium)
        Text("Giữ toàn bộ mẫu; điểm ngoài dải hiện màu xám. Mẫu trắng vẫn được giữ làm tham chiếu. Để trống hai ô để dùng toàn dải.")
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
            OutlinedTextField(low,{low=it},label={Text("Từ (µM)")},singleLine=true,modifier=Modifier.weight(1f))
            OutlinedTextField(high,{high=it},label={Text("Đến (µM)")},singleLine=true,modifier=Modifier.weight(1f))
        }
        Button(shape=androidx.compose.foundation.shape.RoundedCornerShape(12.dp),enabled=state.allRegressions.none { it.methodVersion==1 },onClick={
            val a=low.replace(',','.').toDoubleOrNull();val b=high.replace(',','.').toDoubleOrNull()
            message=if((low.isNotBlank() && a==null)||(high.isNotBlank() && b==null)||!model.setFitRange(a,b)) "Dải không hợp lệ; cần ít nhất hai mẫu chuẩn trong dải." else "Đã cập nhật dải. Kiểm tra số mức nồng độ và phần dư trước khi dùng."
        }){Text("Áp dụng dải hồi quy")}
        if(state.allRegressions.any { it.methodVersion==1 })Text("Hồ sơ phương pháp cũ được giữ nguyên; phân tích ảnh mới để đổi dải theo phương pháp hiện tại.")
        OutlinedButton(shape=androidx.compose.foundation.shape.RoundedCornerShape(12.dp),enabled=!busy,onClick={download.launch("ColoriSense_Figure2_${System.currentTimeMillis()}.png")}){Text("Tải figure sáu ô (PNG)")}
        if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
        if(message.isNotEmpty())Text(message)
    }
}
