package com.colorisense.app.core.diagnostics

import com.colorisense.app.core.model.*
import kotlin.math.*

object ResearchQuality {
    fun review(samples: List<Pair<SwabRoi,PixelStatistics>>, reg: RegressionResult?, width: Int, height: Int, excludeBlank: Boolean): List<String> {
        val notes = mutableListOf<String>()
        val fit = samples.filter { !excludeBlank || (!it.first.isBlank && it.first.concentration > 0) }
        val levels = (reg?.points?.map { it.first } ?: fit.map { it.first.concentration }).distinct().size
        if (levels < 2) notes += "Chưa đủ 2 mức nồng độ khác nhau để diễn giải đường chuẩn."
        else if (levels < 3) notes += "Chỉ có 2 mức nồng độ: R² cao chưa đủ đánh giá độ tuyến tính."
        if (samples.none { it.first.isBlank || it.first.concentration == 0.0 })
            notes += "Không có mẫu trắng; không thể xác định LOD/LOQ theo phương pháp mới."
        if (reg != null && abs(reg.slope) <= 1e-12)
            notes += "Độ dốc gần 0: không thể suy ngược nồng độ hoặc xác định LOD/LOQ."
        reg?.let { notes += it.limitDescription; if (!it.isValid) notes += "Không lập được đường chuẩn: ${it.statusDescription}." }
        reg?.let{r->
            val loq=r.loq;val lod=r.lod;val low=r.points.minOfOrNull{it.first};val high=r.points.maxOfOrNull{it.first}
            if(loq!=null && high!=null && loq>high)notes+="LOQ vượt đầu trên dải chuẩn: chưa có dải định lượng phù hợp."
            else if(loq!=null && low!=null && loq>low)notes+="Phần dải dưới LOQ không dùng báo cáo nồng độ định lượng."
            if(lod!=null && loq!=null && lod>loq)notes+="LOD lớn hơn LOQ: kiểm tra lại dữ liệu và mô hình."
        }
        samples.forEach { (r,s) ->
            val a = Math.toRadians(r.rotationDegrees.toDouble())
            val ex = sqrt((r.width*cos(a)).pow(2)+(r.height*sin(a)).pow(2))/2
            val ey = sqrt((r.width*sin(a)).pow(2)+(r.height*cos(a)).pow(2))/2
            if (r.center.x-ex < 0 || r.center.y-ey < 0 || r.center.x+ex >= width || r.center.y+ey >= height)
                notes += "Vùng #${r.id+1}: elip vượt mép ảnh; chỉ phần nằm trong ảnh được lấy mẫu."
            if (s.validPixelCount > s.totalPixelCount)
                notes += "Vùng #${r.id+1}: core đã dùng vùng gốc thay cho vùng co nhỏ; kiểm tra chói/tối và kích thước ROI."
            if (!s.isUsable) notes += "Vùng #${r.id+1}: số liệu không hợp lệ; hãy chọn lại ROI hoặc chụp lại ảnh."
            if (s.validPixelCount < 8) notes += "Vùng #${r.id+1}: ít hơn 8 pixel đo được."
            if (s.glareRatio > 0) notes += "Vùng #${r.id+1}: %.1f%% pixel chói trong vùng kiểm tra.".format(s.glareRatio*100)
        }
        return notes
    }
    fun residuals(reg: RegressionResult): List<Triple<Double,Double,Double>> = (if(reg.isValid) reg.points else emptyList()).map { (x,y) -> Triple(x,y, y-(reg.slope*x+reg.intercept)) }
    fun rmse(reg: RegressionResult): Double? = reg.points.takeIf { reg.isValid && it.isNotEmpty() }?.let {
        sqrt(residuals(reg).sumOf { p -> p.third*p.third }/it.size)
    }
}
