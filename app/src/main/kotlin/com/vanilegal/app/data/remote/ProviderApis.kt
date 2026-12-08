package com.vanilegal.app.data.remote

import okhttp3.MultipartBody
import okhttp3.RequestBody
import retrofit2.http.Header
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part

interface SttApi {
    @Multipart
    @POST("audio/transcriptions")
    suspend fun transcribeWhisper(
        @Header("Authorization") authorization: String,
        @Part("model") model: RequestBody,
        @Part("file") audio: MultipartBody.Part,
        @Part("response_format") responseFormat: RequestBody,
        @Part("language") language: RequestBody?,
        @Part("temperature") temperature: RequestBody,
        @Part("prompt") prompt: RequestBody,
    ): OpenAiTranscriptionResponse

    @Multipart
    @POST("speech-to-text")
    suspend fun transcribeSarvam(
        @Header("api-subscription-key") apiKey: String,
        @Part("model") model: RequestBody,
        @Part("language_code") languageCode: RequestBody,
        @Part("file") audio: MultipartBody.Part,
        @Part("with_timestamps") withTimestamps: RequestBody,
    ): SarvamTranscriptionResponse
}

interface ChatApi {
    @POST("chat/completions")
    suspend fun refine(
        @Header("Authorization") authorization: String,
        @retrofit2.http.Body request: ChatRequest,
    ): ChatResponse
}

interface GeminiApi {
    @POST("models/gemini-2.5-flash:generateContent")
    suspend fun refine(
        @Header("x-goog-api-key") apiKey: String,
        @retrofit2.http.Body request: GeminiRequest,
    ): GeminiResponse
}
