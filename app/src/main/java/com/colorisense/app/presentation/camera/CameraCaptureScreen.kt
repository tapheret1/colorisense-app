package com.colorisense.app.presentation.camera

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.FlashlightOff
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.BorderStroke
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.*
import java.io.File

@Composable
fun CameraCaptureScreen(onImageCaptured: (Bitmap) -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context,Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var control by remember { mutableStateOf<CameraControl?>(null) }
    var capture by remember { mutableStateOf<ImageCapture?>(null) }
    var torch by remember { mutableStateOf(false) }
    var flashAvailable by remember { mutableStateOf(false) }
    var provider by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    var active by remember { mutableStateOf(true) }
    fun load(uri: Uri) {
        busy = true; error = null
        scope.launch {
            try {
                val bitmap = withContext(Dispatchers.IO) { ResearchImageLoader.load(context,uri) }
                onImageCaptured(bitmap)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { error = "Không mở được ảnh: ${e.localizedMessage}" }
            catch (e: OutOfMemoryError) { error = "Ảnh vượt bộ nhớ khả dụng. Hãy chọn ảnh có độ phân giải nhỏ hơn." }
            finally { busy = false }
        }
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri -> if (uri != null) load(uri) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    LaunchedEffect(Unit) { if (!granted) permission.launch(Manifest.permission.CAMERA) }
    DisposableEffect(Unit) { onDispose { active = false; provider?.unbindAll() } }
    Box(Modifier.fillMaxSize().background(Color(0xFF101619))) {
        if (granted) AndroidView(factory = { ctx ->
            PreviewView(ctx).also { view ->
                val future = ProcessCameraProvider.getInstance(ctx)
                future.addListener({
                    if (active) try {
                        val p = future.get(); provider = p
                        val preview = Preview.Builder().build().also { it.setSurfaceProvider(view.surfaceProvider) }
                        val c = ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY).build()
                        c.targetRotation = view.display?.rotation ?: android.view.Surface.ROTATION_0
                        p.unbindAll()
                        val camera = p.bindToLifecycle(lifecycle,CameraSelector.DEFAULT_BACK_CAMERA,preview,c)
                        capture=c; control=camera.cameraControl; flashAvailable=camera.cameraInfo.hasFlashUnit()
                    } catch (e: Exception) { error="Không mở được camera. Anh có thể chọn ảnh từ thư viện." }
                },ContextCompat.getMainExecutor(ctx))
            }
        },modifier=Modifier.fillMaxSize())
        Column(Modifier.fillMaxWidth().align(Alignment.TopCenter).statusBarsPadding().background(Color.Black.copy(alpha=.65f)).padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Text("Ảnh thí nghiệm",color=Color.White,style=MaterialTheme.typography.titleLarge)
            Text("Giữ ánh sáng, khoảng cách và nền nhất quán giữa các mẫu. Tránh bóng và phản sáng.",color=Color.White,style=MaterialTheme.typography.bodySmall)
            if (granted) Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                IconButton(enabled=flashAvailable && control!=null && !busy,onClick={
                    val requested = !torch
                    val future=control?.enableTorch(requested)
                    future?.addListener({ try { future.get(); torch=requested } catch(e:Exception) { error="Không đổi được đèn camera." } },ContextCompat.getMainExecutor(context))
                }) {
                    Icon(if(torch) Icons.Default.FlashlightOn else Icons.Default.FlashlightOff,
                        contentDescription=if(torch) "Tắt đèn pin" else "Bật đèn pin",
                        tint=if(flashAvailable && !busy) Color.White else Color.Gray,modifier=Modifier.size(28.dp))
                }

            } else {
                Text("Chưa cấp quyền camera. Vẫn có thể chọn ảnh từ thư viện.",color=Color.White)
                Button(onClick={permission.launch(Manifest.permission.CAMERA)}) { Text("Cấp quyền camera") }
            }
            error?.let { Text(it,color=Color(0xFFFFDAD6)) }
            if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().background(Color.Black.copy(alpha=.65f)).padding(20.dp),horizontalArrangement=Arrangement.spacedBy(28.dp,Alignment.CenterHorizontally)) {
            OutlinedIconButton(enabled=!busy,onClick={gallery.launch("image/*")},shape=CircleShape,border=BorderStroke(0.75.dp,Color.White.copy(alpha=.7f)),modifier=Modifier.size(56.dp)) {
                Icon(Icons.Default.PhotoLibrary,contentDescription="Chọn ảnh",tint=if(busy) Color.Gray else Color.White,modifier=Modifier.size(28.dp))
            }
            OutlinedIconButton(enabled=granted && capture!=null && !busy,shape=CircleShape,border=BorderStroke(0.75.dp,Color.White.copy(alpha=.7f)),modifier=Modifier.size(56.dp),onClick={
                busy=true; error=null
                val file=File(context.cacheDir,"capture_${System.currentTimeMillis()}.jpg")
                capture?.takePicture(ImageCapture.OutputFileOptions.Builder(file).build(),ContextCompat.getMainExecutor(context),object:ImageCapture.OnImageSavedCallback {
                    override fun onImageSaved(output:ImageCapture.OutputFileResults) {
                        if (!active) { file.delete(); return }
                        scope.launch {
                            try {
                                val bitmap=withContext(Dispatchers.IO) { ResearchImageLoader.decode { file.inputStream() } }
                                onImageCaptured(bitmap)
                            } catch(e:CancellationException) { throw e }
                            catch(e:Exception) { error="Không đọc được ảnh chụp: ${e.localizedMessage}" }
                            catch(e:OutOfMemoryError) { error="Ảnh vượt bộ nhớ khả dụng." }
                            finally { file.delete(); busy=false }
                        }
                    }
                    override fun onError(exc:ImageCaptureException) { file.delete(); busy=false; error="Chụp ảnh thất bại. Hãy thử lại hoặc chọn ảnh." }
                })
            }) { Icon(Icons.Default.PhotoCamera,contentDescription="Chụp ảnh",tint=if(granted && capture!=null && !busy) Color.White else Color.Gray,modifier=Modifier.size(28.dp)) }
        }
    }
}
