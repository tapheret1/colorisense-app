package com.colorisense.app.presentation.navigation

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.material3.Button
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.colorisense.app.data.local.dao.CalibrationDao
import com.colorisense.app.presentation.camera.CameraCaptureScreen
import com.colorisense.app.presentation.dashboard.CalibrationStudioScreen
import com.colorisense.app.presentation.dashboard.CalibrationStudioViewModel
import com.colorisense.app.presentation.home.HomeScreen
import com.colorisense.app.presentation.picker.RoiPickerScreen

sealed class Screen(val route: String) {
    object Home : Screen("home")
    object CameraCapture : Screen("camera_capture")
    object RoiPicker : Screen("roi_picker")
    object CalibrationStudio : Screen("calibration_studio")
}

@Composable
fun AppNavigation(calibrationDao: CalibrationDao) {
    val navController = rememberNavController()
    val context = LocalContext.current

    val calibrationViewModel: CalibrationStudioViewModel = hiltViewModel()

    val importPicker=androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        if(uri!=null) {
            calibrationViewModel.importArchive(context,uri) {}
            navController.navigate(Screen.CalibrationStudio.route)
        }
    }
    NavHost(navController = navController, startDestination = Screen.Home.route) {
        composable(Screen.Home.route) {
            HomeScreen(
                calibrationDao = calibrationDao,
                onImportArchive = { importPicker.launch(arrayOf("application/zip","application/x-zip-compressed","application/octet-stream")) },
                onStartCalibration = { navController.navigate(Screen.CameraCapture.route) },
                onOpenCalibration = { id ->
                    calibrationViewModel.loadSavedCalibration(id, context)
                    navController.navigate(Screen.CalibrationStudio.route)
                }
            )
        }

        composable(Screen.CameraCapture.route) {
            CameraCaptureScreen(
                onImageCaptured = { bitmap ->
                    calibrationViewModel.capturedImage = bitmap
                    navController.navigate(Screen.RoiPicker.route)
                }
            )
        }

        composable(Screen.RoiPicker.route) {
            calibrationViewModel.capturedImage?.let { bitmap ->
                RoiPickerScreen(
                    bitmap = bitmap,
                    onConfirmed = { rois ->
                        calibrationViewModel.processImageAndRois(bitmap, rois)
                        navController.navigate(Screen.CalibrationStudio.route)
                    }
                )
            } ?: Column {
                Text("Ảnh của phiên chưa lưu không còn trong bộ nhớ. Hãy chọn lại ảnh.")
                Button(onClick = { navController.popBackStack(Screen.Home.route, false) }) { Text("Về trang chủ") }
            }
        }

        composable(Screen.CalibrationStudio.route) {
            CalibrationStudioScreen(
                viewModel = calibrationViewModel,
                onNavigateToHome = {
                    navController.popBackStack(Screen.Home.route, false)
                }
            )
        }
    }
}