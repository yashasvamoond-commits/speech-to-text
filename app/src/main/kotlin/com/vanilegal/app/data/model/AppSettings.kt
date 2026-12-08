package com.vanilegal.app.data.model

/**
 * Immutable settings snapshot. API keys are redacted from [toString] to avoid accidental
 * disclosure through logs or crash reports.
 */
data class AppSettings(
    val mode: DictationMode = DictationMode.COURT_HINDI,
    val sttProvider: SttProvider = SttProvider.GROQ,
    val llmProvider: LlmProvider = LlmProvider.GROQ,
    val sensitivity: Int = 65,
    val autoStopEnabled: Boolean = true,
    val silenceDurationMs: Long = 2_500L,
    val autoPasteFallback: Boolean = true,
    val legalRefinementEnabled: Boolean = true,
    val groqApiKey: String = "",
    val openAiApiKey: String = "",
    val sarvamApiKey: String = "",
    val geminiApiKey: String = "",
    val customTerms: String = "",
) {
    fun sttApiKey(): String = when (sttProvider) {
        SttProvider.GROQ -> groqApiKey
        SttProvider.OPENAI -> openAiApiKey
        SttProvider.SARVAM -> sarvamApiKey
    }

    fun llmApiKey(): String = when (llmProvider) {
        LlmProvider.GROQ -> groqApiKey
        LlmProvider.OPENAI -> openAiApiKey
        LlmProvider.GEMINI -> geminiApiKey
    }

    fun hasSttKey(): Boolean = sttApiKey().isNotBlank()
    fun hasLlmKey(): Boolean = llmApiKey().isNotBlank()

    override fun toString(): String = buildString {
        append("AppSettings(mode=").append(mode)
        append(", sttProvider=").append(sttProvider)
        append(", llmProvider=").append(llmProvider)
        append(", sensitivity=").append(sensitivity)
        append(", autoStopEnabled=").append(autoStopEnabled)
        append(", silenceDurationMs=").append(silenceDurationMs)
        append(", autoPasteFallback=").append(autoPasteFallback)
        append(", legalRefinementEnabled=").append(legalRefinementEnabled)
        append(", groqApiKey=").append(if (groqApiKey.isBlank()) "<empty>" else "<redacted>")
        append(", openAiApiKey=").append(if (openAiApiKey.isBlank()) "<empty>" else "<redacted>")
        append(", sarvamApiKey=").append(if (sarvamApiKey.isBlank()) "<empty>" else "<redacted>")
        append(", geminiApiKey=").append(if (geminiApiKey.isBlank()) "<empty>" else "<redacted>")
        append(')')
    }
}
