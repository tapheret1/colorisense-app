package com.colorisense.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "calibrations")
data class CalibrationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val targetAnalyte: String = "Thiram",
    val featureName: String,
    val slope: Double?,
    val intercept: Double?,
    val rSquared: Double?,
    val lod: Double?,
    val loq: Double?,
    val createdAt: Long = System.currentTimeMillis(),
    @ColumnInfo(defaultValue = "NULL") val snapshotJson: String? = null,
    @ColumnInfo(defaultValue = "NULL") val imageFileName: String? = null,
    @ColumnInfo(defaultValue = "NULL") val deletedAt: Long? = null
)
