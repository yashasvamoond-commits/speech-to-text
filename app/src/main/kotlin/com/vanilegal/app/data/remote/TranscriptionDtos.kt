package com.vanilegal.app.data.remote

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = false)
data class OpenAiTranscriptionResponse(
    @Json(name = "text") val text: String? = null,
)

@JsonClass(generateAdapter = false)
data class SarvamTranscriptionResponse(
    @Json(name = "transcript") val transcript: String? = null,
)

@JsonClass(generateAdapter = false)
data class ChatMessage(
    @Json(name = "role") val role: String,
    @Json(name = "content") val content: String,
)

@JsonClass(generateAdapter = false)
data class ChatRequest(
    @Json(name = "model") val model: String,
    @Json(name = "messages") val messages: List<ChatMessage>,
    @Json(name = "temperature") val temperature: Double = 0.0,
)

@JsonClass(generateAdapter = false)
data class ChatResponse(
    @Json(name = "choices") val choices: List<ChatChoice>? = null,
)

@JsonClass(generateAdapter = false)
data class ChatChoice(
    @Json(name = "message") val message: ChatMessage? = null,
)

@JsonClass(generateAdapter = false)
data class GeminiRequest(
    @Json(name = "systemInstruction") val systemInstruction: GeminiContent? = null,
    @Json(name = "contents") val contents: List<GeminiContent>,
    @Json(name = "generationConfig") val generationConfig: GeminiGenerationConfig,
)

@JsonClass(generateAdapter = false)
data class GeminiContent(
    @Json(name = "parts") val parts: List<GeminiPart>,
    @Json(name = "role") val role: String? = null,
)

@JsonClass(generateAdapter = false)
data class GeminiPart(
    @Json(name = "text") val text: String,
)

@JsonClass(generateAdapter = false)
data class GeminiGenerationConfig(
    @Json(name = "temperature") val temperature: Double = 0.0,
    @Json(name = "topP") val topP: Double = 1.0,
    @Json(name = "maxOutputTokens") val maxOutputTokens: Int = 8_192,
    @Json(name = "responseMimeType") val responseMimeType: String = "text/plain",
)

@JsonClass(generateAdapter = false)
data class GeminiResponse(
    @Json(name = "candidates") val candidates: List<GeminiCandidate>? = null,
)

@JsonClass(generateAdapter = false)
data class GeminiCandidate(
    @Json(name = "content") val content: GeminiContent? = null,
)
