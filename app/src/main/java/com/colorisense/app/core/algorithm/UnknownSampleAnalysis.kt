package com.colorisense.app.core.algorithm
import com.colorisense.app.core.model.*
import com.colorisense.app.data.local.CalibrationSnapshot
object UnknownSampleAnalysis {
    data class Result(val concentration:Double?,val response:Double?,val status:String)
    fun predict(snapshot:CalibrationSnapshot,stats:PixelStatistics):Result {
        val exploratory=estimateForCheck(snapshot,stats)
        if(exploratory.concentration==null)return exploratory
        val block=com.colorisense.app.core.diagnostics.ValidationReview.quantitativeBlock(snapshot)
        if(block!=null)return Result(null,exploratory.response,block)
        val loq=snapshot.regressions.first{it.feature==snapshot.selectedFeature}.loq!!
        if(exploratory.concentration<loq)return Result(null,exploratory.response,"Dưới LOQ; không báo cáo nồng độ định lượng")
        val checked=com.colorisense.app.core.diagnostics.ValidationReview.evaluate(snapshot).levels
        if(exploratory.concentration !in checked.minOf{it.expected}..checked.maxOf{it.expected})
            return Result(null,exploratory.response,"Ngoài khoảng nồng độ đã kiểm tra độc lập; không báo cáo định lượng")
        return exploratory.copy(status="Trong dải và đạt tiêu chí kiểm tra đã nhập; cần duyệt quy trình thực nghiệm của lab")
    }
    fun estimateForCheck(snapshot:CalibrationSnapshot,stats:PixelStatistics,allowOutsideForCheck:Boolean=false):Result {
        val fit=snapshot.regressions.firstOrNull{it.feature==snapshot.selectedFeature}
            ?:return Result(null,null,"Thiếu đường chuẩn")
        if(fit.methodVersion!=2 || !fit.isValid || !fit.rSquared.isFinite() || fit.points.map{it.first}.distinct().size<3)
            return Result(null,null,"Cần đường chuẩn phương pháp hiện tại với ít nhất 3 mức nồng độ và R² xác định")
        if(!stats.isUsable)return Result(null,null,"Vùng đo không hợp lệ")
        val response=stats.getFeatureValue(fit.feature,RegressionEngine.blankReference(snapshot.samples))
        if(!response.isFinite())return Result(null,null,"Thiếu tín hiệu hoặc mẫu trắng tham chiếu hợp lệ")
        val estimate=fit.predict(response)?:return Result(null,response,"Không suy ngược được nồng độ")
        val low=fit.points.minOf{it.first};val high=fit.points.maxOf{it.first}
        if(estimate !in low..high)return Result(if(allowOutsideForCheck)estimate else null,response,"Ngoài dải đường chuẩn; chỉ giữ số chẩn đoán cho kiểm tra, không báo cáo định lượng")
        return Result(estimate,response,"Ước tính trong dải; cần xác nhận bằng mẫu kiểm tra độc lập")
    }
}
