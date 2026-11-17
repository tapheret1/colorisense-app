package com.colorisense.app

import android.graphics.Bitmap
import android.graphics.PointF
import androidx.activity.ComponentActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.colorisense.app.core.algorithm.ImageTransform
import com.colorisense.app.presentation.picker.drawZoomLoupeWithShape
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class LoupeAlignmentTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @Test fun nearEdgeMagnificationPreservesSourcePositionAndScale() {
        val bitmap = Bitmap.createBitmap(300,600,Bitmap.Config.ARGB_8888)
        for (y in 0 until 600) for (x in 0 until 300)
            bitmap.setPixel(x,y,if (x < 20) android.graphics.Color.RED else android.graphics.Color.BLUE)
        var density = 1f
        compose.setContent {
            density = LocalDensity.current.density
            Canvas(Modifier.fillMaxSize().testTag("loupe")) {
                drawZoomLoupeWithShape(bitmap,PointF(5f,300f),ImageTransform(1f,0f,0f,300f,600f),null)
            }
        }
        val rendered = compose.onNodeWithTag("loupe").captureToImage().asAndroidBitmap()
        val cx = 5f + 145f*density
        val cy = maxOf(300f-145f*density,120f*density)
        // Source x = 5 + 25/2.5 = 15: must stay in the red stripe even at the edge.
        assertEquals("Edge crop must not shift/stretch the source",android.graphics.Color.RED,
            rendered.getPixel((cx+25).toInt(),cy.toInt()))
    }
    @Test fun offsetFingerKeepsLoupeFocusedOnActualRotatedRoi() {
        val bitmap = Bitmap.createBitmap(300,600,Bitmap.Config.ARGB_8888)
        for (y in 0 until 600) for (x in 0 until 300)
            bitmap.setPixel(x,y,if (x in 90..110 && y in 190..210) android.graphics.Color.GREEN else android.graphics.Color.BLUE)
        var density = 1f
        val transform = ImageTransform(1.5f,100f,40f,450f,900f)
        val roi = com.colorisense.app.core.model.SwabRoi(0,PointF(250f,340f),width=90f,height=120f,rotationDegrees=37f)
        compose.setContent {
            density = LocalDensity.current.density
            Canvas(Modifier.fillMaxSize().testTag("loupe")) {
                drawZoomLoupeWithShape(bitmap,PointF(275f,380f),transform,roi)
            }
        }
        val rendered = compose.onNodeWithTag("loupe").captureToImage().asAndroidBitmap()
        val cx = 275f + 145f*density
        val cy = maxOf(380f-145f*density,120f*density)
        assertEquals("Zoom must focus on ROI, not the off-centre finger",android.graphics.Color.GREEN,
            rendered.getPixel((cx+25).toInt(),cy.toInt()))
        assertEquals("Centre marker must coincide with ROI centre",android.graphics.Color.RED,
            rendered.getPixel(cx.toInt(),cy.toInt()))
    }

}
