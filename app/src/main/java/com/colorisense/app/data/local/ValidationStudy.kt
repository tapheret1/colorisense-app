package com.colorisense.app.data.local

data class ValidationCriteria(val maxBiasPercent:Double?=null,val maxRsdPercent:Double?=null)
data class CheckRecord(val label:String,val expected:Double,val predicted:Double,val response:Double,
    val fingerprint:String,val evidenceKey:String,val imageFileName:String,val measurementJson:String,
    val independent:Boolean,val measuredAt:Long=System.currentTimeMillis())
data class ValidationStudy(val criteria:ValidationCriteria=ValidationCriteria(),val checks:List<CheckRecord> = emptyList())
