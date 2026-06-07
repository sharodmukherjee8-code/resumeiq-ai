package com.example.data.repository

import com.example.BuildConfig
import com.example.data.api.AtsReportJson
import com.example.data.api.Content
import com.example.data.api.GenerateContentRequest
import com.example.data.api.GenerationConfig
import com.example.data.api.InlineData
import com.example.data.api.Part
import com.example.data.api.RetrofitClient
import com.example.data.database.AnalysisReport
import com.example.data.database.AnalysisReportDao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class AnalysisRepository(private val dao: AnalysisReportDao) {

    val allReports: Flow<List<AnalysisReport>> = dao.getAllReports()

    suspend fun insertReport(report: AnalysisReport): Long = withContext(Dispatchers.IO) {
        dao.insertReport(report)
    }

    suspend fun deleteReport(id: Long) = withContext(Dispatchers.IO) {
        dao.deleteReportById(id)
    }

    suspend fun clearAllReports() = withContext(Dispatchers.IO) {
        dao.clearAllReports()
    }

    suspend fun analyzeResume(
        pdfBase64: String,
        jobDescription: String
    ): AtsReportJson = withContext(Dispatchers.IO) {
        val apiKey = BuildConfig.GEMINI_API_KEY
        if (apiKey.isEmpty() || apiKey == "MY_GEMINI_API_KEY") {
            throw IllegalStateException("Gemini API Key is placeholder or empty. Please enter your API Key in the AI Studio Secrets panel.")
        }

        val promptText = """
            Please analyze the attached PDF Resume and compare it against the following Job Description.
            
            JOB DESCRIPTION:
            $jobDescription
            
            Perform a rigorous recruiter-level Applicant Tracking System (ATS) parsing. Determine concrete match percentages, matching skills, missing skills, general strengths, weak points, and specific action steps for freshers or students.
        """.trimIndent()

        val systemInstructionText = """
            You are an expert recruitment ATS and Resume Analyzer platform. Compare the candidate's resume PDF (provided as inlineData) against the job description text.
            Analyze with high professional accuracy, and provide structural insights useful for freshers, students, and entry-level coders.
            
            You MUST return a JSON object that adheres strictly to this schema:
            {
              "matchPercentage": Int (value between 0 and 100),
              "matchingSkills": ["Skill A", "Skill B", ...],
              "missingSkills": ["Skill X", "Skill Y", ...],
              "strengths": ["Strength A", "Strength B", ...],
              "weakAreas": ["Weakness A", "Weakness B", ...],
              "suggestions": ["Suggestion A", "Suggestion B", ...],
              "recommendation": "Recruiter-style final hiring recommendation in 2 to 3 sentences."
            }
            Important: Ensure to reply with ONLY the raw JSON format. NEVER wrap the response in markdown code blocks like ```json ... ```. Do not add preamble or trailing notes.
        """.trimIndent()

        val request = GenerateContentRequest(
            contents = listOf(
                Content(
                    parts = listOf(
                        Part(inlineData = InlineData(mimeType = "application/pdf", data = pdfBase64)),
                        Part(text = promptText)
                    )
                )
            ),
            generationConfig = GenerationConfig(
                temperature = 0.4,
                responseMimeType = "application/json"
            ),
            systemInstruction = Content(
                parts = listOf(
                    Part(text = systemInstructionText)
                )
            )
        )

        val response = RetrofitClient.service.generateContent(apiKey, request)
        val responseText = response.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text
            ?: throw IllegalStateException("Received an empty response from Gemini API.")

        try {
            val adapter = RetrofitClient.moshi.adapter(AtsReportJson::class.java)
            adapter.fromJson(responseText) ?: throw IllegalStateException("Failed to parse ATS response JSON.")
        } catch (e: Exception) {
            // fallback: let's try some primitive cleanups of markdown block wrappers just in case
            val cleaned = responseText
                .substringAfter("```json")
                .substringBefore("```")
                .trim()
            try {
                val adapter = RetrofitClient.moshi.adapter(AtsReportJson::class.java)
                adapter.fromJson(cleaned) ?: throw IllegalStateException("Failed to parse ATS response JSON after cleanup.")
            } catch (e2: Exception) {
                throw IllegalStateException("API parsed output error: ${e.localizedMessage}. Raw response: $responseText")
            }
        }
    }
}
