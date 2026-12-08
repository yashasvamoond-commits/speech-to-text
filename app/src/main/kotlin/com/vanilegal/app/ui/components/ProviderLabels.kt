package com.vanilegal.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.vanilegal.app.R
import com.vanilegal.app.data.model.DictationMode
import com.vanilegal.app.data.model.LlmProvider
import com.vanilegal.app.data.model.SttProvider

@Composable
fun DictationMode.displayLabel(): String = stringResource(
    when (this) {
        DictationMode.COURT_HINDI -> R.string.mode_court_hindi
        DictationMode.GENERAL_HINDI -> R.string.mode_general_hindi
        DictationMode.ENGLISH_HINGLISH -> R.string.mode_english_hinglish
    },
)

@Composable
fun DictationMode.shortLabel(): String = stringResource(
    when (this) {
        DictationMode.COURT_HINDI -> R.string.mode_court_hindi_short
        DictationMode.GENERAL_HINDI -> R.string.mode_general_hindi_short
        DictationMode.ENGLISH_HINGLISH -> R.string.mode_english_hinglish_short
    },
)

@Composable
fun DictationMode.description(): String = stringResource(
    when (this) {
        DictationMode.COURT_HINDI -> R.string.mode_court_description
        DictationMode.GENERAL_HINDI -> R.string.mode_general_description
        DictationMode.ENGLISH_HINGLISH -> R.string.mode_english_description
    },
)

@Composable
fun SttProvider.displayLabel(): String = stringResource(
    when (this) {
        SttProvider.GROQ -> R.string.provider_groq
        SttProvider.OPENAI -> R.string.provider_openai
        SttProvider.SARVAM -> R.string.provider_sarvam
    },
)

@Composable
fun LlmProvider.displayLabel(): String = stringResource(
    when (this) {
        LlmProvider.GROQ -> R.string.provider_groq
        LlmProvider.OPENAI -> R.string.provider_openai
        LlmProvider.GEMINI -> R.string.provider_gemini
    },
)
