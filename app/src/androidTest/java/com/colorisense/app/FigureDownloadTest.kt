package com.colorisense.app
import android.content.Context
import android.graphics.BitmapFactory
import android.provider.MediaStore
import androidx.test.core.app.ApplicationProvider
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.colorisense.app.presentation.dashboard.DownloadableChart
import com.github.mikephil.charting.charts.LineChart
import com.github.mikephil.charting.data.*
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.*
class FigureDownloadTest {
 @get:Rule val compose = createComposeRule()
 @Test fun downloadButtonWritesReadablePng() {
  val context=ApplicationProvider.getApplicationContext<Context>()
  val start=System.currentTimeMillis()
  compose.setContent {
   DownloadableChart(title="Figure download test",details="y = 2x + 1",factory={LineChart(it)},update={it.data=LineData(LineDataSet(listOf(Entry(1f,3f),Entry(2f,5f)),"Measured"))},modifier=Modifier.fillMaxWidth().height(260.dp))
  }
  compose.waitForIdle()
  compose.onNodeWithContentDescription("Tải figure PNG").performClick()
  var uri:android.net.Uri?=null
  compose.waitUntil(15000) {
   context.contentResolver.query(MediaStore.Downloads.EXTERNAL_CONTENT_URI,arrayOf("_id","_display_name","is_pending"),"_display_name LIKE ?",arrayOf("ColoriSense_%"),"_id DESC")?.use { c ->
    while(c.moveToNext()) {
     val name=c.getString(1)
     val stamp=name.removePrefix("ColoriSense_").substringBefore('_').toLongOrNull()?:0
     if(stamp>=start && c.getInt(2)==0){uri=android.content.ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI,c.getLong(0));break}
    }
   }
   uri!=null
  }
  try {
   val bitmap=context.contentResolver.openInputStream(uri!!)!!.use{BitmapFactory.decodeStream(it)}
   assertNotNull(bitmap);assertTrue(bitmap.width>500);assertTrue(bitmap.height>500)
   assertEquals(android.graphics.Color.WHITE,bitmap.getPixel(0,0))
   bitmap.recycle()
  } finally {context.contentResolver.delete(uri!!,null,null)}
 }
}
