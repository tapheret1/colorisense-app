package com.colorisense.app.presentation.dashboard
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.colorisense.app.core.diagnostics.ValidationReview
import com.colorisense.app.data.local.CalibrationSnapshot
import com.colorisense.app.core.model.scientificFormat

@Composable
internal fun ValidationTab(state:CalibrationUiState,model:CalibrationStudioViewModel) {
    var bias by remember(state.validation.criteria){mutableStateOf(state.validation.criteria.maxBiasPercent?.toString() ?: "")}
    var rsd by remember(state.validation.criteria){mutableStateOf(state.validation.criteria.maxRsdPercent?.toString() ?: "")}
    var confirmNew by remember{mutableStateOf(false)}
    var message by remember{mutableStateOf("")}
    val snapshot=CalibrationSnapshot(state.roisWithStats,state.allRegressions,state.selectedFeature,state.excludeBlankInFit,state.metadata,state.fitMin,state.fitMax,state.validation)
    val report=remember(snapshot){ValidationReview.evaluate(snapshot)}
    val block=remember(snapshot){ValidationReview.quantitativeBlock(snapshot)}
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
        Text("Kiểm tra bằng mẫu độc lập",style=MaterialTheme.typography.titleLarge)
        Text("Lab đặt tiêu chí trước khi xem kết quả. App tính sai lệch của trung bình và RSD giữa các mẫu lặp; không dùng SD pixel thay cho độ lặp lại thí nghiệm.")
        OutlinedTextField(enabled=state.validation.checks.isEmpty(),value=bias,onValueChange={bias=it},label={Text("Sai lệch trung bình tối đa (%)")},modifier=Modifier.fillMaxWidth())
        OutlinedTextField(enabled=state.validation.checks.isEmpty(),value=rsd,onValueChange={rsd=it},label={Text("RSD tối đa giữa các mẫu (%)")},modifier=Modifier.fillMaxWidth())
        Button(shape=androidx.compose.foundation.shape.RoundedCornerShape(12.dp),enabled=state.validation.checks.isEmpty(),onClick={val a=bias.replace(',','.').toDoubleOrNull();val b=rsd.replace(',','.').toDoubleOrNull();message=if(a!=null && b!=null && model.setValidationCriteria(a,b))"Đã cập nhật tiêu chí; nhấn Lưu hồ sơ để lưu lâu dài." else "Nhập hai ngưỡng dương, hữu hạn."}){Text("Lưu tiêu chí kiểm tra")}
        Text(if(report.passed) "Đạt tiêu chí đã nhập cho dữ liệu kiểm tra hiện tại" else "Chưa đạt điều kiện kiểm tra độc lập",style=MaterialTheme.typography.titleMedium)
        if(report.staleCount>0)Text("${report.staleCount} phép kiểm tra thuộc cấu hình cũ đã được loại khỏi đánh giá hiện tại.")
        if(state.validation.checks.isNotEmpty()){
            Text("Tiêu chí đã khóa sau khi ghi nhận phép đo đầu tiên. Để đổi tiêu chí, bắt đầu đợt kiểm tra mới.")
            OutlinedButton(shape=androidx.compose.foundation.shape.RoundedCornerShape(12.dp),onClick={confirmNew=true}){Text("Bắt đầu đợt kiểm tra mới")}
        }
        report.reasons.forEach{Text("• $it")}
        Text(block ?: "Chỉ tính trong phần giao của dải chuẩn, dải đã kiểm tra độc lập và vùng từ LOQ trở lên; vẫn cần lab duyệt phương pháp.")
        Text("Thêm phép kiểm tra tại tab Mẫu chưa biết: chọn ảnh riêng, đo một vùng, nhập nồng độ biết trước và xác nhận tính độc lập. Điều kiện 3 mức × 3 mẫu là tối thiểu của app, không thay thế thiết kế thẩm định của lab.")
        report.levels.forEach{r->
            HorizontalDivider()
            Text("Chuẩn %.4g µM · n=%d".format(r.expected,r.count),style=MaterialTheme.typography.titleMedium)
            Text("Trung bình %.4g µM · Sai lệch %+.2f%%\nSD giữa mẫu %.4g µM · RSD %.2f%%".scientificFormat(r.mean,r.bias,r.sd,r.rsd))
        }
        HorizontalDivider()
        Text("Tất cả phép kiểm tra: ${state.validation.checks.size}")
        state.validation.checks.forEach{r->Text("${r.label} · Chuẩn %.4g → Ước tính chẩn đoán %.4g µM".format(r.expected,r.predicted))}
        Text("Ảnh và thông số phép kiểm tra được giữ khi lưu hồ sơ, kèm trong ZIP. App không thể tự xác minh việc pha mẫu độc lập; người đo chịu trách nhiệm xác nhận.")
        if(message.isNotBlank())Text(message)
    }
    if(confirmNew)AlertDialog(onDismissRequest={confirmNew=false},title={Text("Bắt đầu đợt kiểm tra mới?")},text={Text("Đặt lại tiêu chí và bảng kiểm tra trong phiên hiện tại. Hồ sơ đã lưu vẫn được giữ; hãy lưu bản sao trước nếu cần giữ dữ liệu phiên này.")},confirmButton={TextButton(onClick={model.startNewValidationStudy();confirmNew=false}){Text("Đặt lại phiên kiểm tra")}},dismissButton={TextButton(onClick={confirmNew=false}){Text("Hủy")}})
}
