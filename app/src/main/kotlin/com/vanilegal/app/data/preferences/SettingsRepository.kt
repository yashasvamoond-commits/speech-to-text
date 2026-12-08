package com.vanilegal.app.data.preferences

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.vanilegal.app.core.LegalLexicon
import com.vanilegal.app.data.model.AppSettings
import com.vanilegal.app.data.model.DictationMode
import com.vanilegal.app.data.model.LlmProvider
import com.vanilegal.app.data.model.SttProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Stores all preferences, including API keys, in EncryptedSharedPreferences.
 *
 * If the Android Keystore cannot be used, the repository fails closed for secrets: it keeps
 * defaults in memory and exposes [storageError] instead of downgrading to plain text storage.
 */
class SettingsRepository(context: Context) {

    private val lock = Any()
    private val preferences = runCatching {
        val masterKey = MasterKey.Builder(context.applicationContext)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context.applicationContext,
            FILE_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }.getOrNull()

    private val _storageError = MutableStateFlow(preferences == null)
    val storageError: StateFlow<Boolean> = _storageError.asStateFlow()

    private val _settings = MutableStateFlow(readSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    fun update(transform: (AppSettings) -> AppSettings) {
        synchronized(lock) {
            val next = transform(_settings.value).normalized()
            _settings.value = next
            val editor = preferences?.edit() ?: return
            editor.putString(KEY_MODE, next.mode.name)
            editor.putString(KEY_STT_PROVIDER, next.sttProvider.name)
            editor.putString(KEY_LLM_PROVIDER, next.llmProvider.name)
            editor.putInt(KEY_SENSITIVITY, next.sensitivity)
            editor.putBoolean(KEY_AUTO_STOP, next.autoStopEnabled)
            editor.putLong(KEY_SILENCE_MS, next.silenceDurationMs)
            editor.putBoolean(KEY_AUTO_PASTE, next.autoPasteFallback)
            editor.putBoolean(KEY_LEGAL_REFINEMENT, next.legalRefinementEnabled)
            editor.putString(KEY_GROQ_KEY, next.groqApiKey)
            editor.putString(KEY_OPENAI_KEY, next.openAiApiKey)
            editor.putString(KEY_SARVAM_KEY, next.sarvamApiKey)
            editor.putString(KEY_GEMINI_KEY, next.geminiApiKey)
            editor.putString(KEY_CUSTOM_TERMS, next.customTerms)
            editor.apply()
        }
    }

    fun saveApiKey(key: String, transform: (AppSettings, String) -> AppSettings) {
        update { current -> transform(current, key.trim()) }
    }

    private fun readSettings(): AppSettings {
        val prefs = preferences ?: return AppSettings()
        return AppSettings(
            mode = prefs.getString(KEY_MODE, null).toEnum(DictationMode.entries, DictationMode.COURT_HINDI),
            sttProvider = prefs.getString(KEY_STT_PROVIDER, null)
                .toEnum(SttProvider.entries, SttProvider.GROQ),
            llmProvider = prefs.getString(KEY_LLM_PROVIDER, null)
                .toEnum(LlmProvider.entries, LlmProvider.GROQ),
            sensitivity = prefs.getInt(KEY_SENSITIVITY, 65).coerceIn(0, 100),
            autoStopEnabled = prefs.getBoolean(KEY_AUTO_STOP, true),
            silenceDurationMs = prefs.getLong(KEY_SILENCE_MS, 2_500L).coerceIn(1_000L, 10_000L),
            autoPasteFallback = prefs.getBoolean(KEY_AUTO_PASTE, true),
            legalRefinementEnabled = prefs.getBoolean(KEY_LEGAL_REFINEMENT, true),
            groqApiKey = prefs.getString(KEY_GROQ_KEY, "").orEmpty(),
            openAiApiKey = prefs.getString(KEY_OPENAI_KEY, "").orEmpty(),
            sarvamApiKey = prefs.getString(KEY_SARVAM_KEY, "").orEmpty(),
            geminiApiKey = prefs.getString(KEY_GEMINI_KEY, "").orEmpty(),
            customTerms = prefs.getString(KEY_CUSTOM_TERMS, "").orEmpty(),
        ).normalized()
    }

    private fun AppSettings.normalized(): AppSettings = copy(
        sensitivity = sensitivity.coerceIn(0, 100),
        silenceDurationMs = silenceDurationMs.coerceIn(1_000L, 10_000L),
        groqApiKey = groqApiKey.trim(),
        openAiApiKey = openAiApiKey.trim(),
        sarvamApiKey = sarvamApiKey.trim(),
        geminiApiKey = geminiApiKey.trim(),
        customTerms = LegalLexicon.normalizeDictionary(customTerms),
    )

    private fun <T : Enum<T>> String?.toEnum(values: List<T>, default: T): T =
        this?.let { name -> values.firstOrNull { it.name == name } } ?: default

    companion object {
        const val FILE_NAME = "vanilegal_secure_settings"
        private const val KEY_MODE = "mode"
        private const val KEY_STT_PROVIDER = "stt_provider"
        private const val KEY_LLM_PROVIDER = "llm_provider"
        private const val KEY_SENSITIVITY = "sensitivity"
        private const val KEY_AUTO_STOP = "auto_stop"
        private const val KEY_SILENCE_MS = "silence_ms"
        private const val KEY_AUTO_PASTE = "auto_paste"
        private const val KEY_LEGAL_REFINEMENT = "legal_refinement"
        private const val KEY_GROQ_KEY = "groq_key"
        private const val KEY_OPENAI_KEY = "openai_key"
        private const val KEY_SARVAM_KEY = "sarvam_key"
        private const val KEY_GEMINI_KEY = "gemini_key"
        private const val KEY_CUSTOM_TERMS = "custom_terms"
    }
}
