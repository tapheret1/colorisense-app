package com.colorisense.app.presentation.picker

import android.os.Bundle
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import android.graphics.Bitmap
import android.graphics.PointF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.colorisense.app.core.algorithm.HighPrecisionSampleDetector
import com.colorisense.app.core.algorithm.ImageTransform
import com.colorisense.app.core.model.RoiShape
import com.colorisense.app.core.model.SampleType
import com.colorisense.app.core.model.SwabRoi
import kotlin.math.cos
import kotlin.math.sin

private fun contains(roi: SwabRoi, point: PointF, tolerance: Float = 1.5f): Boolean {
    val a = Math.toRadians(roi.rotationDegrees.toDouble())
    val dx = point.x - roi.center.x
    val dy = point.y - roi.center.y
    val x = cos(a).toFloat() * dx + sin(a).toFloat() * dy
    val y = -sin(a).toFloat() * dx + cos(a).toFloat() * dy
    return (x / (roi.width / 2)).let { it * it } +
        (y / (roi.height / 2)).let { it * it } <= tolerance * tolerance
}

private val RoiListSaver = Saver<List<SwabRoi>, Bundle>(
    save = { rois -> Bundle().apply {
        putParcelableArrayList("rois", ArrayList(rois.map { r -> Bundle().apply {
            putInt("id",r.id);putFloat("x",r.center.x);putFloat("y",r.center.y)
            putFloat("w",r.width);putFloat("h",r.height);putFloat("angle",r.rotationDegrees)
            putDouble("c",r.concentration);putBoolean("blank",r.isBlank);putString("label",r.label)
        } }))
    } },
    restore = { bundle -> bundle.getParcelableArrayList<Bundle>("rois")?.map { b ->
        SwabRoi(b.getInt("id"),PointF(b.getFloat("x"),b.getFloat("y")),width=b.getFloat("w"),height=b.getFloat("h"),
            rotationDegrees=b.getFloat("angle"),concentration=b.getDouble("c"),isBlank=b.getBoolean("blank"),
            label=b.getString("label") ?: "",shape=RoiShape.ELLIPSE,sampleType=SampleType.MANUAL)
    } ?: emptyList() }
)

@Composable
fun RoiPickerScreen(bitmap: Bitmap, measurementMode: Boolean = false, onConfirmed: (List<SwabRoi>) -> Unit) {
    var rois by rememberSaveable(bitmap, stateSaver = RoiListSaver) { mutableStateOf(emptyList<SwabRoi>()) }
    var selectedId by rememberSaveable(bitmap) { mutableStateOf<Int?>(null) }
    var dragId by remember { mutableStateOf<Int?>(null) }
    var touch by remember { mutableStateOf<PointF?>(null) }
    var editingId by remember { mutableStateOf<Int?>(null) }
    var newRoiId by remember { mutableStateOf<Int?>(null) }
    var concText by remember { mutableStateOf("") }
    var blank by remember { mutableStateOf(false) }
    val selected = rois.firstOrNull { it.id == selectedId }
    val density = LocalDensity.current
    val maxSize = maxOf(bitmap.width, bitmap.height).toFloat()
    fun updateSelected(update: (SwabRoi) -> SwabRoi) {
        rois = rois.map { if (it.id == selectedId) update(it) else it }
    }
    fun edit(roi: SwabRoi) {
        editingId = roi.id
        concText = roi.concentration.toString()
        blank = roi.isBlank
    }

    fun cancelEdit() {
        newRoiId?.let { id ->
            rois = rois.filterNot { it.id == id }
            selectedId = rois.lastOrNull()?.id
        }
        newRoiId = null
        editingId = null
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).statusBarsPadding().navigationBarsPadding()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            Text("Chọn vùng màu · ${rois.size} vùng", style = MaterialTheme.typography.titleMedium)
            Text("Chạm để thêm/chọn elip · Kéo để di chuyển", style = MaterialTheme.typography.bodySmall)
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().background(Color(0xFF101619))) {
            val transform = remember(bitmap, maxWidth, maxHeight) {
                HighPrecisionSampleDetector.computeTransform(bitmap.width, bitmap.height,
                    with(density) { maxWidth.toPx() }, with(density) { maxHeight.toPx() })
            }
            fun inImage(p: Offset) = p.x >= transform.offsetX && p.x <= transform.offsetX + transform.renderedW &&
                p.y >= transform.offsetY && p.y <= transform.offsetY + transform.renderedH
            Canvas(Modifier.fillMaxSize().testTag("roi_canvas")
                .pointerInput(transform) {
                    detectTapGestures { pos ->
                        if (inImage(pos)) {
                            val point = transform.screenToBmp(pos.x, pos.y)
                            val hit = rois.lastOrNull { contains(it, point) }
                            if (hit != null) selectedId = hit.id
                            else if (!measurementMode || rois.isEmpty()) {
                                val id = (rois.maxOfOrNull { it.id } ?: -1) + 1
                                val roi = SwabRoi(id, point,
                                    width = (38f / transform.scale).coerceIn(8f, maxSize),
                                    height = (64f / transform.scale).coerceIn(8f, maxSize),
                                    shape = RoiShape.ELLIPSE, sampleType = SampleType.MANUAL,
                                    concentration = rois.size.toDouble(), isBlank = rois.isEmpty(),
                                    label = if (rois.isEmpty()) "Blank" else "${rois.size} µM")
                                rois = rois + roi
                                selectedId = id
                                if (measurementMode) {
                                    rois=listOf(roi.copy(isBlank=false,concentration=0.0,label="Mẫu chưa biết"))
                                } else {
                                    edit(roi)
                                    newRoiId = id
                                    if (!roi.isBlank) concText = ""
                                }
                            }
                        }
                    }
                }
                .pointerInput(transform) {
                    detectDragGestures(
                        onDragStart = { pos ->
                            val point = transform.screenToBmp(pos.x, pos.y)
                            dragId = rois.lastOrNull { contains(it, point, 2f) }?.id
                            if (dragId != null) { selectedId = dragId; touch = PointF(pos.x, pos.y) }
                        },
                        onDragEnd = { dragId = null; touch = null },
                        onDragCancel = { dragId = null; touch = null }
                    ) { change, delta ->
                        if (dragId != null) {
                            change.consume()
                            rois = rois.map { roi -> if (roi.id == dragId) roi.copy(center = PointF(
                                (roi.center.x + delta.x / transform.scale).coerceIn(0f, bitmap.width - 1f),
                                (roi.center.y + delta.y / transform.scale).coerceIn(0f, bitmap.height - 1f))) else roi }
                            touch = PointF(change.position.x, change.position.y)
                        }
                    }
                }) {
                drawContext.canvas.nativeCanvas.drawBitmap(bitmap, null, android.graphics.RectF(
                    transform.offsetX, transform.offsetY,
                    transform.offsetX + transform.renderedW, transform.offsetY + transform.renderedH),
                    android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
                rois.forEach { roi ->
                    val center = Offset(transform.offsetX + roi.center.x * transform.scale,
                        transform.offsetY + roi.center.y * transform.scale)
                    val w = roi.width * transform.scale
                    val h = roi.height * transform.scale
                    val color = if (roi.id == selectedId) Color(0xFFFFD600) else Color(0xFF00E676)
                    rotate(roi.rotationDegrees, center) {
                        drawOval(color, Offset(center.x - w / 2, center.y - h / 2), Size(w, h), style = Stroke(2.dp.toPx()))
                        drawOval(Color.Red.copy(alpha = 0.85f), Offset(center.x - w * .85f / 2, center.y - h * .85f / 2),
                            Size(w * .85f, h * .85f), style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f))))
                    }
                    drawCircle(color, 2.dp.toPx(), center)
                    val paint = android.graphics.Paint().apply {
                        this.color = android.graphics.Color.WHITE
                        textSize = 12.sp.toPx()
                        setShadowLayer(3f, 0f, 0f, android.graphics.Color.BLACK)
                    }
                    drawContext.canvas.nativeCanvas.drawText("#${roi.id + 1} · ${roi.label}", center.x + w / 2 + 4,
                        center.y, paint)
                }
                touch?.let { point ->
                    val roi = rois.firstOrNull { it.id == selectedId }?.let { it.copy(
                        center = PointF(transform.offsetX + it.center.x * transform.scale,
                            transform.offsetY + it.center.y * transform.scale),
                        width = it.width * transform.scale, height = it.height * transform.scale) }
                    drawZoomLoupeWithShape(bitmap, point, transform, roi)
                }
            }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            if (selected != null) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("#${selected.id + 1} · ${selected.label}", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                    if (!measurementMode) TextButton(onClick = { edit(selected) }) { Text("Nồng độ") }
                    IconButton(onClick = { rois = rois.filterNot { it.id == selectedId }; selectedId = null }) {
                        Icon(Icons.Default.Delete, contentDescription = "Xóa vùng đang chọn")
                    }
                }
                RoiSlider("Ngang", selected.width, 8f..maxSize, "%.0f px".format(selected.width)) { value ->
                    updateSelected { it.copy(width = value) }
                }
                RoiSlider("Dọc", selected.height, 8f..maxSize, "%.0f px".format(selected.height)) { value ->
                    updateSelected { it.copy(height = value) }
                }
                RoiSlider("Xoay", selected.rotationDegrees, -180f..180f, "%.0f°".format(selected.rotationDegrees)) { value ->
                    updateSelected { it.copy(rotationDegrees = value) }
                }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { updateSelected { it.copy(width = (it.width * .9f).coerceAtLeast(8f), height = (it.height * .9f).coerceAtLeast(8f)) } }) { Text("Thu hẹp") }
                    OutlinedButton(onClick = { updateSelected { it.copy(width = (it.width * 1.1f).coerceAtMost(maxSize), height = (it.height * 1.1f).coerceAtMost(maxSize)) } }) { Text("Mở rộng") }
                    OutlinedButton(onClick = { updateSelected { it.copy(rotationDegrees = (it.rotationDegrees - 5).coerceAtLeast(-180f)) } }) { Text("−5°") }
                    OutlinedButton(onClick = { updateSelected { it.copy(rotationDegrees = (it.rotationDegrees + 5).coerceAtMost(180f)) } }) { Text("+5°") }
                }
            }
            Button(onClick = { onConfirmed(rois) }, enabled = rois.isNotEmpty(), modifier = Modifier.fillMaxWidth()) { Text("Phân tích") }
        }
    }
    if (editingId != null) {
        val concentration = concText.replace(',', '.').toDoubleOrNull()
        val valid = blank || (concentration != null && concentration.isFinite() && concentration >= 0)
        AlertDialog(onDismissRequest = { cancelEdit() }, title = { Text("Nồng độ vùng #${editingId!! + 1}") },
            text = {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = blank, onCheckedChange = { blank = it })
                        Text("Mẫu trắng (Blank)")
                    }
                    if (!blank) OutlinedTextField(value = concText, onValueChange = { concText = it },
                        label = { Text("Nồng độ (µM)") }, singleLine = true, isError = !valid,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                }
            },
            confirmButton = { TextButton(enabled = valid, onClick = {
                val c = if (blank) 0.0 else concentration!!
                rois = rois.map { if (it.id == editingId) it.copy(concentration = c, isBlank = blank,
                    label = if (blank) "Blank" else "$c µM") else it }
                newRoiId = null
                editingId = null
            }) { Text("Xác nhận") } },
            dismissButton = { TextButton(onClick = { cancelEdit() }) { Text("Hủy") } })
    }
}

@Composable
private fun RoiSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, formatted: String, onChange: (Float) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.width(48.dp), style = MaterialTheme.typography.labelMedium)
        Slider(value = value.coerceIn(range.start, range.endInclusive), onValueChange = onChange,
            valueRange = range, modifier = Modifier.weight(1f).testTag("roi_$label"))
        Text(formatted, Modifier.width(68.dp), style = MaterialTheme.typography.labelSmall)
    }
}

internal fun DrawScope.drawZoomLoupeWithShape(
    bitmap: Bitmap,
    touch: PointF,
    transform: ImageTransform,
    activeRoi: SwabRoi?
) {
    val loupeRadius = 80.dp.toPx()
    val screenW = transform.renderedW + transform.offsetX * 2
    val loupeCenter = Offset(
        if (touch.x < screenW / 2) touch.x + 145.dp.toPx() else touch.x - 145.dp.toPx(),
        (touch.y - 145.dp.toPx()).coerceAtLeast(loupeRadius + 40.dp.toPx())
    )

    val zoomFactor = 2.5f

    // One affine mapping for both pixels and ROI; never stretch a clamped edge crop.
    // Focus on the actual sampling ROI, even when the finger grabs it off-centre.
    val focus = activeRoi?.center ?: touch
    val bmpFocus = transform.screenToBmp(focus.x, focus.y)
    val scale = transform.scale * zoomFactor
    val left = loupeCenter.x - bmpFocus.x * scale
    val top = loupeCenter.y - bmpFocus.y * scale
    val clip = Path().apply { addOval(Rect(loupeCenter - Offset(loupeRadius, loupeRadius), Size(loupeRadius * 2, loupeRadius * 2))) }
    clipPath(clip) {
        drawCircle(Color(0xFF101619), loupeRadius, loupeCenter)
        drawContext.canvas.nativeCanvas.drawBitmap(bitmap, null,
            android.graphics.RectF(left, top, left + bitmap.width * scale, top + bitmap.height * scale),
            android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))

        if (activeRoi != null) {
            val magW = activeRoi.width * zoomFactor
            val magH = activeRoi.height * zoomFactor

            val dx = (activeRoi.center.x - focus.x) * zoomFactor
            val dy = (activeRoi.center.y - focus.y) * zoomFactor
            val shapeCenter = Offset(loupeCenter.x + dx, loupeCenter.y + dy)

            rotate(degrees = activeRoi.rotationDegrees, pivot = shapeCenter) {
                when (activeRoi.shape) {
                    RoiShape.ELLIPSE, RoiShape.CIRCLE -> {
                        drawOval(
                            color = Color(0xFFFFD600),
                            topLeft = Offset(shapeCenter.x - magW / 2f, shapeCenter.y - magH / 2f),
                            size = Size(magW, magH),
                            style = Stroke(width = 2.5.dp.toPx())
                        )
                        drawOval(
                            color = Color.Red.copy(alpha = 0.90f),
                            topLeft = Offset(shapeCenter.x - (magW * 0.85f) / 2f, shapeCenter.y - (magH * 0.85f) / 2f),
                            size = Size(magW * 0.85f, magH * 0.85f),
                            style = Stroke(
                                width = 1.8.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f))
                            )
                        )
                    }
                    RoiShape.RECTANGLE -> {
                        drawRect(
                            color = Color(0xFFFFD600),
                            topLeft = Offset(shapeCenter.x - magW / 2f, shapeCenter.y - magH / 2f),
                            size = Size(magW, magH),
                            style = Stroke(width = 2.5.dp.toPx())
                        )
                        drawRect(
                            color = Color.Red.copy(alpha = 0.90f),
                            topLeft = Offset(shapeCenter.x - (magW * 0.85f) / 2f, shapeCenter.y - (magH * 0.85f) / 2f),
                            size = Size(magW * 0.85f, magH * 0.85f),
                            style = Stroke(
                                width = 1.8.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f))
                            )
                        )
                    }
                }
            }
        }

        drawCircle(color = Color.Red, radius = 3.5.dp.toPx(), center = loupeCenter)
    }
    drawCircle(Color.White, loupeRadius, loupeCenter, style = Stroke(3.5.dp.toPx()))
}