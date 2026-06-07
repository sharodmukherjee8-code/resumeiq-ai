package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.database.AnalysisReport
import com.example.data.database.AppDatabase
import com.example.data.repository.AnalysisRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface AnalysisUiState {
    object Idle : AnalysisUiState
    object Loading : AnalysisUiState
    data class Success(val report: AnalysisReport) : AnalysisUiState
    data class Error(val message: String) : AnalysisUiState
}

class ResumeIqViewModel(application: Application) : AndroidViewModel(application) {

    private val database = AppDatabase.getDatabase(application)
    private val repository = AnalysisRepository(database.analysisReportDao())

    // Historical reports list
    val reports: StateFlow<List<AnalysisReport>> = repository.allReports
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    // User inputs
    private val _jobDescription = MutableStateFlow("")
    val jobDescription = _jobDescription.asStateFlow()

    private val _pdfBase64 = MutableStateFlow<String?>(null)
    val pdfBase64 = _pdfBase64.asStateFlow()

    private val _pdfFileName = MutableStateFlow<String?>(null)
    val pdfFileName = _pdfFileName.asStateFlow()

    // Ui State for current analysis
    private val _analysisUiState = MutableStateFlow<AnalysisUiState>(AnalysisUiState.Idle)
    val analysisUiState = _analysisUiState.asStateFlow()

    // Active report details (can be either newly analyzed or selected from history)
    private val _selectedReport = MutableStateFlow<AnalysisReport?>(null)
    val selectedReport = _selectedReport.asStateFlow()

    fun setJobDescription(text: String) {
        _jobDescription.value = text
    }

    fun setPdfFile(fileName: String, base64Data: String) {
        _pdfFileName.value = fileName
        _pdfBase64.value = base64Data
        // If a state has error due to missing file, reset state to idle
        if (_analysisUiState.value is AnalysisUiState.Error) {
            _analysisUiState.value = AnalysisUiState.Idle
        }
    }

    fun clearPdf() {
        _pdfFileName.value = null
        _pdfBase64.value = null
    }

    fun selectReport(report: AnalysisReport?) {
        _selectedReport.value = report
        if (report != null) {
            // Fill input text areas for user reference if desired
            _jobDescription.value = report.jobDescription
            _pdfFileName.value = report.resumeFileName
            // Base64 isn't cached in DB, so clear active upload payload to avoid accidental runs
            _pdfBase64.value = null
            _analysisUiState.value = AnalysisUiState.Success(report)
        } else {
            _analysisUiState.value = AnalysisUiState.Idle
        }
    }

    fun deleteReport(id: Long) {
        viewModelScope.launch {
            repository.deleteReport(id)
            if (_selectedReport.value?.id == id) {
                _selectedReport.value = null
                _analysisUiState.value = AnalysisUiState.Idle
            }
        }
    }

    fun clearAllReports() {
        viewModelScope.launch {
            repository.clearAllReports()
            _selectedReport.value = null
            _analysisUiState.value = AnalysisUiState.Idle
        }
    }

    fun resetState() {
        _analysisUiState.value = AnalysisUiState.Idle
        _selectedReport.value = null
        _jobDescription.value = ""
        _pdfBase64.value = null
        _pdfFileName.value = null
    }

    fun analyzeResume() {
        val jobDescText = _jobDescription.value.trim()
        val base64Data = _pdfBase64.value
        val fileName = _pdfFileName.value ?: "resume.pdf"

        if (base64Data == null) {
            _analysisUiState.value = AnalysisUiState.Error("Please upload your PDF resume first.")
            return
        }
        if (jobDescText.isEmpty()) {
            _analysisUiState.value = AnalysisUiState.Error("Please paste a job description to match against.")
            return
        }

        _analysisUiState.value = AnalysisUiState.Loading

        viewModelScope.launch {
            try {
                val apiReport = repository.analyzeResume(base64Data, jobDescText)
                
                val dbReport = AnalysisReport(
                    resumeFileName = fileName,
                    jobDescription = jobDescText,
                    matchPercentage = apiReport.matchPercentage,
                    matchingSkills = AnalysisReport.Companion.run { apiReport.matchingSkills?.serializeToString() ?: "" },
                    missingSkills = AnalysisReport.Companion.run { apiReport.missingSkills?.serializeToString() ?: "" },
                    strengths = AnalysisReport.Companion.run { apiReport.strengths?.serializeToString() ?: "" },
                    weakAreas = AnalysisReport.Companion.run { apiReport.weakAreas?.serializeToString() ?: "" },
                    suggestions = AnalysisReport.Companion.run { apiReport.suggestions?.serializeToString() ?: "" },
                    recommendation = apiReport.recommendation ?: "N/A"
                )

                val insertedId = repository.insertReport(dbReport)
                val finalReport = dbReport.copy(id = insertedId)

                _analysisUiState.value = AnalysisUiState.Success(finalReport)
                _selectedReport.value = finalReport
            } catch (e: Exception) {
                _analysisUiState.value = AnalysisUiState.Error(e.localizedMessage ?: "An error occurred during compilation.")
            }
        }
    }
}
