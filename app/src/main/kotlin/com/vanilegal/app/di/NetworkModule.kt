package com.vanilegal.app.di

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import com.vanilegal.app.BuildConfig
import com.vanilegal.app.data.model.LlmProvider
import com.vanilegal.app.data.model.SttProvider
import com.vanilegal.app.data.remote.ChatApi
import com.vanilegal.app.data.remote.GeminiApi
import com.vanilegal.app.data.remote.SttApi
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/** Builds bounded Retrofit clients without putting credentials in URLs or logs. */
class NetworkModule {

    private val moshi: Moshi = Moshi.Builder()
        .add(KotlinJsonAdapterFactory())
        .build()

    private val client: OkHttpClient by lazy {
        val logging = HttpLoggingInterceptor().apply {
            level = if (BuildConfig.DEBUG) {
                HttpLoggingInterceptor.Level.BASIC
            } else {
                HttpLoggingInterceptor.Level.NONE
            }
            redactHeader("Authorization")
            redactHeader("api-subscription-key")
            redactHeader("x-goog-api-key")
        }
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(150, TimeUnit.SECONDS)
            .writeTimeout(150, TimeUnit.SECONDS)
            .callTimeout(210, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .addInterceptor(logging)
            .build()
    }

    private val retrofitCache = ConcurrentHashMap<String, Retrofit>()

    private fun retrofit(baseUrl: String): Retrofit = retrofitCache.getOrPut(baseUrl) {
        Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
    }

    fun sttApi(provider: SttProvider): SttApi {
        val baseUrl = when (provider) {
            SttProvider.GROQ -> "https://api.groq.com/openai/v1/"
            SttProvider.OPENAI -> "https://api.openai.com/v1/"
            SttProvider.SARVAM -> "https://api.sarvam.ai/"
        }
        return retrofit(baseUrl).create(SttApi::class.java)
    }

    fun chatApi(provider: LlmProvider): ChatApi {
        val baseUrl = when (provider) {
            LlmProvider.GROQ -> "https://api.groq.com/openai/v1/"
            LlmProvider.OPENAI -> "https://api.openai.com/v1/"
            LlmProvider.GEMINI -> error("Gemini uses GeminiApi")
        }
        return retrofit(baseUrl).create(ChatApi::class.java)
    }

    fun geminiApi(): GeminiApi =
        retrofit("https://generativelanguage.googleapis.com/v1beta/")
            .create(GeminiApi::class.java)
}
