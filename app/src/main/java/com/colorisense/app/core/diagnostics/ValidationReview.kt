package com.colorisense.app.core.diagnostics
import com.colorisense.app.data.local.*
import kotlin.math.*
object ValidationReview {
    data class Level(val expected:Double,val count:Int,val mean:Double,val sd:Double?,val rsd:Double?,val bias:Double)
    data class Report(val passed:Boolean,val reasons:List<String>,val levels:List<Level>,val staleCount:Int=0)
    fun fingerprint(snapshot:CalibrationSnapshot):String {
        val data=CalibrationSnapshotStore.encode(snapshot.copy(validation=ValidationStudy())).toByteArray(Charsets.UTF_8)
        return java.security.MessageDigest.getInstance("SHA-256").digest(data).joinToString(""){"%02x".format(it)}
    }
    fun evaluate(snapshot:CalibrationSnapshot):Report {
        val study=snapshot.validation;val reasons=mutableListOf<String>();val key=fingerprint(snapshot)
        val current=study.checks.filter{it.fingerprint==key}
        val criteria=study.criteria
        if(criteria.maxBiasPercent==null || !criteria.maxBiasPercent.isFinite() || criteria.maxBiasPercent<=0 || criteria.maxRsdPercent==null || !criteria.maxRsdPercent.isFinite() || criteria.maxRsdPercent<=0)
            reasons+="Lab chưa đặt ngưỡng sai lệch (%) và RSD (%)."
        if(current.any{!it.independent})reasons+="Có mẫu chưa được xác nhận chuẩn bị độc lập với tập lập đường chuẩn."
        if(current.map{it.evidenceKey}.distinct().size!=current.size)reasons+="Lặp lại cùng bằng chứng ảnh và ROI; không tính là mẫu lặp mới."
        val fit=snapshot.regressions.firstOrNull{it.feature==snapshot.selectedFeature}
        val valid=current.filter{r->
            val inverse=fit?.predict(r.response)
            r.expected.isFinite() && r.expected>0 && r.predicted.isFinite() && r.response.isFinite() && inverse!=null && near(inverse,r.predicted)
        }
        if(valid.size!=current.size)reasons+="Có số liệu kiểm tra không hợp lệ hoặc nồng độ không khớp đáp ứng và đường chuẩn."
        val levels=valid.groupBy{it.expected}.toSortedMap().map{(expected,records)->
            val values=records.map{it.predicted};val mean=values.average()
            val sd=if(values.size>1)sqrt(values.sumOf{(it-mean).pow(2)}/(values.size-1))else null
            val rsd=if(mean>0)sd?.let{it/mean*100}else null
            Level(expected,values.size,mean,sd,rsd,(mean-expected)/expected*100)
        }
        if(levels.size<3)reasons+="Cần ít nhất 3 mức mẫu kiểm tra độc lập trong dải, mỗi mức ít nhất 3 mẫu (điều kiện tối thiểu của app)."
        if(levels.any{it.count<3})reasons+="Có mức kiểm tra chưa đủ 3 mẫu độc lập."
        val low=fit?.points?.minOfOrNull{it.first};val high=fit?.points?.maxOfOrNull{it.first}
        if(low==null || high==null || levels.any{it.expected !in low..high} || valid.any{it.predicted !in low..high})reasons+="Mức kiểm tra nằm ngoài dải đường chuẩn hoặc chưa có dải hợp lệ."
        if(fit?.loq!=null && levels.count{it.expected>=fit.loq}<3)reasons+="Cần ít nhất 3 mức kiểm tra ở từ LOQ trở lên để xác nhận phần dải định lượng."
        if(criteria.maxBiasPercent!=null && levels.any{!it.bias.isFinite() || abs(it.bias)>criteria.maxBiasPercent})reasons+="Sai lệch trung bình có mức vượt ngưỡng lab."
        if(criteria.maxRsdPercent!=null && levels.any{it.rsd==null || !it.rsd.isFinite() || it.rsd>criteria.maxRsdPercent})reasons+="RSD giữa các mẫu kiểm tra không xác định hoặc vượt ngưỡng lab."
        return Report(reasons.isEmpty(),reasons,levels,study.checks.size-current.size)
    }
    private fun near(a:Double,b:Double):Boolean = a.isFinite() && b.isFinite() && abs(a-b)<=1e-9*maxOf(abs(a),abs(b),1e-300)
    fun quantitativeBlock(snapshot:CalibrationSnapshot):String? {
        val fit=snapshot.regressions.firstOrNull{it.feature==snapshot.selectedFeature}?:return "Thiếu đường chuẩn"
        if(fit.methodVersion!=2 || !fit.isValid || !fit.rSquared.isFinite() || fit.points.map{it.first}.distinct().size<3)return "Đường chuẩn không đủ điều kiện: cần phương pháp hiện tại và ít nhất 3 mức nồng độ"
        val lod=fit.lod;val loq=fit.loq;val high=fit.points.maxOf{it.first}
        if(lod==null || loq==null || !lod.isFinite() || !loq.isFinite() || lod<0 || loq<=0 || lod>loq)return "Chưa có LOD/LOQ hợp lệ để xác định dải định lượng"
        if(loq>high)return "LOQ vượt đầu trên dải đường chuẩn; chưa có dải định lượng phù hợp"
        val selected=snapshot.samples.filter{(r,_)->r.isBlank || r.concentration==0.0 || ((snapshot.fitMin==null || r.concentration>=snapshot.fitMin) && (snapshot.fitMax==null || r.concentration<=snapshot.fitMax))}
        val recomputed=com.colorisense.app.core.algorithm.RegressionEngine.computeRegression(selected,fit.feature,snapshot.excludeBlank)
        if(!recomputed.isValid || !near(fit.slope,recomputed.slope) || !near(fit.intercept,recomputed.intercept) ||
            !near(fit.rSquared,recomputed.rSquared) || fit.points.size!=recomputed.points.size ||
            fit.points.zip(recomputed.points).any{(a,b)->!near(a.first,b.first) || !near(a.second,b.second)})
            return "Đường chuẩn đã lưu không khớp đáp ứng mẫu gốc và dải hồi quy"
        val sigma=fit.sigma
        if(fit.sigmaSource!="BLANK_ROI_SD" || fit.blankCount<3 || sigma==null || !sigma.isFinite() || sigma<=0 || abs(fit.slope)<=1e-12)
            return "LOD/LOQ chưa có nguồn biến thiên blank hợp lệ"
        val reference=com.colorisense.app.core.algorithm.RegressionEngine.blankReference(snapshot.samples)
        val blanks=snapshot.samples.filter{(r,s)->(r.isBlank || r.concentration==0.0) && s.isUsable}.map{it.second.getFeatureValue(fit.feature,reference)}.filter{it.isFinite()}
        if(blanks.size!=fit.blankCount || blanks.size<3)return "Số blank lưu trong mô hình không khớp dữ liệu gốc"
        val mean=blanks.average();val measuredSigma=sqrt(blanks.sumOf{(it-mean).pow(2)}/(blanks.size-1))
        if(!near(sigma,measuredSigma) || !near(lod,3.3*sigma/abs(fit.slope)) || !near(loq,10*sigma/abs(fit.slope)))
            return "LOD/LOQ hoặc sigma không khớp dữ liệu blank và độ dốc đã lưu"

        val review=evaluate(snapshot)
        if(!review.passed)return "Chưa đạt kiểm tra mẫu độc lập: "+review.reasons.first()
        return null
    }
}
