package com.vanilegal.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.vanilegal.app.R
import com.vanilegal.app.VaniLegalApplication
import com.vanilegal.app.core.LegalLexicon
import com.vanilegal.app.data.model.AppSettings
import com.vanilegal.app.data.model.DictationMode
import com.vanilegal.app.data.model.LlmProvider
import com.vanilegal.app.data.model.SttProvider
import com.vanilegal.app.service.FloatingOverlayService
import com.vanilegal.app.util.PermissionUtils
import kotlinx.coroutines.flow.StateFlow

data class PermissionStatus(
    val overlayGranted: Boolean,
    val microphoneGranted: Boolean,
    val accessibilityEnabled: Boolean,
    val notificationsGranted: Boolean,
) {
    val requiredReady: Boolean
        get() = overlayGranted && microphoneGranted && accessibilityEnabled
}

enum class ApiKeyField {
    GROQ,
    OPENAI,
    SARVAM,
    GEMINI,
}

enum class AssistantStartResult {
    STARTED,
    NEED_OVERLAY,
    NEED_MICROPHONE,
    NEED_ACCESSIBILITY,
    NEED_KEYS,
    FAILED,
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val container = (application as VaniLegalApplication).container
    val settings: StateFlow<AppSettings> = container.settingsRepository.settings
    val storageError: StateFlow<Boolean> = container.settingsRepository.storageError
    val assistantRunning = FloatingOverlayService.running

    private var permissions = readPermissions()

    fun currentPermissions(): PermissionStatus = permissions

    fun setupReady(): Boolean = permissions.requiredReady &&
        !storageError.value &&
        settings.value.hasSttKey() &&
        (!settings.value.legalRefinementEnabled || settings.value.hasLlmKey())

    fun refreshPermissions() {
        permissions = readPermissions()
    }

    fun updateMode(mode: DictationMode) = container.settingsRepository.update { it.copy(mode = mode) }

    fun updateSttProvider(provider: SttProvider) =
        container.settingsRepository.update { it.copy(sttProvider = provider) }

    fun updateLlmProvider(provider: LlmProvider) =
        container.settingsRepository.update { it.copy(llmProvider = provider) }

    fun updateSensitivity(value: Int) =
        container.settingsRepository.update { it.copy(sensitivity = value.coerceIn(0, 100)) }

    fun updateAutoStop(enabled: Boolean) =
        container.settingsRepository.update { it.copy(autoStopEnabled = enabled) }

    fun updateAutoPaste(enabled: Boolean) =
        container.settingsRepository.update { it.copy(autoPasteFallback = enabled) }

    fun updateLegalRefinement(enabled: Boolean) =
        container.settingsRepository.update { it.copy(legalRefinementEnabled = enabled) }

    fun saveApiKey(field: ApiKeyField, key: String) {
        val clean = key.trim()
        container.settingsRepository.update { current ->
            when (field) {
                ApiKeyField.GROQ -> current.copy(groqApiKey = clean)
                ApiKeyField.OPENAI -> current.copy(openAiApiKey = clean)
                ApiKeyField.SARVAM -> current.copy(sarvamApiKey = clean)
                ApiKeyField.GEMINI -> current.copy(geminiApiKey = clean)
            }
        }
    }

    fun hasSavedKey(field: ApiKeyField): Boolean {
        val current = settings.value
        return when (field) {
            ApiKeyField.GROQ -> current.groqApiKey.isNotBlank()
            ApiKeyField.OPENAI -> current.openAiApiKey.isNotBlank()
            ApiKeyField.SARVAM -> current.sarvamApiKey.isNotBlank()
            ApiKeyField.GEMINI -> current.geminiApiKey.isNotBlank()
        }
    }

    fun saveDictionary(raw: String): Boolean {
        if (!LegalLexicon.isDictionaryValid(raw)) return false
        container.settingsRepository.update {
            it.copy(customTerms = LegalLexicon.normalizeDictionary(raw))
        }
        return true
    }

    fun resetDictionary() {
        container.settingsRepository.update { it.copy(customTerms = "") }
    }

    fun startAssistant(): AssistantStartResult {
        val context = getApplication<Application>()
        return when {
            !PermissionUtils.canDrawOverlays(context) -> AssistantStartResult.NEED_OVERLAY
            !PermissionUtils.hasMicrophonePermission(context) -> AssistantStartResult.NEED_MICROPHONE
            !PermissionUtils.isAccessibilityServiceEnabled(context) -> AssistantStartResult.NEED_ACCESSIBILITY
            !settings.value.hasSttKey() -> AssistantStartResult.NEED_KEYS
            else -> runCatching {
                FloatingOverlayService.start(context)
                AssistantStartResult.STARTED
            }.getOrDefault(AssistantStartResult.FAILED)
        }
    }

    fun stopAssistant() {
        FloatingOverlayService.stop(getApplication())
    }

    private fun readPermissions(): PermissionStatus {
        val context = getApplication<Application>()
        return PermissionStatus(
            overlayGranted = PermissionUtils.canDrawOverlays(context),
            microphoneGranted = PermissionUtils.hasMicrophonePermission(context),
            accessibilityEnabled = PermissionUtils.isAccessibilityServiceEnabled(context),
            notificationsGranted = PermissionUtils.hasNotificationPermission(context),
        )
    }

    fun messageFor(result: AssistantStartResult): Int = when (result) {
        AssistantStartResult.STARTED -> R.string.assistant_running
        AssistantStartResult.NEED_OVERLAY -> R.string.service_needs_overlay
        AssistantStartResult.NEED_MICROPHONE -> R.string.service_needs_microphone
        AssistantStartResult.NEED_ACCESSIBILITY -> R.string.status_service_disabled
        AssistantStartResult.NEED_KEYS -> R.string.service_needs_keys
        AssistantStartResult.FAILED -> R.string.service_start_failed
    }
}
