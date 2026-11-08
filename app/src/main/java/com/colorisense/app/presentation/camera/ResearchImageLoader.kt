package com.colorisense.app.presentation.camera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import java.io.InputStream

/** Preserve pixel resolution; normalize EXIF orientation identically for camera/gallery. */
object ResearchImageLoader {
    fun load(context: Context, uri: Uri): Bitmap = decode {
        context.contentResolver.openInputStream(uri) ?: error("Không mở được ảnh. Hãy chọn lại ảnh.")
    }
    fun decode(open: () -> InputStream): Bitmap {
        val orientation = open().use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION,1) }
        val bitmap = open().use { BitmapFactory.decodeStream(it) }
            ?: error("Không đọc được định dạng ảnh. Hãy dùng JPEG hoặc PNG.")
        val matrix = Matrix()
        when (orientation) {
            2 -> matrix.setScale(-1f,1f)
            3 -> matrix.setRotate(180f)
            4 -> matrix.setScale(1f,-1f)
            5 -> { matrix.setRotate(90f); matrix.postScale(-1f,1f) }
            6 -> matrix.setRotate(90f)
            7 -> { matrix.setRotate(-90f); matrix.postScale(-1f,1f) }
            8 -> matrix.setRotate(-90f)
        }
        return if (matrix.isIdentity) bitmap else Bitmap.createBitmap(bitmap,0,0,bitmap.width,bitmap.height,matrix,true)
    }
}
