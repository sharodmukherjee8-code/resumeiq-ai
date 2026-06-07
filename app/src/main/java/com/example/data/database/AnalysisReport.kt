package com.example.data.database

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "analysis_reports")
data class AnalysisReport(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val resumeFileName: String,
    val jobDescription: String,
    val timestamp: Long = System.currentTimeMillis(),
    val matchPercentage: Int,
    val matchingSkills: String, // newline-separated lists
    val missingSkills: String,
    val strengths: String,
    val weakAreas: String,
    val suggestions: String,
    val recommendation: String
) {
    fun getMatchingSkillsList(): List<String> = matchingSkills.deserializeToList()
    fun getMissingSkillsList(): List<String> = missingSkills.deserializeToList()
    fun getStrengthsList(): List<String> = strengths.deserializeToList()
    fun getWeakAreasList(): List<String> = weakAreas.deserializeToList()
    fun getSuggestionsList(): List<String> = suggestions.deserializeToList()

    companion object {
        fun String.deserializeToList(): List<String> {
            return if (this.trim().isEmpty()) {
                emptyList()
            } else {
                this.split("\n").map { it.trim() }.filter { it.isNotEmpty() }
            }
        }

        fun List<String>.serializeToString(): String {
            return this.filter { it.trim().isNotEmpty() }.joinToString("\n") { it.trim().replace("\n", " ") }
        }
    }
}
