package com.colorisense.app.presentation.home

import com.colorisense.app.core.model.scientificFormat
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import com.colorisense.app.R
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Restore
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.colorisense.app.data.local.entity.CalibrationEntity

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.colorisense.app.core.model.ColorFeature
import com.colorisense.app.data.local.dao.CalibrationDao
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(calibrationDao: CalibrationDao, onStartCalibration: () -> Unit, onOpenCalibration: (Long) -> Unit = {}, onImportArchive: () -> Unit = {}) {
    val allCalibrations by calibrationDao.getAllCalibrations().collectAsState(initial = emptyList())
    val calibrations=allCalibrations.filter{it.deletedAt==null}
    val deleted=allCalibrations.filter{it.deletedAt!=null}
    var deleteTarget by remember{mutableStateOf<CalibrationEntity?>(null)}
    var showDeleted by remember{mutableStateOf(false)}
    var actionBusy by remember{mutableStateOf(false)}
    var actionError by remember{mutableStateOf<String?>(null)}
    val scope=rememberCoroutineScope()
    val snackbar=remember{SnackbarHostState()}
    fun restore(model:CalibrationEntity) {
        actionBusy=true
        scope.launch(Dispatchers.Main.immediate){
            try{withContext(Dispatchers.IO){calibrationDao.insertCalibration(model.copy(deletedAt=null))}}
            catch(e:Exception){actionError="Không khôi phục được hồ sơ: ${e.localizedMessage}"}
            finally{actionBusy=false}
        }
    }
    var selectedCalibration by remember { mutableStateOf<CalibrationEntity?>(null) }
    var search by remember { mutableStateOf("") }
    val visibleCalibrations = calibrations.filter { it.title.contains(search, ignoreCase = true) || it.featureName.contains(search, ignoreCase = true) }
    val colors = MaterialTheme.colorScheme
    Scaffold(snackbarHost={SnackbarHost(snackbar)},topBar = {
        TopAppBar(title = { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Image(painter = painterResource(R.drawable.ic_lab_foreground), contentDescription = null,
                modifier = Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF18354A)))
            Column {
            Text("ColoriSense", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Text("Hồ sơ phân tích", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
        } } }, colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.surface))
    }) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Phân tích màu từ ảnh", style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold)
                    Text("Chọn ảnh mẫu, xác định vùng đo và xây dựng đường chuẩn.",
                        style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                    HomeActionButton("Bắt đầu phân tích", Icons.Default.Add, onStartCalibration)
                    HomeActionButton("Nhập hồ sơ từ ZIP", Icons.Default.FolderOpen, onImportArchive)
                }
            }
            item { Divider(color = colors.outlineVariant) }
            item {
                Row(Modifier.fillMaxWidth().padding(top = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("Hồ sơ đã lưu", style = MaterialTheme.typography.titleMedium)
                    Text("${calibrations.size}", style = MaterialTheme.typography.labelLarge,
                        fontFamily = FontFamily.Monospace, color = colors.onSurfaceVariant)
                }
            }
            if(deleted.isNotEmpty())item {
                TextButton(onClick={showDeleted=true}){Text("Hồ sơ đã xóa (${deleted.size})")}
            }
            if (calibrations.isEmpty()) {
                item {
                    OutlinedCard(Modifier.fillMaxWidth(), shape = RoundedCornerShape(6.dp), colors = CardDefaults.outlinedCardColors(containerColor = colors.surface)) {
                        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Chưa có đường chuẩn", style = MaterialTheme.typography.titleMedium)
                            Text("Tạo đường chuẩn đầu tiên từ ảnh có các mẫu đã biết nồng độ. Sau khi phân tích, nhấn Lưu để lưu kết quả tại đây.",
                                style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                        }
                    }
                }
            } else {
                item {
                    OutlinedTextField(value = search, onValueChange = { search = it },
                        label = { Text("Tìm theo tên hồ sơ hoặc chỉ số") }, singleLine = true,
                        modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(6.dp))
                }
                if (visibleCalibrations.isEmpty()) item { Text("Không tìm thấy hồ sơ phù hợp.", Modifier.padding(16.dp)) }
                items(visibleCalibrations, key = { it.id }) { calibration ->
                    val date = SimpleDateFormat("dd/MM/yyyy · HH:mm", Locale.getDefault())
                        .format(Date(calibration.createdAt))
                    OutlinedCard(onClick = {
                        if (calibration.snapshotJson != null && calibration.imageFileName != null) onOpenCalibration(calibration.id)
                        else selectedCalibration = calibration
                    }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), colors = CardDefaults.outlinedCardColors(containerColor = colors.surface)) {
                        Row(Modifier.fillMaxWidth().padding(start=14.dp,end=4.dp,top=10.dp,bottom=10.dp),verticalAlignment=Alignment.CenterVertically) {
                            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(5.dp)) {
                                Text(calibration.title,style=MaterialTheme.typography.titleSmall,fontWeight=FontWeight.SemiBold,maxLines=2,overflow=TextOverflow.Ellipsis)
                                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically) {
                                    Text("Người đo: "+remember(calibration.snapshotJson){savedOperator(calibration)},modifier=Modifier.weight(1f),style=MaterialTheme.typography.labelSmall,color=colors.onSurfaceVariant,maxLines=1,overflow=TextOverflow.Ellipsis)
                                    Text(date,style=MaterialTheme.typography.labelSmall,color=colors.onSurfaceVariant,maxLines=1)
                                }
                            }
                            IconButton(enabled=!actionBusy,onClick={deleteTarget=calibration;actionError=null}){
                                Icon(Icons.Default.Delete,contentDescription="Xóa hồ sơ ${calibration.title}",modifier=Modifier.size(20.dp),tint=colors.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
    deleteTarget?.let{target->
        AlertDialog(onDismissRequest={if(!actionBusy)deleteTarget=null},title={Text("Xóa hồ sơ?")},
            text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
                Text(target.title)
                Text("Hồ sơ sẽ chuyển sang danh sách đã xóa. Ảnh và số liệu được giữ để có thể khôi phục.")
                actionError?.let{Text(it)}
            }},confirmButton={TextButton(enabled=!actionBusy,onClick={
                actionBusy=true
                scope.launch(Dispatchers.Main.immediate){
                    try{
                        withContext(Dispatchers.IO){calibrationDao.insertCalibration(target.copy(deletedAt=System.currentTimeMillis()))}
                        deleteTarget=null;actionBusy=false
                        if(snackbar.showSnackbar("Đã xóa hồ sơ",actionLabel="Hoàn tác",duration=SnackbarDuration.Long)==SnackbarResult.ActionPerformed)restore(target)
                    }catch(e:Exception){actionError="Không xóa được hồ sơ: ${e.localizedMessage}";actionBusy=false}
                }
            }){Text("Xóa")}},dismissButton={TextButton(enabled=!actionBusy,onClick={deleteTarget=null}){Text("Hủy")}})
    }
    if(showDeleted)AlertDialog(onDismissRequest={showDeleted=false},title={Text("Hồ sơ đã xóa")},text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)){
            if(deleted.isEmpty())Text("Không có hồ sơ đã xóa")
            deleted.forEach{record->Row(verticalAlignment=Alignment.CenterVertically){
                Text(record.title,Modifier.weight(1f));IconButton(enabled=!actionBusy,onClick={restore(record)}){Icon(Icons.Default.Restore,contentDescription="Khôi phục hồ sơ ${record.title}")}
            }}
            actionError?.let{Text(it)}
        }
    },confirmButton={TextButton(onClick={showDeleted=false}){Text("Đóng")}})
    selectedCalibration?.let { model ->
        val feature = ColorFeature.values().firstOrNull { it.name == model.featureName }
        AlertDialog(
            onDismissRequest = { selectedCalibration = null },
            title = { Text(model.title) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(feature?.displayName ?: model.featureName, fontWeight = FontWeight.Bold)
                    Text("y = %.6gx %s %.6g".scientificFormat(model.slope,
                        if ((model.intercept ?: 0.0) >= 0) "+" else "−", model.intercept?.let { kotlin.math.abs(it) }),
                        fontFamily = FontFamily.Monospace)
                    Text("R² = %.4f".scientificFormat(model.rSquared))
                    Text("LOD = %.4g µM\nLOQ = %.4g µM".scientificFormat(model.lod, model.loq))
                    Text("Chất phân tích: ${model.targetAnalyte}")
                    Text("Đã lưu: " + SimpleDateFormat("dd/MM/yyyy · HH:mm", Locale.getDefault()).format(Date(model.createdAt)))
                    Text("Bản lưu gồm thông số đường chuẩn; chưa lưu ảnh và dữ liệu từng vùng mẫu.",
                        style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
            },
            confirmButton = { TextButton(onClick = { selectedCalibration = null }) { Text("Đóng") } }
        )
    }

}


@Composable
private fun HomeActionButton(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth(),contentAlignment=Alignment.Center) {
        Button(onClick=onClick,modifier=Modifier.widthIn(max=264.dp).fillMaxWidth().heightIn(min=48.dp),
            shape=RoundedCornerShape(percent=50),contentPadding=PaddingValues(horizontal=18.dp,vertical=10.dp)) {
            Icon(icon,contentDescription=null,modifier=Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Text(label,style=MaterialTheme.typography.labelLarge)
        }
    }
}

private fun savedOperator(model:CalibrationEntity):String = runCatching {
    org.json.JSONObject(model.snapshotJson ?: "{}").optJSONObject("metadata")?.optString("operator")?.trim()?.takeIf{it.isNotEmpty()}
}.getOrNull() ?: "Chưa ghi nhận"
