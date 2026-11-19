package com.colorisense.app
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.colorisense.app.presentation.camera.CameraCaptureScreen
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.*
class CameraCaptureTest {
    @get:Rule val compose=createAndroidComposeRule<ComponentActivity>()
    @Test fun liveCameraCaptureProducesReadableImage() {
        var result:Bitmap?=null
        compose.setContent { CameraCaptureScreen { result=it } }
        compose.waitUntil(15000) { try { compose.onNodeWithContentDescription("Chụp ảnh").assertIsEnabled();true } catch(e:AssertionError) { false } }
        compose.onNodeWithText("Lấy nét giữa ảnh").assertDoesNotExist()
        compose.onNodeWithContentDescription("Chụp ảnh").performClick()
        compose.waitUntil(20000) { result != null }
        assertTrue(result!!.width>0);assertTrue(result!!.height>0);assertFalse(result!!.isRecycled)
    }
}
