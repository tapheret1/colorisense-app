package com.colorisense.app.data.local.dao

import androidx.room.*
import com.colorisense.app.data.local.entity.CalibrationEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CalibrationDao {

    @Query("SELECT * FROM calibrations ORDER BY createdAt DESC")
    fun getAllCalibrations(): Flow<List<CalibrationEntity>>

    @Query("SELECT * FROM calibrations WHERE id = :id LIMIT 1")
    suspend fun getCalibrationById(id: Long): CalibrationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCalibration(calibration: CalibrationEntity): Long

    @Delete
    suspend fun deleteCalibration(calibration: CalibrationEntity)
}
