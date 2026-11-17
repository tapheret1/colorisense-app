package com.colorisense.app.presentation.dashboard

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as NativeColor
import android.graphics.Paint
import android.os.Build
import android.provider.MediaStore
import android.view.View
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

/** Captures the current chart viewport, with an opaque background and identifying caption. */
internal fun captureFigure(view: View, title: String, details: String): Bitmap {
    require(view.width > 0 && view.height > 0) { "Biểu đồ chưa sẵn sàng" }
    val scale = minOf(2f, 2400f / view.width)
    val header = if (details.isBlank()) 50f else 85f
    val bitmap = Bitmap.createBitmap((view.width * scale).toInt(), ((view.height + header) * scale).toInt(), Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(NativeColor.WHITE)
    canvas.scale(scale, scale)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = NativeColor.BLACK; textSize = 20f }
    fun line(text: String, y: Float) {
        paint.textSize = 20f
        if (paint.measureText(text) > view.width - 24) paint.textSize *= (view.width - 24) / paint.measureText(text)
        canvas.drawText(text, 12f, y, paint)
    }
    line(title, 30f)
    if (details.isNotBlank()) line(details, 62f)
    canvas.translate(0f, header)
    view.draw(canvas)
    return bitmap
}

@androidx.annotation.RequiresApi(29)
internal fun saveFigure(context: Context, bitmap: Bitmap, name: String): android.net.Uri {
    check(Build.VERSION.SDK_INT >= 29)
    val resolver = context.contentResolver
    val values = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, name)
        put(MediaStore.MediaColumns.MIME_TYPE, "image/png")
        put(MediaStore.MediaColumns.RELATIVE_PATH, "Download/ColoriSense")
        put(MediaStore.MediaColumns.IS_PENDING, 1)
    }
    val uri = requireNotNull(resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values))
    try {
        requireNotNull(resolver.openOutputStream(uri)).use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        check(resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null) == 1)
        return uri
    } catch (e: Exception) {
        resolver.delete(uri, null, null)
        throw e
    }
}

@Composable
internal fun <T : View> DownloadableChart(
    title: String,
    details: String = "",
    factory: (Context) -> T,
    update: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var view by remember { mutableStateOf<T?>(null) }
    var busy by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<Bitmap?>(null) }
    DisposableEffect(Unit) { onDispose { pending?.recycle() } }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri ->
        val image = pending
        pending = null
        if (image != null) scope.launch(Dispatchers.Main.immediate) {
            try {
                if (uri != null) {
                    withContext(Dispatchers.IO) { requireNotNull(context.contentResolver.openOutputStream(uri)).use { check(image.compress(Bitmap.CompressFormat.PNG, 100, it)) } }
                    Toast.makeText(context, "Đã lưu figure PNG", Toast.LENGTH_LONG).show()
                }
            } catch (e: Exception) {
                Toast.makeText(context, "Không thể lưu figure: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
            } finally { image.recycle(); busy = false }
        } else busy = false
    }
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            IconButton(enabled = view != null && !busy, onClick = {
                busy = true
                scope.launch(Dispatchers.Main.immediate) {
                    var bitmap: Bitmap? = null
                    try {
                        bitmap = captureFigure(requireNotNull(view), title, details)
                        val name = "ColoriSense_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.png"
                        if (Build.VERSION.SDK_INT >= 29) {
                            val image = bitmap
                            withContext(Dispatchers.IO) { saveFigure(context, image, name) }
                            Toast.makeText(context, "Đã lưu PNG vào Download/ColoriSense", Toast.LENGTH_LONG).show()
                        } else {
                            pending = bitmap
                            bitmap = null
                            picker.launch(name)
                        }
                    } catch (e: Exception) {
                        pending?.recycle(); pending = null
                        Toast.makeText(context, "Không thể lưu figure: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
                    } finally { bitmap?.recycle(); if (pending == null) busy = false }
                }
            }) {
                if (busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                else Icon(Icons.Default.Download, contentDescription = "Tải figure PNG")
            }
        }
        AndroidView(factory = { factory(it).also { chart -> view = chart } }, update = update, modifier = modifier)
    }
}

