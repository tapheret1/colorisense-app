package com.colorisense.app.presentation.dashboard

import com.colorisense.app.core.diagnostics.ResearchQuality
import com.github.mikephil.charting.interfaces.datasets.ILineDataSet

import android.content.Intent
import android.widget.Toast
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.graphics.Color as AndroidColor
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import com.colorisense.app.core.algorithm.SpectrophotometerEngine
import com.colorisense.app.core.model.scientificFormat
import com.colorisense.app.core.algorithm.RegressionEngine
import com.colorisense.app.core.model.ColorFeature
import com.colorisense.app.core.model.RegressionResult
import com.github.mikephil.charting.charts.BarChart
import com.github.mikephil.charting.charts.LineChart
import com.github.mikephil.charting.components.XAxis
import com.github.mikephil.charting.data.*
import com.github.mikephil.charting.formatter.IndexAxisValueFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalibrationStudioScreen(
    viewModel: CalibrationStudioViewModel,
    onNavigateToHome: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    var selectedTab by remember { mutableStateOf(0) }
    var showSaveDialog by remember { mutableStateOf(false) }
    var saveName by remember { mutableStateOf("") }
    var saveOperator by remember(showSaveDialog) { mutableStateOf(state.metadata.operator) }
    var isExporting by remember { mutableStateOf(false) }
    var showExportMenu by remember { mutableStateOf(false) }
    val exportScope = rememberCoroutineScope()
    fun shareReport(mimeType: String, createFile: () -> File?) {
        if (isExporting) return
        isExporting = true
        exportScope.launch {
            try {
                val file = withContext(Dispatchers.IO) { createFile() }
                    ?: error("Chưa có dữ liệu để xuất.")
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = mimeType
                    putExtra(Intent.EXTRA_STREAM, uri)
                    clipData = android.content.ClipData.newRawUri("Báo cáo", uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(intent, "Chia sẻ kết quả"))
            } catch (error: Exception) {
                Toast.makeText(context, "Không thể chia sẻ: ${error.localizedMessage}", Toast.LENGTH_LONG).show()
            } catch (error: LinkageError) {
                Toast.makeText(context, "Thư viện xuất file không tương thích với thiết bị.", Toast.LENGTH_LONG).show()
            } finally {
                isExporting = false
            }
        }
    }


    val tabTitles = listOf("Đường chuẩn", "Tín hiệu quy đổi", "RGB & màu mẫu", "So sánh chỉ số", "Số liệu", "Ảnh & ROI", "Kiểm tra dữ liệu", "Thiết lập", "Mẫu chưa biết", "Kiểm tra độc lập")

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Column { Text("Phân tích", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Text(state.savedTitle ?: "Phiên chưa lưu", maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall) } },
                navigationIcon = {
                    IconButton(onClick = onNavigateToHome) {
                        Icon(Icons.Default.Home, contentDescription = "Về trang chủ")
                    }
                },
                actions = {
                    IconButton(enabled = !state.isSaving && !state.isLoading && state.sourceBitmap != null && state.regressionResult != null, onClick = { showSaveDialog = true }) {
                        Icon(Icons.Default.Save, contentDescription = "Lưu thí nghiệm")
                    }
                    Box {
                        IconButton(enabled = !isExporting && !state.isLoading && state.roisWithStats.isNotEmpty(), onClick = { showExportMenu = true }) {
                            Icon(Icons.Default.Share, contentDescription = "Chia sẻ kết quả")
                        }
                        DropdownMenu(expanded = showExportMenu, onDismissRequest = { showExportMenu = false }) {
                            DropdownMenuItem(text = { Text("Excel · Bảng số liệu") }, onClick = {
                                showExportMenu = false
                                shareReport("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet") { viewModel.exportExcel(context) }
                            })
                            DropdownMenuItem(text = { Text("ZIP · Ảnh & toàn bộ dữ liệu") }, enabled = state.sourceBitmap != null, onClick = {
                                showExportMenu = false
                                shareReport("application/zip") { viewModel.exportArchive(context) }
                            })
                        }
                    }
                    IconButton(enabled = !isExporting && !state.isLoading && state.regressionResult != null, onClick = {
                        shareReport("application/pdf") {
                            viewModel.exportPdf(context, state.savedTitle ?: "Phiên phân tích màu")
                        }
                    }) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = "Xuất PDF")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (state.isLoading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        CircularProgressIndicator()
                        Text("Đang phân tích vùng mẫu…")
                    }
                }
            } else if (state.roisWithStats.isEmpty()) {
                Column(Modifier.fillMaxWidth().padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(state.errorMessage ?: "Chưa có dữ liệu mẫu", style = MaterialTheme.typography.titleMedium)
                    Text("Chọn ảnh và xác nhận vùng mẫu để xem kết quả.")
                    Button(onClick = onNavigateToHome) { Text("Về trang chủ") }
                }
            } else {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ResearchMetric("MẪU", "${state.roisWithStats.size}", Modifier.weight(1f))
                    ResearchMetric("ĐIỂM FIT", "${state.regressionResult?.points?.size ?: 0}", Modifier.weight(1f))
                    ResearchMetric("R²", state.regressionResult?.let { "%.4f".scientificFormat(it.rSquared) } ?: "—", Modifier.weight(1f))
                }
                if (isExporting) LinearProgressIndicator(Modifier.fillMaxWidth())
                ScrollableTabRow(
                    selectedTabIndex = selectedTab,
                    edgePadding = 12.dp
                ) {
                    tabTitles.forEachIndexed { index, title ->
                        Tab(
                            selected = selectedTab == index,
                            onClick = { selectedTab = index },
                            text = { Text(title, fontSize = 13.sp, fontWeight = if (selectedTab == index) FontWeight.Bold else FontWeight.Normal) }
                        )
                    }
                }

                when (selectedTab) {
                    0 -> CalibrationCurveTab(state, onFeatureSelected = { viewModel.setFeature(it) })
                    1 -> AbsorptionSpectraTab(state)
                    2 -> GroupedRgbAndSwatchesTab(state)
                    3 -> ThreeMethodComparisonTab(state)
                    5 -> SavedImageTab(state)
                    6 -> ResearchQualityTab(state)
                    7 -> ResearchSetupTab(state,viewModel)
                    8 -> UnknownSampleTab(state,viewModel)
                    9 -> ValidationTab(state,viewModel)
                    4 -> ComprehensiveDataTableTab(state, onExportExcel = {
                        shareReport("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet") {
                            viewModel.exportExcel(context)
                        }
                    })
                }
            }
        }
    }

    if (showSaveDialog) {
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text("Lưu thí nghiệm") },
            text = {
                Column(verticalArrangement=Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = saveName,
                    onValueChange = { saveName = it },
                    label = { Text("Tên thí nghiệm") },
                    placeholder = { Text("Ví dụ: Thiram · Lô 01") },
                    supportingText = { Text(if (state.isSaving) "Đang lưu ảnh và dữ liệu…" else state.errorMessage ?: "Lưu ảnh gốc, ROI và toàn bộ số liệu phân tích.") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(value=saveOperator,onValueChange={saveOperator=it},label={Text("Người đo (bắt buộc)")},singleLine=true,modifier=Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(enabled = !state.isSaving && saveName.isNotBlank() && saveOperator.isNotBlank(), onClick = {
                    if(saveOperator.trim()!=state.metadata.operator)viewModel.setMetadata(state.metadata.copy(operator=saveOperator.trim()))
                    viewModel.saveCalibrationToDatabase(saveName.trim(), context) { success ->
                        if (success) {
                            showSaveDialog = false
                            Toast.makeText(context, "Đã lưu ảnh và dữ liệu phân tích.", Toast.LENGTH_SHORT).show()
                        }
                    }
                }) {
                    Text("Lưu")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) {
                    Text("Hủy")
                }
            }
        )
    }
}

/**
 * TAB 1: Single Metric Calibration Curve & Polynomial Fit
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CalibrationCurveTab(
    state: CalibrationUiState,
    onFeatureSelected: (ColorFeature) -> Unit
) {
    var fitMode by remember { mutableStateOf(0) } // 0: Linear OLS, 1: Polynomial Order 2

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp)
    ) {
        var expanded by remember { mutableStateOf(false) }
        ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = !expanded }) {
            OutlinedTextField(
                value = state.selectedFeature.displayName,
                onValueChange = {},
                readOnly = true,
                label = { Text("Chỉ số phân tích") },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                modifier = Modifier.fillMaxWidth().menuAnchor()
            )
            ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                ColorFeature.values().forEach { feature ->
                    DropdownMenuItem(
                        text = { Text(feature.displayName) },
                        onClick = {
                            onFeatureSelected(feature)
                            expanded = false
                        }
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Fit Model Switcher (Linear OLS vs Polynomial Quadratic)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = fitMode == 0,
                onClick = { fitMode = 0 },
                label = { Text("Tuyến tính · OLS", fontSize = 11.5.sp) },
                border = if (fitMode == 0) androidx.compose.foundation.BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                modifier = Modifier.weight(1f)
            )
            FilterChip(
                selected = fitMode == 1,
                onClick = { fitMode = 1 },
                label = { Column { Text("Đa thức bậc 2", fontSize = 11.5.sp); Text("Xem trước", style = MaterialTheme.typography.labelSmall) } },
                border = if (fitMode == 1) androidx.compose.foundation.BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(Modifier.height(10.dp))

        state.regressionResult?.let { reg ->
            val polyResult = remember(reg.points) {
                SpectrophotometerEngine.fitPolynomial(reg.points)
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(14.dp)) {
                    Text(
                        if (fitMode == 0) reg.formulaString else polyResult.formulaString,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "LOD ước tính: %.2f µM   ·   LOQ ước tính: %.2f µM".scientificFormat(reg.lod, reg.loq),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        "Độ dốc (Slope): %.4f   |   Hệ số chặn: %.4f".scientificFormat(reg.slope, reg.intercept),
                        fontSize = 12.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    val fitMin = reg.points.minOfOrNull { it.first }
                    val fitMax = reg.points.maxOfOrNull { it.first }
                    Text("${reg.points.size} điểm · Dải ${fitMin ?: "—"}–${fitMax ?: "—"} µM · " +
                        if (state.excludeBlankInFit) "Loại Blank khỏi fit" else "Gồm Blank trong fit",
                        style = MaterialTheme.typography.labelMedium)
                    Text("Phương pháp v${reg.methodVersion} · ${reg.statusDescription}", style = MaterialTheme.typography.labelSmall)
                    Text(reg.limitDescription, style = MaterialTheme.typography.bodySmall)
                    if (fitMode == 1) Text("Đa thức bậc 2 chỉ dùng xem trước đồ thị. Lưu hồ sơ, xuất báo cáo và tính nồng độ mẫu vẫn dùng đường chuẩn tuyến tính OLS.", style = MaterialTheme.typography.bodySmall)

                }
            }
        }

        Spacer(Modifier.height(14.dp))

        DownloadableChart(
            title = "Đường chuẩn · ${state.selectedFeature}",
            details = if (fitMode == 0) state.regressionResult?.let { "${it.formulaString} · R² = ${it.rSquared}" } ?: "" else "Đường cong đa thức · xem trước",
            factory = { context ->
                LineChart(context).apply {
                    description.isEnabled = false
                    setTouchEnabled(true)
                    isDragEnabled = true
                    setScaleEnabled(true)
                    xAxis.position = XAxis.XAxisPosition.BOTTOM
                    xAxis.setDrawGridLines(true)
                    axisRight.isEnabled = false
                }
            },
            update = { chart ->
                state.regressionResult?.let { reg ->
                    val scatterEntries = reg.points.sortedBy { it.first }.map { Entry(it.first.toFloat(), it.second.toFloat()) }
                    val scatterDataSet = LineDataSet(scatterEntries, "Điểm đo thực tế").apply {
                        setDrawCircles(true)
                        circleRadius = 6f
                        setCircleColor(AndroidColor.parseColor("#c62828"))
                        setDrawValues(false)
                        color = AndroidColor.TRANSPARENT
                        lineWidth = 0f
                    }

                    val minX = reg.points.minOfOrNull { it.first }?.toFloat() ?: 0f
                    val maxX = reg.points.maxOfOrNull { it.first }?.toFloat() ?: 5f

                    val lineEntries = if (!reg.isValid) emptyList() else if (fitMode == 0) {
                        listOf(
                            Entry(minX, (reg.slope * minX + reg.intercept).toFloat()),
                            Entry(maxX, (reg.slope * maxX + reg.intercept).toFloat())
                        )
                    } else {
                        val poly = SpectrophotometerEngine.fitPolynomial(reg.points)
                        val step = (maxX - minX) / 20f
                        (0..20).map { i ->
                            val x = minX + i * step
                            val y = (poly.a * x * x + poly.b * x + poly.c).toFloat()
                            Entry(x, y)
                        }.filter { it.y.isFinite() }

                    }

                    val lineDataSet = LineDataSet(lineEntries, if (fitMode == 0) "Hồi quy tuyến tính (OLS)" else "Đường cong Đa thức").apply {
                        color = AndroidColor.parseColor("#1565c0")
                        lineWidth = 2.5f
                        setDrawCircles(false)
                        setDrawValues(false)
                    }

                    val blank = RegressionEngine.blankReference(state.roisWithStats)
                    val outside = state.roisWithStats.filter { !it.first.isBlank && it.first.concentration>0 }
                        .map { it.first.concentration to it.second.getFeatureValue(reg.feature,blank) }
                        .filter { it.second.isFinite() && reg.points.none { p -> p.first==it.first && kotlin.math.abs(p.second-it.second)<1e-9 } }
                    val excluded = LineDataSet(outside.map { Entry(it.first.toFloat(),it.second.toFloat()) },"Ngoài dải fit").apply {
                        setDrawCircles(true);setCircleColor(AndroidColor.LTGRAY);circleRadius=5f;setDrawValues(false);color=AndroidColor.TRANSPARENT
                    }
                    chart.data = LineData(excluded,scatterDataSet, lineDataSet)
                    chart.invalidate()
                }
            },
            modifier = Modifier.fillMaxWidth().height(320.dp)
        )
    }
}

/**
 * TAB 2: RGB-derived optical response (not measured UV-Vis)
 */
@Composable
private fun AbsorptionSpectraTab(state: CalibrationUiState) {
    val legacy = state.regressionResult?.methodVersion == 1
    val blankStats = if (legacy) null else RegressionEngine.blankReference(state.roisWithStats)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp)
    ) {
        Text("Tín hiệu quang học quy đổi từ RGB", fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Text("So sánh tín hiệu B, G, R với mẫu trắng theo phép biến đổi hiện có.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(14.dp))

        if (blankStats == null) {
            OutlinedCard(Modifier.fillMaxWidth()) {
                Text(if (legacy) "Hồ sơ phương pháp cũ: giữ nguyên điểm fit và hệ số đã lưu; không tính lại tín hiệu log theo phương pháp mới." else "Chưa có mẫu trắng hợp lệ để quy đổi tín hiệu. RGB gốc vẫn có trong tab Số liệu.", Modifier.padding(16.dp))
            }
        }
        if (blankStats != null) {
            DownloadableChart(
            title = "Tín hiệu quy đổi từ RGB",
                factory = { context ->
                    LineChart(context).apply {
                        description.isEnabled = false
                        setTouchEnabled(true)
                        xAxis.position = XAxis.XAxisPosition.BOTTOM
                        xAxis.valueFormatter = IndexAxisValueFormatter(listOf("Blue (B)", "Green (G)", "Red (R)"))
                        axisRight.isEnabled = false
                    }
                },
                update = { chart ->
                    val colorPalette = listOf(
                        AndroidColor.parseColor("#9E9E9E"),
                        AndroidColor.parseColor("#4CAF50"),
                        AndroidColor.parseColor("#8BC34A"),
                        AndroidColor.parseColor("#CDDC39"),
                        AndroidColor.parseColor("#FFEB3B"),
                        AndroidColor.parseColor("#FFC107"),
                        AndroidColor.parseColor("#FF9800")
                    )

                    val dataSets = mutableListOf<LineDataSet>()

                    state.roisWithStats.filter { it.second.isUsable }.forEachIndexed { idx, pair ->
                        val roi = pair.first
                        val stats = pair.second
                        val abs = SpectrophotometerEngine.computeAbsorbance(stats, blankStats)

                        val entries = listOf(
                            Entry(0f, abs.absorbanceBlue.toFloat()),
                            Entry(1f, abs.absorbanceGreen.toFloat()),
                            Entry(2f, abs.absorbanceRed.toFloat())
                        ).filter { it.y.isFinite() }

                        val set = LineDataSet(entries, roi.label).apply {
                            color = colorPalette.getOrElse(idx) { AndroidColor.BLUE }
                            lineWidth = 2.5f
                            circleRadius = 4.5f
                            setDrawCircles(true)
                            setCircleColor(color)
                            setDrawValues(false)
                        }
                        dataSets.add(set)
                    }

                    chart.data = LineData(dataSets.toList())
                    chart.invalidate()
                },
                modifier = Modifier.fillMaxWidth().height(320.dp)
            )

            Spacer(Modifier.height(14.dp))

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            ) {
                Column(Modifier.padding(12.dp)) {
                    Text("Tín hiệu quy đổi từ ảnh RGB", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                    Text(
                        "Các điểm trên được tính từ kênh RGB và mẫu trắng. Đây là tín hiệu quy đổi từ ảnh, không phải phổ đo bằng máy UV–Vis; các kênh màu không đại diện cho phép quét bước sóng.",
                        fontSize = 11.5.sp
                    )
                }
            }
        }
    }
}

/**
 * TAB 3: RGB Grouped Bars + Physical Color Swatches
 */
@Composable
private fun GroupedRgbAndSwatchesTab(state: CalibrationUiState) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp)
    ) {
        Text("Dải Màu Mẫu Thực Tế (Color Swatches)", fontWeight = FontWeight.Bold, fontSize = 14.sp)
        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            state.roisWithStats.filter { it.second.isUsable }.forEach { pair ->
                val roi = pair.first
                val stats = pair.second
                val r = stats.meanR.toInt().coerceIn(0, 255)
                val g = stats.meanG.toInt().coerceIn(0, 255)
                val b = stats.meanB.toInt().coerceIn(0, 255)

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.width(62.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(52.dp, 36.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(r, g, b))
                            .border(1.dp, Color.Gray.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        roi.label,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        maxLines = 1
                    )
                }
            }
        }

        Spacer(Modifier.height(18.dp))
        Text("Cường độ RGB trung bình · 0–255", fontWeight = FontWeight.Bold, fontSize = 14.sp)
        Spacer(Modifier.height(8.dp))

        DownloadableChart(
            title = "Cường độ RGB trung bình",
            factory = { context ->
                BarChart(context).apply {
                    description.isEnabled = false
                    setDrawGridBackground(false)
                    xAxis.position = XAxis.XAxisPosition.BOTTOM
                    xAxis.setCenterAxisLabels(true)
                    axisRight.isEnabled = false
                }
            },
            update = { chart ->
                val labels = state.roisWithStats.filter { it.second.isUsable }.map { it.first.label }
                val rEntries = state.roisWithStats.filter { it.second.isUsable }.mapIndexed { idx, pair -> BarEntry(idx.toFloat(), pair.second.meanR.toFloat()) }
                val gEntries = state.roisWithStats.filter { it.second.isUsable }.mapIndexed { idx, pair -> BarEntry(idx.toFloat(), pair.second.meanG.toFloat()) }
                val bEntries = state.roisWithStats.filter { it.second.isUsable }.mapIndexed { idx, pair -> BarEntry(idx.toFloat(), pair.second.meanB.toFloat()) }

                val rSet = BarDataSet(rEntries, "Red (R)").apply { color = AndroidColor.parseColor("#c62828") }
                val gSet = BarDataSet(gEntries, "Green (G)").apply { color = AndroidColor.parseColor("#2e7d32") }
                val bSet = BarDataSet(bEntries, "Blue (B)").apply { color = AndroidColor.parseColor("#1565c0") }

                val barData = BarData(rSet, gSet, bSet)
                val groupSpace = 0.28f
                val barSpace = 0.04f
                val barWidth = 0.20f
                barData.barWidth = barWidth

                chart.data = barData
                chart.xAxis.valueFormatter = IndexAxisValueFormatter(labels)
                chart.xAxis.axisMinimum = 0f
                chart.xAxis.axisMaximum = labels.size.toFloat()
                chart.groupBars(0f, groupSpace, barSpace)
                chart.invalidate()
            },
            modifier = Modifier.fillMaxWidth().height(330.dp)
        )
    }
}

/**
 * TAB 4: 3-in-1 Multi-Method Calibration Comparison
 */
@Composable
private fun ThreeMethodComparisonTab(state: CalibrationUiState) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp)
    ) {
        Text("So sánh ba chỉ số màu", fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Text("Đối chiếu R_norm, Tỷ lệ R/G và Kênh Đỏ thô (Raw Red)", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(12.dp))

        val regRnorm = state.allRegressions.firstOrNull { it.feature == ColorFeature.R_NORM }
        val regRG = state.allRegressions.firstOrNull { it.feature == ColorFeature.RATIO_RG }
        val regRawR = state.allRegressions.firstOrNull { it.feature == ColorFeature.RAW_R }

        MethodCard(
            title = "1. Normalized Red [R / (R+G+B)]",
            reg = regRnorm,
            colorHex = "#c62828"
        )
        Spacer(Modifier.height(12.dp))

        MethodCard(
            title = "2. Color Ratio [R / G]",
            reg = regRG,
            colorHex = "#2e7d32"
        )
        Spacer(Modifier.height(12.dp))

        MethodCard(
            title = "3. Raw Red Channel [R]",
            reg = regRawR,
            colorHex = "#1565c0"
        )
    }
}

@Composable
private fun MethodCard(title: String, reg: RegressionResult?, colorHex: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                reg?.let {
                    Badge(containerColor = MaterialTheme.colorScheme.primary) {
                        Text("R² = %.4f".scientificFormat(it.rSquared), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    }
                }
            }

            reg?.let { r ->
                Spacer(Modifier.height(4.dp))
                Text(r.formulaString, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Text("LOD: %.2f µM   |   LOQ: %.2f µM".scientificFormat(r.lod, r.loq), fontSize = 11.5.sp)
                Spacer(Modifier.height(8.dp))

                DownloadableChart(
            title = title,
                    details = "${r.formulaString} · R² = ${r.rSquared}",
                    factory = { context ->
                        LineChart(context).apply {
                            description.isEnabled = false
                            setTouchEnabled(false)
                            xAxis.position = XAxis.XAxisPosition.BOTTOM
                            axisRight.isEnabled = false
                        }
                    },
                    update = { chart ->
                        val scatterEntries = r.points.sortedBy { it.first }.map { Entry(it.first.toFloat(), it.second.toFloat()) }
                        val scatterSet = LineDataSet(scatterEntries, "Measured").apply {
                            setDrawCircles(true)
                            circleRadius = 4.5f
                            setCircleColor(AndroidColor.parseColor(colorHex))
                            setDrawValues(false)
                            color = AndroidColor.TRANSPARENT
                            lineWidth = 0f
                        }

                        val minX = r.points.minOfOrNull { it.first }?.toFloat() ?: 0f
                        val maxX = r.points.maxOfOrNull { it.first }?.toFloat() ?: 5f
                        val lineEntries = if (!r.isValid) emptyList() else listOf(
                            Entry(minX, (r.slope * minX + r.intercept).toFloat()),
                            Entry(maxX, (r.slope * maxX + r.intercept).toFloat())
                        )
                        val lineSet = LineDataSet(lineEntries, "OLS Fit").apply {
                            color = AndroidColor.parseColor(colorHex)
                            lineWidth = 2f
                            setDrawCircles(false)
                            setDrawValues(false)
                        }

                        chart.data = LineData(scatterSet, lineSet)
                        chart.invalidate()
                    },
                    modifier = Modifier.fillMaxWidth().height(160.dp)
                )
            }
        }
    }
}

/**
 * TAB 5: Per-ROI statistics
 */
@Composable
private fun ComprehensiveDataTableTab(
    state: CalibrationUiState,
    onExportExcel: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp)
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Số liệu từng vùng mẫu",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                    FilledTonalButton(
                        onClick = onExportExcel,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Xuất Excel", fontSize = 11.sp)
                    }
                }

                state.regressionResult?.let { reg ->
                    Spacer(Modifier.height(8.dp))
                    Text("• Phương trình hồi quy: ${reg.formulaString}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                    Text("• Giới hạn phát hiện (LOD = 3.3σ/S): %.2f µM".scientificFormat(reg.lod), fontSize = 12.sp)
                    Text("• Giới hạn định lượng (LOQ = 10σ/S): %.2f µM".scientificFormat(reg.loq), fontSize = 12.sp)
                    Text("• Độ dốc (Slope S): %.4f  |  Hệ số chặn: %.4f".scientificFormat(reg.slope, reg.intercept), fontSize = 12.sp)
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp)
        ) {
            Column(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                Row(
                    modifier = Modifier
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .padding(vertical = 10.dp, horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TableCell(text = "Mẫu", width = 85.dp, isHeader = true)
                    TableCell(text = "Nồng độ (µM)", width = 95.dp, isHeader = true)
                    TableCell(text = "R · mean ± SD pixel", width = 105.dp, isHeader = true)
                    TableCell(text = "G · mean ± SD pixel", width = 105.dp, isHeader = true)
                    TableCell(text = "B · mean ± SD pixel", width = 105.dp, isHeader = true)
                    TableCell(text = "R_norm", width = 85.dp, isHeader = true)
                    TableCell(text = "R/G", width = 75.dp, isHeader = true)
                    TableCell(text = "R/B", width = 75.dp, isHeader = true)
                    TableCell(text = "G/B", width = 75.dp, isHeader = true)
                    TableCell(text = "Pixels", width = 70.dp, isHeader = true)
                    TableCell(text = "Chói (%)", width = 70.dp, isHeader = true)
                }

                Divider()

                state.roisWithStats.forEachIndexed { index, pair ->
                    val roi = pair.first
                    val stats = pair.second

                    // Display the same feature values used by the analysis engine.
                    val rNorm = stats.rNorm
                    val rgRatio = stats.ratioRG
                    val rbRatio = stats.ratioRB
                    val gbRatio = stats.ratioGB

                    Row(
                        modifier = Modifier
                            .background(if (index % 2 == 0) Color.Transparent else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                            .padding(vertical = 8.dp, horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TableCell(text = roi.label, width = 85.dp, isBold = true)
                        TableCell(text = if (roi.isBlank) "0.0 (Blank)" else "%.1f".scientificFormat(roi.concentration), width = 95.dp)
                        TableCell(text = "%.1f ± %.1f".scientificFormat(stats.meanR, stats.stdR), width = 105.dp, color = Color(0xFFD32F2F))
                        TableCell(text = "%.1f ± %.1f".scientificFormat(stats.meanG, stats.stdG), width = 105.dp, color = Color(0xFF388E3C))
                        TableCell(text = "%.1f ± %.1f".scientificFormat(stats.meanB, stats.stdB), width = 105.dp, color = Color(0xFF1976D2))
                        TableCell(text = "%.4f".scientificFormat(rNorm), width = 85.dp, isBold = true)
                        TableCell(text = "%.4f".scientificFormat(rgRatio), width = 75.dp)
                        TableCell(text = "%.4f".scientificFormat(rbRatio), width = 75.dp)
                        TableCell(text = "%.4f".scientificFormat(gbRatio), width = 75.dp)
                        TableCell(text = stats.validPixelCount.toString(), width = 70.dp)
                        TableCell(text = "%.1f%%".scientificFormat(stats.glareRatio * 100), width = 70.dp)
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                }
            }
        }
    }
}

@Composable
private fun TableCell(
    text: String,
    width: androidx.compose.ui.unit.Dp,
    isHeader: Boolean = false,
    isBold: Boolean = false,
    color: Color = Color.Unspecified
) {
    Box(
        modifier = Modifier.width(width).padding(horizontal = 4.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Text(
            text = text,
            fontSize = if (isHeader) 12.sp else 11.5.sp,
            fontWeight = if (isHeader || isBold) FontWeight.Bold else FontWeight.Normal,
            color = if (color != Color.Unspecified) color else MaterialTheme.colorScheme.onSurface,
            maxLines = 1
        )
    }
}



@Composable
private fun SavedImageTab(state: CalibrationUiState) {
    val bitmap = state.sourceBitmap
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Ảnh gốc & vùng đo màu", style = MaterialTheme.typography.titleMedium)
        Text("${state.roisWithStats.size} vùng mẫu · Viền elip là ROI đã chọn; viền trong là vùng lấy màu.",
            style = MaterialTheme.typography.bodySmall)
        if (bitmap != null) {
            val image = remember(bitmap) { bitmap.asImageBitmap() }
            Canvas(Modifier.fillMaxWidth().height(420.dp).background(Color(0xFF101619))) {
                val scale = minOf(size.width / bitmap.width, size.height / bitmap.height)
                val ox = (size.width - bitmap.width * scale) / 2
                val oy = (size.height - bitmap.height * scale) / 2
                drawImage(image, dstOffset = IntOffset(ox.toInt(), oy.toInt()),
                    dstSize = IntSize((bitmap.width * scale).toInt(), (bitmap.height * scale).toInt()))
                state.roisWithStats.forEach { (roi, _) ->
                    val center = Offset(ox + roi.center.x * scale, oy + roi.center.y * scale)
                    val w = roi.width * scale
                    val h = roi.height * scale
                    rotate(roi.rotationDegrees, center) {
                        if (roi.shape == com.colorisense.app.core.model.RoiShape.RECTANGLE) {
                            drawRect(Color.Yellow, Offset(center.x - w/2, center.y - h/2), Size(w,h), style = Stroke(2.dp.toPx()))
                            drawRect(Color.Red, Offset(center.x - w*.85f/2, center.y - h*.85f/2), Size(w*.85f,h*.85f), style = Stroke(1.dp.toPx()))
                        } else {
                            drawOval(Color.Yellow, Offset(center.x - w/2, center.y - h/2), Size(w,h), style = Stroke(2.dp.toPx()))
                            drawOval(Color.Red, Offset(center.x - w*.85f/2, center.y - h*.85f/2), Size(w*.85f,h*.85f), style = Stroke(1.dp.toPx()))
                        }
                    }
                }
            }
            Text("Ảnh ${bitmap.width} × ${bitmap.height} pixel · Lưu trong bộ nhớ ứng dụng", style = MaterialTheme.typography.labelMedium)
        }
        state.roisWithStats.forEachIndexed { index, (roi, stats) ->
            OutlinedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("#${index + 1} · ${roi.label}", fontWeight = FontWeight.Bold)
                    Text("Tâm (%.1f, %.1f) · %.1f × %.1f px · %.1f°".scientificFormat(roi.center.x, roi.center.y, roi.width, roi.height, roi.rotationDegrees), style = MaterialTheme.typography.bodySmall)
                    Text("R %.3f · G %.3f · B %.3f".scientificFormat(stats.meanR, stats.meanG, stats.meanB), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun ResearchMetric(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(modifier, shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = .5f)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleMedium, fontFamily = FontFamily.Monospace)
        }
    }
}


@Composable
private fun ResearchQualityTab(state: CalibrationUiState) {
    val image = state.sourceBitmap
    val reg = state.regressionResult
    val notes = ResearchQuality.review(state.roisWithStats, reg, image?.width ?: 0, image?.height ?: 0, state.excludeBlankInFit)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Kiểm tra trước khi báo cáo", style = MaterialTheme.typography.titleLarge)
        Text("Chỉ số: ${state.selectedFeature.displayName}", style = MaterialTheme.typography.titleSmall)
        Text("${image?.width ?: 0} × ${image?.height ?: 0} px · ${state.roisWithStats.size} vùng · Nồng độ µM")
        Text(if (state.excludeBlankInFit) "Fit OLS loại mẫu trắng và nồng độ 0." else "Fit OLS bao gồm mẫu trắng.")
        if (notes.isEmpty()) Text("Không phát hiện vấn đề theo các kiểm tra hiện có. Đây không phải chứng nhận chất lượng phép đo.")
        notes.forEach { note ->
            Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(8.dp)) {
                Text(note, Modifier.fillMaxWidth().padding(12.dp), style = MaterialTheme.typography.bodyMedium)
            }
        }
        Divider()
        Text("Phần dư của mô hình OLS", style = MaterialTheme.typography.titleMedium)
        Text("Phần dư = tín hiệu đo − tín hiệu dự đoán. RMSE tính trên các điểm dùng để fit, không phải sai số kiểm định độc lập.")
        reg?.let {
            Text("RMSE = " + (ResearchQuality.rmse(it)?.let { value -> "%.6g".scientificFormat(value) } ?: "—"), fontFamily = FontFamily.Monospace)
            ResearchQuality.residuals(it).forEach { (x,y,e) ->
                Text("%.4g µM   y=%.6g   e=%+.6g".scientificFormat(x,y,e), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
            }
        }
        Divider()
        Text("Ghi chú phương pháp", style = MaterialTheme.typography.titleMedium)
        Text("SD trong bảng là độ phân tán pixel trong một ROI; không thay thế độ lệch chuẩn giữa các lần lặp thí nghiệm. LOD/LOQ là ước tính theo quy ước nhiễu của core. Kiểm tra mẫu trắng, mẫu lặp và mẫu độc lập trước khi dùng kết quả nghiên cứu.")
    }
}
