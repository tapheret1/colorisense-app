package com.colorisense.app.core.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.colorisense.app.data.local.*
import java.util.zip.ZipInputStream

object CalibrationArchiveImporter {
    data class Imported(val image: Bitmap,val snapshot: CalibrationSnapshot,val evidence:Map<String,ByteArray> = emptyMap())
    fun read(context: Context, uri: Uri): Imported {
        val imported=context.contentResolver.openInputStream(uri)!!.use { read(it) }
        val names=mutableMapOf<String,String>()
        try{
            imported.evidence.forEach{(name,bytes)->
                val newName=java.util.UUID.randomUUID().toString()+".png"
                val file=CalibrationSnapshotStore.imageFile(context,newName);file.parentFile!!.mkdirs();names[name]=newName;file.writeBytes(bytes)
            }
            return imported.copy(snapshot=imported.snapshot.copy(validation=imported.snapshot.validation.copy(checks=imported.snapshot.validation.checks.map{it.copy(imageFileName=names.getValue(it.imageFileName))})))
        }catch(e:Exception){names.values.forEach{CalibrationSnapshotStore.imageFile(context,it).delete()};throw e}
    }
    fun read(input: java.io.InputStream): Imported {
        val evidence=mutableMapOf<String,ByteArray>()
        var image:ByteArray?=null;var json:ByteArray?=null;var total=0L
        ZipInputStream(input).use { zip ->
            while(true) {
                val e=zip.nextEntry?:break
                require(e.name!="original.png" || image==null){"Trùng ảnh trong ZIP"}
                require(e.name!="analysis.json" || json==null){"Trùng dữ liệu trong ZIP"}
                val buffer=java.io.ByteArrayOutputStream();val bytes=ByteArray(8192)
                while(true) {
                    val n=zip.read(bytes);if(n<0)break
                    total+=n;require(total<=100L*1024*1024){"ZIP giải nén vượt 100 MB"}
                    if(e.name=="original.png" || e.name=="analysis.json" || e.name.startsWith("check_images/")) {
                        require(e.name!="analysis.json" || buffer.size()+n<=8*1024*1024){"Dữ liệu JSON quá lớn"}
                        buffer.write(bytes,0,n)
                    }
                }
                when(e.name){"original.png"->image=buffer.toByteArray();"analysis.json"->json=buffer.toByteArray()}
                if(e.name.startsWith("check_images/") && !e.isDirectory){
                    val name=e.name.removePrefix("check_images/")
                    require(name==java.io.File(name).name && name.isNotBlank() && !evidence.containsKey(name)){"Tên ảnh kiểm tra không hợp lệ hoặc trùng"}
                    evidence[name]=buffer.toByteArray()
                }
                zip.closeEntry()
            }
        }
        require(image!=null && json!=null){"ZIP phải chứa original.png và analysis.json"}
        val data=CalibrationSnapshotStore.decode(String(json!!,Charsets.UTF_8))
        require(data.samples.size in 1..1000 && data.samples.map{it.first.id}.distinct().size==data.samples.size){"Danh sách vùng mẫu không hợp lệ"}
        require(data.regressions.any{it.feature==data.selectedFeature}){"Thiếu chỉ số đã chọn"}
        require(data.fitMin==null || data.fitMin>=0);require(data.fitMax==null || data.fitMax>=0)
        require(data.fitMin==null || data.fitMax==null || data.fitMin<=data.fitMax)
        require(data.samples.all{(r,s)->r.concentration.isFinite() && r.concentration>=0 && r.width.isFinite() && r.width>0 && r.height.isFinite() && r.height>0 && r.center.x.isFinite() && r.center.y.isFinite() && r.rotationDegrees.isFinite() && s.validPixelCount>=0 && s.totalPixelCount>=0}){"Thông số vùng mẫu không hợp lệ"}
        require(data.regressions.all{it.points.all{(x,y)->x.isFinite() && y.isFinite() && x>=0}}){"Điểm hồi quy không hợp lệ"}
        require(data.validation.checks.all{it.expected.isFinite() && it.expected>0 && it.predicted.isFinite() && it.response.isFinite() && it.imageFileName==java.io.File(it.imageFileName).name && evidence.containsKey(it.imageFileName)}){"Thiếu ảnh hoặc dữ liệu kiểm tra không hợp lệ"}
        evidence.values.forEach{bytes->val b=BitmapFactory.Options().apply{inJustDecodeBounds=true};BitmapFactory.decodeByteArray(bytes,0,bytes.size,b);require(b.outWidth>0 && b.outHeight>0 && b.outWidth.toLong()*b.outHeight<=24_000_000){"Ảnh kiểm tra không hợp lệ"}}
        val bounds=BitmapFactory.Options().apply{inJustDecodeBounds=true}
        BitmapFactory.decodeByteArray(image!!,0,image!!.size,bounds)
        require(bounds.outWidth>0 && bounds.outHeight>0 && bounds.outWidth.toLong()*bounds.outHeight<=24_000_000){"Ảnh không hợp lệ hoặc vượt 24 megapixel"}
        require(data.samples.all{(r,s)->r.center.x>=0 && r.center.x<bounds.outWidth && r.center.y>=0 && r.center.y<bounds.outHeight && (s.samplingStatus!="VALID" || s.isUsable)}){"Tâm ROI ngoài ảnh hoặc thống kê đánh dấu hợp lệ nhưng không hợp lệ"}
        val bitmap=requireNotNull(BitmapFactory.decodeByteArray(image!!,0,image!!.size)){"Không đọc được ảnh"}
        // Restores recorded measurements; intentionally does not recompute or write a database row.
        return Imported(bitmap,data,evidence)
    }
}
