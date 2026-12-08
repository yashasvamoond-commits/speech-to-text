package com.vanilegal.app.di

import android.content.Context
import com.vanilegal.app.data.TranscriptionRepository
import com.vanilegal.app.data.preferences.SettingsRepository
import java.io.File

/** Small manual DI graph; easy to replace with Hilt without changing feature code. */
class AppContainer(context: Context) {

    val settingsRepository = SettingsRepository(context.applicationContext)
    private val networkModule = NetworkModule()

    val transcriptionRepository = TranscriptionRepository(
        settings = { settingsRepository.settings.value },
        network = networkModule,
    )

    val dictationCacheDir: File = File(context.applicationContext.cacheDir, "dictation_cache")
}
