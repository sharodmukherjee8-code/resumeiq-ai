package com.example.data.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AnalysisReportDao {
    @Query("SELECT * FROM analysis_reports ORDER BY timestamp DESC")
    fun getAllReports(): Flow<List<AnalysisReport>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReport(report: AnalysisReport): Long

    @Query("DELETE FROM analysis_reports WHERE id = :id")
    suspend fun deleteReportById(id: Long)

    @Query("DELETE FROM analysis_reports")
    suspend fun clearAllReports()
}
